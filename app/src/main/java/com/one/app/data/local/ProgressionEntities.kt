package com.one.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "character_progression_local")
data class CharacterProgressionEntity(
    @PrimaryKey
    val id: Int = SINGLE_ROW_ID,
    val totalXp: Int,
    val level: Int,
    val updatedAtMillis: Long,
) {
    companion object {
        const val SINGLE_ROW_ID = 1
    }
}

@Entity(tableName = "user_quests_local")
data class UserQuestEntity(
    @PrimaryKey
    val id: String,
    val code: String,
    val title: String,
    val description: String,
    val weekStartIso: String,
    val progressValue: Int,
    val targetValue: Int,
    val rewardXp: Int,
    val unitLabel: String,
    val isCompleted: Boolean,
    val sortOrder: Int,
)

@Entity(tableName = "user_achievements_local")
data class UserAchievementEntity(
    @PrimaryKey
    val code: String,
    val title: String,
    val description: String,
    val rewardXp: Int,
    val isUnlocked: Boolean,
    val unlockedAtMillis: Long?,
    val sortOrder: Int,
)
