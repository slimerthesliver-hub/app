package com.one.app.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.one.app.domain.CharacterRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface StartupUiState {
    data object Loading : StartupUiState
    data class Ready(val startDestination: String) : StartupUiState
}

/**
 * Decide a rota inicial do aplicativo com base na existência de personagem salvo no Room.
 */
class AppStartupViewModel(
    private val characterRepository: CharacterRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<StartupUiState>(StartupUiState.Loading)
    val uiState: StateFlow<StartupUiState> = _uiState.asStateFlow()

    init {
        resolveStartDestination()
    }

    private fun resolveStartDestination() {
        viewModelScope.launch {
            val existingCharacter = characterRepository.getCharacter()
            val destination = if (existingCharacter == null) {
                AppDestinations.CHARACTER_CREATION
            } else {
                AppDestinations.HOME
            }
            _uiState.value = StartupUiState.Ready(destination)
        }
    }

    companion object {
        fun factory(characterRepository: CharacterRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    AppStartupViewModel(characterRepository) as T
            }
    }
}
