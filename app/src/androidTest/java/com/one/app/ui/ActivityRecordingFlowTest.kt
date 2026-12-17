package com.one.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.one.app.domain.Character
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStateMachine
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.GpsSignalStatus
import com.one.app.ui.activity.ActivityRecordingScreen
import com.one.app.ui.activity.ActivityRecordingTestTags
import com.one.app.ui.activity.ActivityRecordingUiState
import com.one.app.ui.activity.LocationPermissionUiStatus
import com.one.app.ui.home.HomeScreen
import com.one.app.ui.home.HomeTestTags
import com.one.app.ui.home.HomeUiState
import com.one.app.ui.theme.OneTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActivityRecordingFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun coarseOnlyPermissionDisablesStartAndShowsGuidanceCard() {
        composeTestRule.setContent {
            OneTheme {
                ActivityRecordingScreen(
                    uiState = ActivityRecordingUiState(
                        selectedType = ActivityType.RUNNING,
                        permissionStatus = LocationPermissionUiStatus.COARSE_ONLY,
                    ),
                    onActivityTypeSelected = {},
                    onRequestPermissionsClick = {},
                    onOpenAppSettingsClick = {},
                    onStartClick = {},
                    onPauseClick = {},
                    onResumeClick = {},
                    onRequestFinishClick = {},
                    onDismissFinishDialog = {},
                    onConfirmFinishClick = {},
                    onDismissLeaveDialog = {},
                    onConfirmLeaveToHome = {},
                    onReturnHomeClick = {},
                )
            }
        }

        composeTestRule
            .onNodeWithTag(ActivityRecordingTestTags.PERMISSION_CARD)
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithTag(ActivityRecordingTestTags.START_BUTTON)
            .assertIsNotEnabled()
    }

    @Test
    fun fullStartPauseResumeConfirmFinishFlowShowsSummary() {
        var state by mutableStateOf(
            ActivityRecordingUiState(
                selectedType = ActivityType.CYCLING,
                permissionStatus = LocationPermissionUiStatus.GRANTED,
                gpsSignalStatus = GpsSignalStatus.AVAILABLE,
            ),
        )
        var returnedHome = false

        composeTestRule.setContent {
            OneTheme {
                ActivityRecordingScreen(
                    uiState = state,
                    onActivityTypeSelected = { state = state.copy(selectedType = it) },
                    onRequestPermissionsClick = {},
                    onOpenAppSettingsClick = {},
                    onStartClick = {
                        val started = ActivityStateMachine.start(state.selectedType, nowMillis = 1_000L)
                        state = state.copy(activeSession = started.copy(id = 1L))
                    },
                    onPauseClick = {
                        val paused = ActivityStateMachine.pause(state.activeSession!!, nowMillis = 11_000L)
                        state = state.copy(
                            activeSession = paused,
                            elapsedDurationMillis = paused.activeDurationMillis,
                        )
                    },
                    onResumeClick = {
                        val resumed = ActivityStateMachine.resume(state.activeSession!!, nowMillis = 41_000L)
                        state = state.copy(activeSession = resumed)
                    },
                    onRequestFinishClick = { state = state.copy(showFinishConfirmation = true) },
                    onDismissFinishDialog = { state = state.copy(showFinishConfirmation = false) },
                    onConfirmFinishClick = {
                        val completed = ActivityStateMachine.complete(
                            state.activeSession!!.copy(totalDistanceMeters = 2_500.0),
                            nowMillis = 51_000L,
                        )
                        state = state.copy(
                            activeSession = null,
                            completedSession = completed,
                            elapsedDurationMillis = completed.activeDurationMillis,
                            showFinishConfirmation = false,
                        )
                    },
                    onDismissLeaveDialog = {},
                    onConfirmLeaveToHome = {},
                    onReturnHomeClick = { returnedHome = true },
                )
            }
        }

        composeTestRule.onNodeWithTag(ActivityRecordingTestTags.START_BUTTON).performClick()
        composeTestRule.onNodeWithTag(ActivityRecordingTestTags.PAUSE_BUTTON).assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag(ActivityRecordingTestTags.STATUS_TEXT).assertTextContains("Pausada", substring = true)

        composeTestRule.onNodeWithTag(ActivityRecordingTestTags.RESUME_BUTTON).assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag(ActivityRecordingTestTags.STATUS_TEXT).assertTextContains("Gravando", substring = true)

        composeTestRule.onNodeWithTag(ActivityRecordingTestTags.FINISH_BUTTON).performClick()
        composeTestRule.onNodeWithTag(ActivityRecordingTestTags.CANCEL_FINISH_BUTTON).performClick()
        composeTestRule.onNodeWithTag(ActivityRecordingTestTags.PAUSE_BUTTON).assertIsDisplayed()

        composeTestRule.onNodeWithTag(ActivityRecordingTestTags.FINISH_BUTTON).performClick()
        composeTestRule.onNodeWithTag(ActivityRecordingTestTags.CONFIRM_FINISH_BUTTON).performClick()

        composeTestRule.onNodeWithTag(ActivityRecordingTestTags.SUMMARY_CARD).assertIsDisplayed()
        composeTestRule.onNodeWithTag(ActivityRecordingTestTags.RETURN_HOME_BUTTON).performClick()
        assertTrue(returnedHome)
    }

    @Test
    fun homeWithActiveSessionShowsResumeBannerInsteadOfStartButtons() {
        composeTestRule.setContent {
            OneTheme {
                HomeScreen(
                    uiState = HomeUiState.Loaded(
                        character = Character(name = "Thorin", race = Race.ANAO),
                        activeSession = ActivitySession(
                            id = 1L,
                            type = ActivityType.RUNNING,
                            status = ActivityStatus.PAUSED,
                            startedAtMillis = 1_000L,
                        ),
                    ),
                )
            }
        }

        composeTestRule
            .onNodeWithTag(HomeTestTags.RESUME_ACTIVE_BUTTON)
            .assertIsDisplayed()
    }
}
