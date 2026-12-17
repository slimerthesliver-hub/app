package com.one.app.ui.home

import com.one.app.domain.Character
import com.one.app.domain.activity.ActivitySession

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Loaded(
        val character: Character,
        val activeSession: ActivitySession? = null,
        val completedSessions: List<ActivitySession> = emptyList(),
    ) : HomeUiState

    data object Empty : HomeUiState
}
