package com.one.app.domain.progression

import org.junit.Assert.assertEquals
import org.junit.Test

class LevelProgressCalculatorTest {

    @Test
    fun `computes level thresholds and progress snapshot accurately`() {
        val level1Start = LevelProgressCalculator.snapshotFromTotalXp(0)
        assertEquals(1, level1Start.level)
        assertEquals(0, level1Start.xpIntoCurrentLevel)
        assertEquals(100, level1Start.xpRequiredForNextLevel)

        val level2Exact = LevelProgressCalculator.snapshotFromTotalXp(100)
        assertEquals(2, level2Exact.level)
        assertEquals(0, level2Exact.xpIntoCurrentLevel)
        assertEquals(150, level2Exact.xpRequiredForNextLevel)

        // 100 (nv 1->2) + 150 (nv 2->3) = 250 -> 420 XP = nível 3 com 170/200
        val level3Mid = LevelProgressCalculator.snapshotFromTotalXp(420)
        assertEquals(3, level3Mid.level)
        assertEquals(170, level3Mid.xpIntoCurrentLevel)
        assertEquals(200, level3Mid.xpRequiredForNextLevel)
        assertEquals(0.85f, level3Mid.progressFraction, 0.001f)

        val clampedNegative = LevelProgressCalculator.snapshotFromTotalXp(-50)
        assertEquals(1, clampedNegative.level)
        assertEquals(0, clampedNegative.totalXp)
    }

    @Test
    fun `maps server reason codes to ActivityXpStatus cleanly`() {
        assertEquals(ActivityXpStatus.AWARDED, ActivityXpStatus.fromServerReasonCode("AWARDED"))
        assertEquals(ActivityXpStatus.AWARDED_CAPPED, ActivityXpStatus.fromServerReasonCode("AWARDED_CAPPED"))
        assertEquals(ActivityXpStatus.DAILY_CAP_REACHED, ActivityXpStatus.fromServerReasonCode("DAILY_CAP_REACHED"))
        assertEquals(ActivityXpStatus.TOO_SHORT, ActivityXpStatus.fromServerReasonCode("TOO_SHORT"))
        assertEquals(ActivityXpStatus.INSUFFICIENT_DATA, ActivityXpStatus.fromServerReasonCode("INSUFFICIENT_DATA"))
        assertEquals(ActivityXpStatus.IMPLAUSIBLE_SPEED, ActivityXpStatus.fromServerReasonCode("IMPLAUSIBLE_SPEED"))
        assertEquals(ActivityXpStatus.OVERLAPPING_TIME, ActivityXpStatus.fromServerReasonCode("OVERLAPPING_TIME"))
        assertEquals(ActivityXpStatus.OUTSIDE_RETROACTIVE_WINDOW, ActivityXpStatus.fromServerReasonCode("OUTSIDE_RETROACTIVE_WINDOW"))
        assertEquals(ActivityXpStatus.PRE_PROGRESSION_ACTIVITY, ActivityXpStatus.fromServerReasonCode("PRE_PROGRESSION_ACTIVITY"))
        assertEquals(ActivityXpStatus.PENDING_VALIDATION, ActivityXpStatus.fromServerReasonCode(null))
    }
}
