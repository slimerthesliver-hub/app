package com.one.app.ui.progression

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.one.app.domain.progression.LevelProgressCalculator
import com.one.app.domain.progression.ProgressionRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Expõe nível, XP total, missões semanais e conquistas salvos localmente no Room.
 */
class ProgressionViewModel(
    progressionRepository: ProgressionRepository,
) : ViewModel() {

    val uiState: StateFlow<ProgressionUiState> = combine(
        progressionRepository.observeProgression(),
        progressionRepository.observeQuests(),
        progressionRepository.observeAchievements(),
    ) { progression, quests, achievements ->
        ProgressionUiState(
            progression = progression,
            levelSnapshot = LevelProgressCalculator.snapshotFromTotalXp(progression.totalXp),
            quests = quests,
            achievements = achievements,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProgressionUiState(),
    )

    companion object {
        fun factory(progressionRepository: ProgressionRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ProgressionViewModel(progressionRepository) as T
            }
    }
}
