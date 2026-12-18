package com.one.app.ui.auth

enum class AuthMode {
    SIGN_IN,
    SIGN_UP,
}

data class AuthUiState(
    val mode: AuthMode = AuthMode.SIGN_IN,
    val email: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
)

sealed interface AuthNavigationEvent {
    data object NavigateHome : AuthNavigationEvent
    data object NavigateCharacterCreation : AuthNavigationEvent
}
