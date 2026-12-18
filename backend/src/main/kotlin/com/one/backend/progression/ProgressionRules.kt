package com.one.backend.progression

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters
import kotlin.math.floor

/**
 * Regras puras do servidor para nível, elegibilidade, teto diário de 250 XP,
 * missões semanais e conquistas (zero bônus por raça e zero bônus por velocidade máxima).
 */
object ProgressionRules {
    const val DAILY_ACTIVITY_XP_CAP = 250
    const val DAILY_FIRST_ACTIVITY_BONUS_XP = 25
    const val MIN_ACTIVE_DURATION_MS = 180_000L
    const val MIN_DISTANCE_METERS = 200.0
    const val MIN_VALID_POINTS = 5
    const val MAX_RETROACTIVE_DAYS = 7L
    const val MAX_FUTURE_SKEW_MS = 15L * 60_000L

    fun computeLevelForXp(totalXp: Int): Int {
        var level = 1
        var remaining = totalXp.coerceAtLeast(0)
        while (true) {
            val required = 100 + (level - 1) * 50
            if (remaining < required) return level
            remaining -= required
            level++
        }
    }

    fun clampTimezoneOffsetMinutes(rawOffsetMinutes: Int): Int =
        rawOffsetMinutes.coerceIn(-720, 840)

    fun localDayFor(startedAtMillis: Long, tzOffsetMinutes: Int): LocalDate {
        val safeOffset = ZoneOffset.ofTotalSeconds(clampTimezoneOffsetMinutes(tzOffsetMinutes) * 60)
        return Instant.ofEpochMilli(startedAtMillis).atOffset(safeOffset).toLocalDate()
    }

    fun weekStartFor(localDay: LocalDate): LocalDate =
        localDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun validateEligibility(
        activityType: String,
        startedAtMillis: Long,
        endedAtMillis: Long,
        activeDurationMillis: Long,
        totalDistanceMeters: Double,
        maxSpeedMps: Double?,
        pointCount: Int,
        hasOverlappingEligibleActivity: Boolean,
        effectiveAtMillis: Long,
        nowMillis: Long,
    ): String? {
        if (endedAtMillis < effectiveAtMillis) return "PRE_PROGRESSION_ACTIVITY"
        val sevenDaysMs = MAX_RETROACTIVE_DAYS * 24L * 3_600L * 1_000L
        if (endedAtMillis < nowMillis - sevenDaysMs || endedAtMillis > nowMillis + MAX_FUTURE_SKEW_MS) {
            return "OUTSIDE_RETROACTIVE_WINDOW"
        }
        if (endedAtMillis <= startedAtMillis || activeDurationMillis < MIN_ACTIVE_DURATION_MS) {
            return "TOO_SHORT"
        }
        if (pointCount < MIN_VALID_POINTS || totalDistanceMeters < MIN_DISTANCE_METERS) {
            return "INSUFFICIENT_DATA"
        }
        val avgSpeedMps = totalDistanceMeters / (activeDurationMillis / 1_000.0).coerceAtLeast(1.0)
        val maxSpeed = maxSpeedMps ?: 0.0
        val implausible = when (activityType) {
            "running" -> avgSpeedMps > 9.0 || maxSpeed > 13.0
            "cycling" -> avgSpeedMps > 22.0 || maxSpeed > 28.0
            else -> true
        }
        if (implausible) return "IMPLAUSIBLE_SPEED"
        if (hasOverlappingEligibleActivity) return "OVERLAPPING_TIME"
        return null
    }

    fun calculateRawActivityXp(
        activityType: String,
        activeDurationMillis: Long,
        totalDistanceMeters: Double,
        isFirstEligibleToday: Boolean,
    ): Int {
        val minutes = floor(activeDurationMillis / 60_000.0).toInt().coerceAtLeast(0)
        val distanceRate = if (activityType == "running") 20.0 else 8.0
        val distanceXp = floor((totalDistanceMeters / 1_000.0) * distanceRate).toInt().coerceAtLeast(0)
        val bonus = if (isFirstEligibleToday) DAILY_FIRST_ACTIVITY_BONUS_XP else 0
        return (minutes * 2) + distanceXp + bonus
    }

    fun applyDailyCap(rawXp: Int, usedTodayXp: Int): Pair<Int, String> {
        val remainingCap = (DAILY_ACTIVITY_XP_CAP - usedTodayXp).coerceAtLeast(0)
        val awarded = minOf(rawXp, remainingCap)
        val reason = when {
            remainingCap == 0 -> "DAILY_CAP_REACHED"
            awarded < rawXp -> "AWARDED_CAPPED"
            else -> "AWARDED"
        }
        return awarded to reason
    }
}
