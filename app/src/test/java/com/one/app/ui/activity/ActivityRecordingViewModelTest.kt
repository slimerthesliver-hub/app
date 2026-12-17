package com.one.app.ui.activity

import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.testutil.FakeActivityRepository
import com.one.app.testutil.FakeActivityWorkScheduler
import com.one.app.testutil.FakeTrackingServiceLauncher
import com.one.app.testutil.MainDispatcherRule
import com.one.app.tracking.ActivityTrackingCoordinator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActivityRecordingViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `blocks start when fine location permission is not granted`() = runTest {
        val repository = FakeActivityRepository()
        val coordinator = ActivityTrackingCoordinator(repository, FakeActivityWorkScheduler())
        val launcher = FakeTrackingServiceLauncher()
        val viewModel = ActivityRecordingViewModel(
            initialActivityType = ActivityType.RUNNING,
            activityRepository = repository,
            trackingCoordinator = coordinator,
            serviceLauncher = launcher,
            enableTicker = false,
        )

        viewModel.onPermissionStatusUpdated(LocationPermissionUiStatus.COARSE_ONLY, false)
        viewModel.onStartClick()
        assertTrue(launcher.startedTypes.isEmpty())

        viewModel.onPermissionStatusUpdated(LocationPermissionUiStatus.GRANTED, false)
        viewModel.onActivityTypeSelected(ActivityType.CYCLING)
        viewModel.onStartClick()
        assertEquals(listOf(ActivityType.CYCLING), launcher.startedTypes)
    }

    @Test
    fun `pause resume and finish dialog interact with launcher and coordinator`() = runTest {
        val activeSession = ActivitySession(
            id = 1L,
            type = ActivityType.RUNNING,
            status = ActivityStatus.RECORDING,
            startedAtMillis = 1_000L,
            activeDurationMillis = 0L,
            lastResumedAtMillis = 1_000L,
        )
        val repository = FakeActivityRepository(initialSessions = listOf(activeSession))
        val scheduler = FakeActivityWorkScheduler()
        val coordinator = ActivityTrackingCoordinator(repository, scheduler, clockMillis = { 11_000L })
        val launcher = FakeTrackingServiceLauncher()

        val viewModel = ActivityRecordingViewModel(
            initialActivityType = ActivityType.RUNNING,
            activityRepository = repository,
            trackingCoordinator = coordinator,
            serviceLauncher = launcher,
            clockMillis = { 11_000L },
            enableTicker = false,
        )
        viewModel.onPermissionStatusUpdated(LocationPermissionUiStatus.GRANTED, false)

        viewModel.onPauseClick()
        assertEquals(1, launcher.pauseCount)

        viewModel.onRequestFinishClick()
        assertTrue(viewModel.uiState.value.showFinishConfirmation)

        viewModel.onDismissFinishDialog()
        assertFalse(viewModel.uiState.value.showFinishConfirmation)

        // When service is not running (e.g., recovered session), confirming finishes directly via coordinator
        viewModel.onRequestFinishClick()
        viewModel.onConfirmFinishClick()

        assertNotNull(viewModel.uiState.value.completedSession)
        assertEquals(ActivityStatus.COMPLETED, viewModel.uiState.value.completedSession?.status)
        assertEquals(listOf(1L), scheduler.consolidatedSessionIds)
    }
}
