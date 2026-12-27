package com.one.app.ui.home

import com.one.app.domain.Character
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.avatar.AvatarLoadout
import com.one.app.domain.progression.CharacterProgression

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Loaded(
        val character: Character,
        val activeSession: ActivitySession? = null,
        val completedSessions: List<ActivitySession> = emptyList(),
        val signedInEmail: String? = null,
        val isSyncing: Boolean = false,
        val isDeletingAccount: Boolean = false,
        val pendingSyncCount: Int = 0,
        val syncErrorMessage: String? = null,
        val accountActionError: String? = null,
        val progression: CharacterProgression = CharacterProgression(),
        val avatarLoadout: AvatarLoadout = AvatarLoadout.DEFAULT,
        val completedQuestsCount: Int = 0,
        val totalQuestsCount: Int = 0,
        val unlockedAchievementsCount: Int = 0,
        val totalAchievementsCount: Int = 0,
    ) : HomeUiState

    data object Empty : HomeUiState
}
