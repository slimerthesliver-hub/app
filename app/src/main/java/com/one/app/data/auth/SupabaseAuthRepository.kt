package com.one.app.data.auth

import com.one.app.data.remote.SupabaseConfig
import com.one.app.domain.auth.AuthRepository
import com.one.app.domain.auth.AuthResult
import com.one.app.domain.auth.AuthSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Implementação de [AuthRepository] usando endpoints HTTPS do Supabase Auth (e-mail e senha).
 */
class SupabaseAuthRepository(
    private val config: SupabaseConfig,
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
        val payload = json.encodeToString(EmailPasswordPayload(email = normalizedEmail, password = password))
        val request = Request.Builder()
            .url("${config.normalizedBaseUrl}/auth/v1/token?grant_type=password")
            .header("apikey", config.publishableKey)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return executeAuthRequest(request, fallbackEmail = normalizedEmail)
    }

    override suspend fun signUp(email: String, password: String): AuthResult {
        if (!config.isConfigured) return AuthResult.NotConfigured
        val normalizedEmail = email.trim()
        val payload = json.encodeToString(EmailPasswordPayload(email = normalizedEmail, password = password))
        val request = Request.Builder()
            .url("${config.normalizedBaseUrl}/auth/v1/signup")
            .header("apikey", config.publishableKey)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return executeAuthRequest(request, fallbackEmail = normalizedEmail)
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
                    val request = Request.Builder()
                        .url("${config.normalizedBaseUrl}/auth/v1/logout")
                        .header("apikey", config.publishableKey)
                        .header("Authorization", "Bearer ${current.accessToken}")
                        .post("".toRequestBody(JSON_MEDIA_TYPE))
                        .build()
                    httpClient.newCall(request).execute().close()
                }
            }
        }
        sessionStorage.clear()
        _currentSession.value = null
        onClearLocalUserData()
    }

    private suspend fun executeAuthRequest(request: Request, fallbackEmail: String): AuthResult =
        withContext(Dispatchers.IO) {
            try {
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext when (response.code) {
                            400, 401 -> {
                                val err = runCatching { json.decodeFromString<SupabaseAuthError>(body) }.getOrNull()
                                val msg = err?.errorDescription ?: err?.msg ?: err?.message
                                if (response.code == 400 && msg?.contains("Invalid login", ignoreCase = true) == true) {
                                    AuthResult.InvalidCredentials
                                } else if (msg != null) {
                                    AuthResult.Error(msg)
                                } else {
                                    AuthResult.InvalidCredentials
                                }
                            }

                            408, 429, in 500..599 -> AuthResult.NetworkError
                            else -> AuthResult.Error("Falha de autenticação (${response.code}).")
                        }
                    }

                    val parsed = runCatching { json.decodeFromString<SupabaseAuthResponse>(body) }.getOrNull()
                        ?: return@withContext AuthResult.Error("Resposta inesperada do serviço de autenticação.")

                    val accessToken = parsed.accessToken
                    val refreshToken = parsed.refreshToken
                    val user = parsed.user
                    if (!accessToken.isNullOrBlank() && !refreshToken.isNullOrBlank() && user != null) {
                        val expiresAt = parsed.expiresAt ?: (clockSeconds() + (parsed.expiresIn ?: 3_600L))
                        val session = AuthSession(
                            userId = user.id,
                            email = user.email ?: fallbackEmail,
                            accessToken = accessToken,
                            refreshToken = refreshToken,
                            expiresAtEpochSeconds = expiresAt,
                        )
                        sessionStorage.save(session)
                        _currentSession.value = session
                        AuthResult.Authenticated(session)
                    } else if (parsed.id != null || user != null) {
                        AuthResult.ConfirmationRequired(user?.email ?: parsed.email ?: fallbackEmail)
                    } else {
                        AuthResult.Error("Não foi possível concluir a autenticação.")
                    }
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
                    .url("${config.normalizedBaseUrl}/auth/v1/token?grant_type=refresh_token")
                    .header("apikey", config.publishableKey)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val body = response.body?.string().orEmpty()
                    val parsed = json.decodeFromString<SupabaseAuthResponse>(body)
                    val accessToken = parsed.accessToken ?: return@withContext null
                    val refreshToken = parsed.refreshToken ?: existing.refreshToken
                    val expiresAt = parsed.expiresAt ?: (clockSeconds() + (parsed.expiresIn ?: 3_600L))
                    AuthSession(
                        userId = parsed.user?.id ?: existing.userId,
                        email = parsed.user?.email ?: existing.email,
                        accessToken = accessToken,
                        refreshToken = refreshToken,
                        expiresAtEpochSeconds = expiresAt,
                    )
                }
            }.getOrNull()
        }

    @Serializable
    private data class EmailPasswordPayload(
        val email: String,
        val password: String,
    )

    @Serializable
    private data class RefreshTokenPayload(
        @SerialName("refresh_token") val refreshToken: String,
    )

    @Serializable
    private data class SupabaseAuthResponse(
        @SerialName("access_token") val accessToken: String? = null,
        @SerialName("refresh_token") val refreshToken: String? = null,
        @SerialName("expires_in") val expiresIn: Long? = null,
        @SerialName("expires_at") val expiresAt: Long? = null,
        val id: String? = null,
        val email: String? = null,
        val user: SupabaseUserDto? = null,
    )

    @Serializable
    private data class SupabaseUserDto(
        val id: String,
        val email: String? = null,
    )

    @Serializable
    private data class SupabaseAuthError(
        val msg: String? = null,
        val message: String? = null,
        @SerialName("error_description") val errorDescription: String? = null,
    )

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val TOKEN_REFRESH_MARGIN_SECONDS = 60L
    }
}
