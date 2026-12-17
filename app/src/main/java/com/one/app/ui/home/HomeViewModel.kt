package com.one.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.one.app.domain.CharacterRepository
import com.one.app.domain.activity.ActivityRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Expõe o estado do personagem salvo, eventual atividade em andamento e histórico local para a Home.
 */
class HomeViewModel(
    characterRepository: CharacterRepository,
    activityRepository: ActivityRepository,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        characterRepository.observeCharacter(),
        activityRepository.observeActiveSession(),
        activityRepository.observeCompletedSessions(),
    ) { character, activeSession, completedSessions ->
        if (character == null) {
            HomeUiState.Empty
        } else {
            HomeUiState.Loaded(
                character = character,
                activeSession = activeSession,
                completedSessions = completedSessions,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState.Loading,
    )

    companion object {
        fun factory(
            characterRepository: CharacterRepository,
            activityRepository: ActivityRepository,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    HomeViewModel(
                        characterRepository = characterRepository,
                        activityRepository = activityRepository,
                    ) as T
            }
    }
}
