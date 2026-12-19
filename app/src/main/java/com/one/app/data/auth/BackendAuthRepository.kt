package com.one.app.data.auth

import com.one.app.data.remote.BackendConfig
import com.one.app.domain.auth.AuthRepository
import com.one.app.domain.auth.AuthResult
import com.one.app.domain.auth.AuthSession
import com.one.app.domain.auth.DeleteAccountResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Implementação de [AuthRepository] falando diretamente com a API HTTP própria (`/api/v1/auth`).
 */
class BackendAuthRepository(
    private val config: BackendConfig,
    private val httpClient: OkHttpClient,
    private val sessionStorage: AuthSessionStorage,
    private val onClearLocalUserData: suspend () -> Unit,
    private val clockSeconds: () -> Long = { System.currentTimeMillis() / 1_000L },
) : AuthRepository {

    private val json = Json { ignoreUnknownKeys = true }
    private val refreshMutex = Mutex()
    private val _currentSession = MutableStateFlow(sessionStorage.load())
    override val currentSession: StateFlow<AuthSession?> = _currentSession.asStateFlow()

    override val isConfigured: Boolean
        get() = config.isConfigured

    override suspend fun signIn(email: String, password: String): AuthResult {
        if (!config.isConfigured) return AuthResult.NotConfigured
        val normalizedEmail = email.trim()
        val payload = json.encodeToString(AuthCredentialsPayload(email = normalizedEmail, password = password))
        val request = Request.Builder()
            .url("${config.normalizedBaseUrl}/api/v1/auth/signin")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return executeAuthRequest(request)
    }

    override suspend fun signUp(email: String, password: String): AuthResult {
        if (!config.isConfigured) return AuthResult.NotConfigured
        val normalizedEmail = email.trim()
        val payload = json.encodeToString(AuthCredentialsPayload(email = normalizedEmail, password = password))
        val request = Request.Builder()
            .url("${config.normalizedBaseUrl}/api/v1/auth/signup")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return executeAuthRequest(request)
    }

    override suspend fun getValidAccessToken(forceRefresh: Boolean): String? = refreshMutex.withLock {
        val session = _currentSession.value ?: return@withLock null
        val now = clockSeconds()
        if (!forceRefresh && session.expiresAtEpochSeconds > now + TOKEN_REFRESH_MARGIN_SECONDS) {
            return@withLock session.accessToken
        }
        if (!config.isConfigured || session.refreshToken.isBlank()) {
            return@withLock null
        }

        val refreshed = refreshSession(session)
        if (refreshed != null) {
            sessionStorage.save(refreshed)
            _currentSession.value = refreshed
            refreshed.accessToken
        } else {
            null
        }
    }

    override suspend fun signOut() {
        val current = _currentSession.value
        if (config.isConfigured && current != null) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val payload = json.encodeToString(LogoutPayload(refreshToken = current.refreshToken))
                    val request = Request.Builder()
                        .url("${config.normalizedBaseUrl}/api/v1/auth/logout")
                        .header("Authorization", "Bearer ${current.accessToken}")
                        .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                        .build()
                    httpClient.newCall(request).execute().close()
                }
            }
        }
        sessionStorage.clear()
        _currentSession.value = null
        onClearLocalUserData()
    }

    override suspend fun deleteAccount(): DeleteAccountResult {
        if (!config.isConfigured) return DeleteAccountResult.NotConfigured
        var token = getValidAccessToken(forceRefresh = false)
            ?: return DeleteAccountResult.Unauthorized

        var result = executeDeleteAccountRequest(token)
        if (result == DeleteAccountResult.Unauthorized) {
            token = getValidAccessToken(forceRefresh = true)
                ?: return DeleteAccountResult.Unauthorized
            result = executeDeleteAccountRequest(token)
        }

        if (result == DeleteAccountResult.Deleted) {
            sessionStorage.clear()
            _currentSession.value = null
            onClearLocalUserData()
        }
        return result
    }

    private suspend fun executeDeleteAccountRequest(accessToken: String): DeleteAccountResult =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("${config.normalizedBaseUrl}/api/v1/account")
                    .header("Authorization", "Bearer $accessToken")
                    .delete()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    when {
                        response.isSuccessful -> DeleteAccountResult.Deleted
                        response.code == 401 || response.code == 403 -> DeleteAccountResult.Unauthorized
                        response.code == 408 || response.code == 429 || response.code in 500..599 ->
                            DeleteAccountResult.NetworkError

                        else -> DeleteAccountResult.Error("Falha ao excluir conta (${response.code}).")
                    }
                }
            } catch (_: IOException) {
                DeleteAccountResult.NetworkError
            }
        }

    private suspend fun executeAuthRequest(request: Request): AuthResult =
        withContext(Dispatchers.IO) {
            try {
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val err = runCatching { json.decodeFromString<BackendErrorPayload>(body) }.getOrNull()
                        return@withContext when (response.code) {
                            401 -> AuthResult.InvalidCredentials
                            400, 409 -> AuthResult.Error(err?.message ?: "Não foi possível concluir a autenticação.")
                            408, 429, in 500..599 -> AuthResult.NetworkError
                            else -> AuthResult.Error(err?.message ?: "Falha de autenticação (${response.code}).")
                        }
                    }

                    val parsed = runCatching { json.decodeFromString<BackendAuthResponse>(body) }.getOrNull()
                        ?: return@withContext AuthResult.Error("Resposta inesperada do servidor de autenticação.")

                    val session = AuthSession(
                        userId = parsed.userId,
                        email = parsed.email,
                        accessToken = parsed.accessToken,
                        refreshToken = parsed.refreshToken,
                        expiresAtEpochSeconds = parsed.expiresAtEpochSeconds,
                    )
                    sessionStorage.save(session)
                    _currentSession.value = session
                    AuthResult.Authenticated(session)
                }
            } catch (_: IOException) {
                AuthResult.NetworkError
            }
        }

    private suspend fun refreshSession(existing: AuthSession): AuthSession? =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = json.encodeToString(RefreshTokenPayload(refreshToken = existing.refreshToken))
                val request = Request.Builder()
                    .url("${config.normalizedBaseUrl}/api/v1/auth/refresh")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val body = response.body?.string().orEmpty()
                    val parsed = json.decodeFromString<BackendAuthResponse>(body)
                    AuthSession(
                        userId = parsed.userId,
                        email = parsed.email,
                        accessToken = parsed.accessToken,
                        refreshToken = parsed.refreshToken,
                        expiresAtEpochSeconds = parsed.expiresAtEpochSeconds,
                    )
                }
            }.getOrNull()
        }

    @Serializable
    private data class AuthCredentialsPayload(
        val email: String,
        val password: String,
    )

    @Serializable
    private data class RefreshTokenPayload(
        val refreshToken: String,
    )

    @Serializable
    private data class LogoutPayload(
        val refreshToken: String? = null,
    )

    @Serializable
    private data class BackendAuthResponse(
        val userId: String,
        val email: String,
        val accessToken: String,
        val refreshToken: String,
        val expiresAtEpochSeconds: Long,
    )

    @Serializable
    private data class BackendErrorPayload(
        val error: String? = null,
        val message: String? = null,
    )

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val TOKEN_REFRESH_MARGIN_SECONDS = 60L
    }
}
