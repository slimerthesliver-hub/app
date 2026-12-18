package com.one.app.ui.progression

import com.one.app.domain.progression.AchievementProgress
import com.one.app.domain.progression.CharacterProgression
import com.one.app.domain.progression.LevelProgressCalculator
import com.one.app.domain.progression.LevelProgressSnapshot
import com.one.app.domain.progression.QuestProgress

data class ProgressionUiState(
    val progression: CharacterProgression = CharacterProgression(),
    val levelSnapshot: LevelProgressSnapshot = LevelProgressCalculator.snapshotFromTotalXp(0),
    val quests: List<QuestProgress> = emptyList(),
    val achievements: List<AchievementProgress> = emptyList(),
)
