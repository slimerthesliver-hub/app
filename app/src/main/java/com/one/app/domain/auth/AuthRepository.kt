package com.one.app.domain.auth

import kotlinx.coroutines.flow.StateFlow

data class AuthSession(
    val userId: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSeconds: Long,
)

sealed interface AuthResult {
    data class Authenticated(val session: AuthSession) : AuthResult
    data class ConfirmationRequired(val email: String) : AuthResult
    data object InvalidCredentials : AuthResult
    data object NetworkError : AuthResult
    data object NotConfigured : AuthResult
    data class Error(val message: String) : AuthResult
}

sealed interface DeleteAccountResult {
    data object Deleted : DeleteAccountResult
    data object NotConfigured : DeleteAccountResult
    data object Unauthorized : DeleteAccountResult
    data object NetworkError : DeleteAccountResult
    data class Error(val message: String) : DeleteAccountResult
}

/**
 * Contrato de autenticação e ciclo de vida de conta do usuário.
 */
interface AuthRepository {
    val currentSession: StateFlow<AuthSession?>
    val isConfigured: Boolean

    suspend fun signIn(email: String, password: String): AuthResult
    suspend fun signUp(email: String, password: String): AuthResult
    suspend fun getValidAccessToken(forceRefresh: Boolean = false): String?
    suspend fun signOut()
    suspend fun deleteAccount(): DeleteAccountResult
}
