package com.one.app.domain.activity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityMetricsCalculatorTest {

    @Test
    fun `rejects inaccurate points above threshold`() {
        val badPoint = TrackPoint(
            sessionId = 1L,
            segmentIndex = 0,
            latitude = -23.5505,
            longitude = -46.6333,
            timestampMillis = 1_000L,
            accuracyMeters = 45f,
        )
        assertFalse(ActivityMetricsCalculator.isAcceptablePoint(badPoint, null, ActivityType.RUNNING))
    }

    @Test
    fun `filters implausible GPS teleport for running but allows cycling speed`() {
        val origin = TrackPoint(
            sessionId = 1L,
            segmentIndex = 0,
            latitude = 0.0,
            longitude = 0.0,
            timestampMillis = 1_000L,
            accuracyMeters = 5f,
        )
        // ~111 meters in 5 seconds = ~22.2 m/s (above running 13 m/s, below cycling 28 m/s)
        val next = TrackPoint(
            sessionId = 1L,
            segmentIndex = 0,
            latitude = 0.001,
            longitude = 0.0,
            timestampMillis = 6_000L,
            accuracyMeters = 5f,
        )

        assertFalse(ActivityMetricsCalculator.isAcceptablePoint(next, origin, ActivityType.RUNNING))
        assertTrue(ActivityMetricsCalculator.isAcceptablePoint(next, origin, ActivityType.CYCLING))
    }

    @Test
    fun `calculateTotalDistanceMeters ignores gap across pause segments`() {
        val p1 = TrackPoint(1L, 1L, segmentIndex = 0, latitude = 0.0, longitude = 0.0, timestampMillis = 1_000L, accuracyMeters = 5f)
        // ~11.1 meters in 3s (~3.7 m/s)
        val p2 = TrackPoint(2L, 1L, segmentIndex = 0, latitude = 0.0001, longitude = 0.0, timestampMillis = 4_000L, accuracyMeters = 5f)
        // Moved far away during pause (segmentIndex = 1)
        val p3 = TrackPoint(3L, 1L, segmentIndex = 1, latitude = 0.01, longitude = 0.0, timestampMillis = 60_000L, accuracyMeters = 5f)
        // ~11.1 meters in 3s on new segment
        val p4 = TrackPoint(4L, 1L, segmentIndex = 1, latitude = 0.0101, longitude = 0.0, timestampMillis = 63_000L, accuracyMeters = 5f)

        val distance = ActivityMetricsCalculator.calculateTotalDistanceMeters(
            points = listOf(p1, p2, p3, p4),
            activityType = ActivityType.RUNNING,
        )

        // Expected ~22.24m (two 11.12m segments), NOT >1000m across the pause gap
        assertEquals(22.24, distance, 0.5)
    }

    @Test
    fun `classifySignal detects disabled acquiring available weak and lost states`() {
        assertEquals(
            GpsSignalStatus.PROVIDER_DISABLED,
            ActivityMetricsCalculator.classifySignal(1_000L, 5f, isProviderEnabled = false, nowMillis = 2_000L),
        )
        assertEquals(
            GpsSignalStatus.ACQUIRING,
            ActivityMetricsCalculator.classifySignal(null, null, isProviderEnabled = true, nowMillis = 2_000L),
        )
        assertEquals(
            GpsSignalStatus.AVAILABLE,
            ActivityMetricsCalculator.classifySignal(1_000L, 8f, isProviderEnabled = true, nowMillis = 5_000L),
        )
        assertEquals(
            GpsSignalStatus.WEAK,
            ActivityMetricsCalculator.classifySignal(1_000L, 40f, isProviderEnabled = true, nowMillis = 5_000L),
        )
        assertEquals(
            GpsSignalStatus.LOST,
            ActivityMetricsCalculator.classifySignal(1_000L, 5f, isProviderEnabled = true, nowMillis = 20_000L),
        )
    }
}
