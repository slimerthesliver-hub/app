package com.one.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.one.app.domain.CharacterRepository
import com.one.app.domain.auth.AuthRepository
import com.one.app.domain.auth.AuthResult
import com.one.app.sync.SyncOrchestrator
import com.one.app.tracking.ActivityWorkScheduler
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Gerencia login/cadastro via Supabase Auth e dispara a sincronização inicial após autenticar.
 */
class AuthViewModel(
    private val authRepository: AuthRepository,
    private val characterRepository: CharacterRepository,
    private val syncOrchestrator: SyncOrchestrator,
    private val workScheduler: ActivityWorkScheduler,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private val _events = Channel<AuthNavigationEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun onModeSelected(mode: AuthMode) {
        _uiState.update { it.copy(mode = mode, errorMessage = null, infoMessage = null) }
    }

    fun onEmailChange(email: String) {
        _uiState.update { it.copy(email = email, errorMessage = null) }
    }

    fun onPasswordChange(password: String) {
        _uiState.update { it.copy(password = password, errorMessage = null) }
    }

    fun onSubmitClick() {
        val current = _uiState.value
        if (current.isLoading) return

        val trimmedEmail = current.email.trim()
        if (!trimmedEmail.contains('@') || !trimmedEmail.contains('.')) {
            _uiState.update { it.copy(errorMessage = "Informe um e-mail válido.") }
            return
        }
        if (current.password.length < MIN_PASSWORD_LENGTH) {
            _uiState.update { it.copy(errorMessage = "A senha deve ter pelo menos 6 caracteres.") }
            return
        }

        _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }

        viewModelScope.launch {
            val result = when (current.mode) {
                AuthMode.SIGN_IN -> authRepository.signIn(trimmedEmail, current.password)
                AuthMode.SIGN_UP -> authRepository.signUp(trimmedEmail, current.password)
            }

            when (result) {
                is AuthResult.Authenticated -> {
                    syncOrchestrator.syncAll(forceRetryFailed = true)
                    workScheduler.scheduleSync(forceRetryFailed = false)
                    val hasCharacter = characterRepository.getCharacter() != null
                    _uiState.update { it.copy(isLoading = false, password = "") }
                    _events.send(
                        if (hasCharacter) {
                            AuthNavigationEvent.NavigateHome
                        } else {
                            AuthNavigationEvent.NavigateCharacterCreation
                        },
                    )
                }

                is AuthResult.ConfirmationRequired -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            password = "",
                            mode = AuthMode.SIGN_IN,
                            infoMessage = "Conta criada para ${result.email}. Confirme seu e-mail e depois faça login.",
                        )
                    }
                }

                AuthResult.InvalidCredentials -> {
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = "E-mail ou senha inválidos.")
                    }
                }

                AuthResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Sem conexão no momento. Tente novamente quando estiver online.",
                        )
                    }
                }

                AuthResult.NotConfigured -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Configuração do Supabase não definida neste build.",
                        )
                    }
                }

                is AuthResult.Error -> {
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    companion object {
        private const val MIN_PASSWORD_LENGTH = 6

        fun factory(
            authRepository: AuthRepository,
            characterRepository: CharacterRepository,
            syncOrchestrator: SyncOrchestrator,
            workScheduler: ActivityWorkScheduler,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AuthViewModel(
                    authRepository = authRepository,
                    characterRepository = characterRepository,
                    syncOrchestrator = syncOrchestrator,
                    workScheduler = workScheduler,
                ) as T
        }
    }
}
