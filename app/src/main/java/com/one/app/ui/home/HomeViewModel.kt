package com.one.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.one.app.domain.CharacterRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Expõe o estado do personagem salvo para a tela inicial.
 */
class HomeViewModel(
    characterRepository: CharacterRepository,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = characterRepository.observeCharacter()
        .map { character ->
            if (character == null) {
                HomeUiState.Empty
            } else {
                HomeUiState.Loaded(character)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeUiState.Loading,
        )

    companion object {
        fun factory(characterRepository: CharacterRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    HomeViewModel(characterRepository) as T
            }
    }
}
