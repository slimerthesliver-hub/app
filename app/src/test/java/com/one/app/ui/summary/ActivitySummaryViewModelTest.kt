package com.one.app.ui.summary

import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.TrackPoint
import com.one.app.testutil.FakeActivityRepository
import com.one.app.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActivitySummaryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `emits NotFound when session does not exist`() = runTest {
        val viewModel = ActivitySummaryViewModel(
            sessionId = 999L,
            activityRepository = FakeActivityRepository(),
        )
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }

        assertEquals(ActivitySummaryUiState.NotFound, viewModel.uiState.value)
        collector.cancel()
    }

    @Test
    fun `backfills summary metrics for migrated session with track points`() = runTest {
        val migratedSession = ActivitySession(
            id = 10L,
            type = ActivityType.RUNNING,
            status = ActivityStatus.COMPLETED,
            startedAtMillis = 0L,
            endedAtMillis = 20_000L,
            activeDurationMillis = 20_000L,
            totalDistanceMeters = 55.6,
            validPointCount = 0,
        )
        // Exemplo ilustrativo de pontos salvos na versão anterior do banco
        val examplePoints = listOf(
            TrackPoint(1L, 10L, segmentIndex = 0, latitude = 0.0, longitude = 0.0, timestampMillis = 0L, accuracyMeters = 5f, speedMetersPerSecond = 2.8f),
            TrackPoint(2L, 10L, segmentIndex = 0, latitude = 0.0005, longitude = 0.0, timestampMillis = 20_000L, accuracyMeters = 5f, speedMetersPerSecond = 3.0f),
        )
        val repository = FakeActivityRepository(
            initialSessions = listOf(migratedSession),
            initialPoints = examplePoints,
        )
        val viewModel = ActivitySummaryViewModel(sessionId = 10L, activityRepository = repository)

        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }

        val state = viewModel.uiState.value
        assertTrue(state is ActivitySummaryUiState.Loaded)
        val loaded = state as ActivitySummaryUiState.Loaded
        assertEquals(2, loaded.session.validPointCount)
        assertNotNull(loaded.session.averageSpeedMps)
        assertNotNull(loaded.session.maxSpeedMps)
        assertNotNull(loaded.session.averagePaceSecondsPerKm)
        assertTrue(loaded.route.hasPolyline)

        // Confirma persistência do recálculo no repositório local
        assertEquals(2, repository.getSession(10L)?.validPointCount)
        collector.cancel()
    }
}
