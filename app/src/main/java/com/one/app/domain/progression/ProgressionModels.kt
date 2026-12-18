package com.one.app.domain.progression

/**
 * Status de validação de XP de uma atividade, controlado exclusivamente pelo backend.
 */
enum class ActivityXpStatus(val storageKey: String) {
    PENDING_VALIDATION("pending_validation"),
    AWARDED("awarded"),
    AWARDED_CAPPED("awarded_capped"),
    DAILY_CAP_REACHED("daily_cap_reached"),
    TOO_SHORT("too_short"),
    INSUFFICIENT_DATA("insufficient_data"),
    IMPLAUSIBLE_SPEED("implausible_speed"),
    OVERLAPPING_TIME("overlapping_time"),
    OUTSIDE_RETROACTIVE_WINDOW("outside_retroactive_window"),
    PRE_PROGRESSION_ACTIVITY("pre_progression_activity");

    companion object {
        fun fromStorageKey(key: String?): ActivityXpStatus =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) }
                ?: PENDING_VALIDATION

        fun fromServerReasonCode(reasonCode: String?): ActivityXpStatus =
            when (reasonCode?.uppercase()) {
                "AWARDED" -> AWARDED
                "AWARDED_CAPPED" -> AWARDED_CAPPED
                "DAILY_CAP_REACHED" -> DAILY_CAP_REACHED
                "TOO_SHORT" -> TOO_SHORT
                "INSUFFICIENT_DATA" -> INSUFFICIENT_DATA
                "IMPLAUSIBLE_SPEED" -> IMPLAUSIBLE_SPEED
                "OVERLAPPING_TIME" -> OVERLAPPING_TIME
                "OUTSIDE_RETROACTIVE_WINDOW" -> OUTSIDE_RETROACTIVE_WINDOW
                "PRE_PROGRESSION_ACTIVITY" -> PRE_PROGRESSION_ACTIVITY
                else -> PENDING_VALIDATION
            }
    }
}

data class CharacterProgression(
    val totalXp: Int = 0,
    val level: Int = 1,
    val updatedAtMillis: Long = 0L,
)

data class LevelProgressSnapshot(
    val level: Int,
    val totalXp: Int,
    val xpIntoCurrentLevel: Int,
    val xpRequiredForNextLevel: Int,
    val progressFraction: Float,
)

/**
 * Utilitário puro apenas para exibir a barra de progresso do nível a partir do XP
 * já validado pelo backend (não concede nem altera XP).
 */
object LevelProgressCalculator {
    fun xpRequiredForLevel(level: Int): Int {
        val safeLevel = level.coerceAtLeast(1)
        return 100 + (safeLevel - 1) * 50
    }

    fun snapshotFromTotalXp(totalXp: Int): LevelProgressSnapshot {
        var level = 1
        var remaining = totalXp.coerceAtLeast(0)
        while (true) {
            val required = xpRequiredForLevel(level)
            if (remaining < required) {
                val fraction = if (required > 0) {
                    (remaining.toFloat() / required.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                return LevelProgressSnapshot(
                    level = level,
                    totalXp = totalXp.coerceAtLeast(0),
                    xpIntoCurrentLevel = remaining,
                    xpRequiredForNextLevel = required,
                    progressFraction = fraction,
                )
            }
            remaining -= required
            level++
        }
    }
}

data class QuestProgress(
    val code: String,
    val title: String,
    val description: String,
    val weekStartIso: String,
    val progressValue: Int,
    val targetValue: Int,
    val rewardXp: Int,
    val unitLabel: String,
    val isCompleted: Boolean,
    val sortOrder: Int = 0,
)

data class AchievementProgress(
    val code: String,
    val title: String,
    val description: String,
    val rewardXp: Int,
    val isUnlocked: Boolean,
    val unlockedAtMillis: Long? = null,
    val sortOrder: Int = 0,
)

data class ActivityProgressionOutcome(
    val activityXp: Int,
    val bonusXp: Int,
    val reasonCode: String,
    val previousLevel: Int,
    val newLevel: Int,
    val totalXp: Int,
    val leveledUp: Boolean,
    val completedQuestCodes: List<String> = emptyList(),
    val unlockedAchievementCodes: List<String> = emptyList(),
)

data class RemoteProgressionSnapshot(
    val progression: CharacterProgression,
    val quests: List<QuestProgress>,
    val achievements: List<AchievementProgress>,
)
