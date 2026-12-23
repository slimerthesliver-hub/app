package com.one.app.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.one.app.domain.CharacterRepository
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.auth.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface StartupUiState {
    data object Loading : StartupUiState
    data class Ready(val startDestination: String) : StartupUiState
}

/**
 * Decide a rota inicial do aplicativo:
 * 1) Login/Cadastro quando a autenticação está ativa, não há sessão e não há personagem salvo.
 * 2) Criação de personagem quando o usuário já está autenticado (ou em modo sem auth) mas ainda não criou personagem.
 * 3) Tela de atividade quando existe uma sessão aberta/interrompida no Room.
 * 4) Tela Home nos demais casos.
 */
class AppStartupViewModel(
    private val characterRepository: CharacterRepository,
    private val activityRepository: ActivityRepository,
    private val authRepository: AuthRepository? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow<StartupUiState>(StartupUiState.Loading)
    val uiState: StateFlow<StartupUiState> = _uiState.asStateFlow()

    init {
        resolveStartDestination()
    }

    private fun resolveStartDestination() {
        viewModelScope.launch {
            val existingCharacter = characterRepository.getCharacter()
            val hasSession = authRepository?.currentSession?.value != null
            val destination = when {
                existingCharacter == null && authRepository != null && !hasSession ->
                    AppDestinations.AUTH

                existingCharacter == null ->
                    AppDestinations.CHARACTER_CREATION

                else -> {
                    val activeSession = activityRepository.getActiveSession()
                    if (activeSession != null) {
                        AppDestinations.ACTIVITY_RECORDING_PATTERN
                    } else {
                        AppDestinations.HOME
                    }
                }
            }
            _uiState.value = StartupUiState.Ready(destination)
        }
    }

    companion object {
        fun factory(
            characterRepository: CharacterRepository,
            activityRepository: ActivityRepository,
            authRepository: AuthRepository? = null,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    AppStartupViewModel(
                        characterRepository = characterRepository,
                        activityRepository = activityRepository,
                        authRepository = authRepository,
                    ) as T
            }
    }
}
