package com.one.app.tracking

import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.GpsSignalStatus
import com.one.app.domain.activity.TrackPoint
import com.one.app.testutil.FakeActivityRepository
import com.one.app.testutil.FakeActivityWorkScheduler
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityTrackingCoordinatorAndConsolidatorTest {

    @Test
    fun `prevents duplicate concurrent sessions and records valid GPS points`() = runTest {
        var now = 1_000L
        val repository = FakeActivityRepository()
        val scheduler = FakeActivityWorkScheduler()
        val coordinator = ActivityTrackingCoordinator(
            activityRepository = repository,
            workScheduler = scheduler,
            clockMillis = { now },
        )

        val first = coordinator.startOrGetActiveSession(ActivityType.RUNNING)
        val duplicateAttempt = coordinator.startOrGetActiveSession(ActivityType.CYCLING)
        assertEquals(first.id, duplicateAttempt.id)
        assertEquals(ActivityType.RUNNING, duplicateAttempt.type)

        coordinator.onLocationEvent(
            LocationSourceEvent.Sample(
                LocationSample(0.0, 0.0, timestampMillis = 1_000L, accuracyMeters = 5f, speedMetersPerSecond = 2f),
            ),
        )
        now = 4_000L
        coordinator.onLocationEvent(
            LocationSourceEvent.Sample(
                LocationSample(0.0001, 0.0, timestampMillis = 4_000L, accuracyMeters = 5f, speedMetersPerSecond = 3f),
            ),
        )
        // Bad accuracy point should be ignored
        now = 7_000L
        coordinator.onLocationEvent(
            LocationSourceEvent.Sample(
                LocationSample(0.0002, 0.0, timestampMillis = 7_000L, accuracyMeters = 60f, speedMetersPerSecond = 3f),
            ),
        )

        val updated = repository.getSession(first.id)!!
        assertEquals(2, repository.getTrackPoints(first.id).size)
        assertEquals(11.12, updated.totalDistanceMeters, 0.3)
        assertEquals(GpsSignalStatus.WEAK, coordinator.runtimeState.value.gpsSignalStatus)

        // Provider disabled updates signal status
        coordinator.onLocationEvent(LocationSourceEvent.ProviderAvailability(isEnabled = false))
        assertEquals(GpsSignalStatus.PROVIDER_DISABLED, coordinator.runtimeState.value.gpsSignalStatus)

        // Complete schedules consolidation worker
        now = 11_000L
        val completed = coordinator.completeActiveSession()!!
        assertEquals(ActivityStatus.COMPLETED, completed.status)
        assertEquals(10_000L, completed.activeDurationMillis)
        assertEquals(listOf(first.id), scheduler.consolidatedSessionIds)
    }

    @Test
    fun `consolidator recomputes distance and recovers dangling recording session`() = runTest {
        val repository = FakeActivityRepository()
        val sessionId = repository.createSession(
            com.one.app.domain.activity.ActivitySession(
                type = ActivityType.RUNNING,
                status = ActivityStatus.RECORDING,
                startedAtMillis = 1_000L,
                activeDurationMillis = 0L,
                lastResumedAtMillis = 1_000L,
                totalDistanceMeters = 0.0,
                currentSegmentIndex = 0,
            ),
        )
        repository.addTrackPoint(TrackPoint(sessionId = sessionId, segmentIndex = 0, latitude = 0.0, longitude = 0.0, timestampMillis = 1_000L, accuracyMeters = 5f))
        repository.addTrackPoint(TrackPoint(sessionId = sessionId, segmentIndex = 0, latitude = 0.0001, longitude = 0.0, timestampMillis = 5_000L, accuracyMeters = 5f))

        val consolidator = ActivitySessionConsolidator(repository)
        val recovered = consolidator.recoverDanglingRecordingSession(isTrackingServiceRunning = false)!!

        assertEquals(ActivityStatus.INTERRUPTED, recovered.status)
        assertEquals(4_000L, recovered.activeDurationMillis)
        assertTrue(recovered.totalDistanceMeters > 10.0)
    }
}
