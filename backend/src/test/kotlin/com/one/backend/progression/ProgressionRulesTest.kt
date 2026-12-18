package com.one.backend.progression

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ProgressionRulesTest {

    @Test
    fun `level curve grows linearly per level`() {
        assertEquals(1, ProgressionRules.computeLevelForXp(0))
        assertEquals(1, ProgressionRules.computeLevelForXp(99))
        assertEquals(2, ProgressionRules.computeLevelForXp(100))
        assertEquals(2, ProgressionRules.computeLevelForXp(249))
        assertEquals(3, ProgressionRules.computeLevelForXp(250))
        assertEquals(4, ProgressionRules.computeLevelForXp(450))
    }

    @Test
    fun `daily cap enforces 250 XP ceiling cleanly`() {
        assertEquals(125 to "AWARDED", ProgressionRules.applyDailyCap(rawXp = 125, usedTodayXp = 0))
        assertEquals(125 to "AWARDED_CAPPED", ProgressionRules.applyDailyCap(rawXp = 210, usedTodayXp = 125))
        assertEquals(0 to "DAILY_CAP_REACHED", ProgressionRules.applyDailyCap(rawXp = 100, usedTodayXp = 250))
    }

    @Test
    fun `eligibility checks cutoff retroactive window speed and overlap`() {
        val now = 1_780_000_000_000L
        val effective = now - 86_400_000L

        assertEquals(
            "PRE_PROGRESSION_ACTIVITY",
            ProgressionRules.validateEligibility(
                activityType = "running",
                startedAtMillis = effective - 600_000L,
                endedAtMillis = effective - 1_000L,
                activeDurationMillis = 599_000L,
                totalDistanceMeters = 1_500.0,
                maxSpeedMps = 3.0,
                pointCount = 10,
                hasOverlappingEligibleActivity = false,
                effectiveAtMillis = effective,
                nowMillis = now,
            ),
        )

        assertEquals(
            "OUTSIDE_RETROACTIVE_WINDOW",
            ProgressionRules.validateEligibility(
                activityType = "running",
                startedAtMillis = now - 8L * 86_400_000L,
                endedAtMillis = now - 8L * 86_400_000L + 600_000L,
                activeDurationMillis = 600_000L,
                totalDistanceMeters = 1_500.0,
                maxSpeedMps = 3.0,
                pointCount = 10,
                hasOverlappingEligibleActivity = false,
                effectiveAtMillis = now - 30L * 86_400_000L,
                nowMillis = now,
            ),
        )

        assertEquals(
            "IMPLAUSIBLE_SPEED",
            ProgressionRules.validateEligibility(
                activityType = "running",
                startedAtMillis = now - 600_000L,
                endedAtMillis = now - 10_000L,
                activeDurationMillis = 590_000L,
                totalDistanceMeters = 2_000.0,
                maxSpeedMps = 15.0,
                pointCount = 10,
                hasOverlappingEligibleActivity = false,
                effectiveAtMillis = effective,
                nowMillis = now,
            ),
        )

        assertNull(
            ProgressionRules.validateEligibility(
                activityType = "cycling",
                startedAtMillis = now - 1_200_000L,
                endedAtMillis = now - 10_000L,
                activeDurationMillis = 1_190_000L,
                totalDistanceMeters = 6_000.0,
                maxSpeedMps = 8.5,
                pointCount = 12,
                hasOverlappingEligibleActivity = false,
                effectiveAtMillis = effective,
                nowMillis = now,
            ),
        )
    }

    @Test
    fun `weekStartFor always returns Monday`() {
        val wednesday = LocalDate.of(2026, 12, 16)
        assertEquals(LocalDate.of(2026, 12, 14), ProgressionRules.weekStartFor(wednesday))
    }
}
