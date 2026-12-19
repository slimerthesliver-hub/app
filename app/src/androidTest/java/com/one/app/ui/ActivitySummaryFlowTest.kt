package com.one.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.one.app.domain.Character
import com.one.app.domain.CharacterRepository
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivityRoute
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivitySummaryCalculator
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.TrackPoint
import com.one.app.tracking.ActivityTrackingCoordinator
import com.one.app.tracking.ActivityWorkScheduler
import com.one.app.tracking.TrackingServiceLauncher
import com.one.app.ui.home.HomeTestTags
import com.one.app.ui.navigation.AppNavHost
import com.one.app.ui.summary.ActivitySummaryScreen
import com.one.app.ui.summary.ActivitySummaryTestTags
import com.one.app.ui.summary.ActivitySummaryUiState
import com.one.app.ui.theme.OneTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActivitySummaryFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun runningSummaryDisplaysPaceAndOfflineRouteFallback() {
        // Exemplo ilustrativo de corrida com 2 pontos para validar exibição offline
        val examplePoints = listOf(
            TrackPoint(1L, 1L, segmentIndex = 0, latitude = 0.0, longitude = 0.0, timestampMillis = 0L, accuracyMeters = 5f, speedMetersPerSecond = 3.0f),
            TrackPoint(2L, 1L, segmentIndex = 0, latitude = 0.001, longitude = 0.001, timestampMillis = 50_000L, accuracyMeters = 5f, speedMetersPerSecond = 3.5f),
        )
        val computed = ActivitySummaryCalculator.computeMetrics(ActivityType.RUNNING, 50_000L, examplePoints)
        val session = ActivitySession(
            id = 1L,
            type = ActivityType.RUNNING,
            status = ActivityStatus.COMPLETED,
            startedAtMillis = 0L,
            endedAtMillis = 50_000L,
            activeDurationMillis = 50_000L,
            totalDistanceMeters = computed.totalDistanceMeters,
            averageSpeedMps = computed.averageSpeedMps,
            maxSpeedMps = computed.maxSpeedMps,
            averagePaceSecondsPerKm = computed.averagePaceSecondsPerKm,
            validPointCount = computed.validPointCount,
        )
        val route = ActivitySummaryCalculator.buildRoute(ActivityType.RUNNING, examplePoints)

        composeTestRule.setContent {
            OneTheme {
                ActivitySummaryScreen(
                    uiState = ActivitySummaryUiState.Loaded(session = session, route = route),
                    isOnline = false,
                    onReturnHomeClick = {},
                )
            }
        }

        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.DISTANCE).assertIsDisplayed()
        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.DURATION).assertIsDisplayed()
        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.AVG_SPEED).assertIsDisplayed()
        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.MAX_SPEED).assertIsDisplayed()
        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.PACE).assertIsDisplayed()
        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.MAP_OFFLINE_CANVAS).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.MAP_OFFLINE_BADGE).assertIsDisplayed()
    }

    @Test
    fun cyclingSummaryHidesPaceAndEmptyRouteShowsEmptyState() {
        val session = ActivitySession(
            id = 2L,
            type = ActivityType.CYCLING,
            status = ActivityStatus.COMPLETED,
            startedAtMillis = 0L,
            endedAtMillis = 30_000L,
            activeDurationMillis = 30_000L,
            totalDistanceMeters = 0.0,
        )
        val emptyRoute = ActivityRoute(emptyList(), null, null, null, 0)

        composeTestRule.setContent {
            OneTheme {
                ActivitySummaryScreen(
                    uiState = ActivitySummaryUiState.Loaded(session = session, route = emptyRoute),
                    isOnline = false,
                    onReturnHomeClick = {},
                )
            }
        }

        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.AVG_SPEED).assertTextContains("-- km/h")
        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.PACE).assertDoesNotExist()
        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.MAP_EMPTY_STATE).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun tappingCompletedActivityInHomeOpensSummaryOffline() {
        val examplePoints = listOf(
            TrackPoint(1L, 7L, segmentIndex = 0, latitude = 0.0, longitude = 0.0, timestampMillis = 0L, accuracyMeters = 5f, speedMetersPerSecond = 3.0f),
            TrackPoint(2L, 7L, segmentIndex = 0, latitude = 0.001, longitude = 0.0, timestampMillis = 35_000L, accuracyMeters = 5f, speedMetersPerSecond = 3.4f),
        )
        val computed = ActivitySummaryCalculator.computeMetrics(ActivityType.RUNNING, 35_000L, examplePoints)
        val savedSession = ActivitySession(
            id = 7L,
            type = ActivityType.RUNNING,
            status = ActivityStatus.COMPLETED,
            startedAtMillis = 0L,
            endedAtMillis = 35_000L,
            activeDurationMillis = 35_000L,
            totalDistanceMeters = computed.totalDistanceMeters,
            averageSpeedMps = computed.averageSpeedMps,
            maxSpeedMps = computed.maxSpeedMps,
            averagePaceSecondsPerKm = computed.averagePaceSecondsPerKm,
            validPointCount = computed.validPointCount,
        )
        val characterRepo = object : CharacterRepository {
            private val flow = MutableStateFlow<Character?>(Character("Thorin", Race.ANAO))
            override fun observeCharacter(): Flow<Character?> = flow.asStateFlow()
            override suspend fun getCharacter(): Character? = flow.value
            override suspend fun saveCharacter(character: Character) { flow.value = character }
        }
        val activityRepo = object : ActivityRepository {
            private val sessions = MutableStateFlow(listOf(savedSession))
            private val points = MutableStateFlow(examplePoints)
            override fun observeActiveSession(): Flow<ActivitySession?> = MutableStateFlow(null)
            override suspend fun getActiveSession(): ActivitySession? = null
            override fun observeSession(sessionId: Long): Flow<ActivitySession?> =
                sessions.map { list -> list.firstOrNull { it.id == sessionId } }
            override suspend fun getSession(sessionId: Long): ActivitySession? =
                sessions.value.firstOrNull { it.id == sessionId }
            override fun observeCompletedSessions(): Flow<List<ActivitySession>> = sessions.asStateFlow()
            override fun observeTrackPoints(sessionId: Long): Flow<List<TrackPoint>> = points.asStateFlow()
            override suspend fun createSession(session: ActivitySession): Long = 7L
            override suspend fun updateSession(session: ActivitySession) = Unit
            override suspend fun addTrackPoint(point: TrackPoint) = Unit
            override suspend fun getTrackPoints(sessionId: Long): List<TrackPoint> = points.value
            override suspend fun getLastTrackPoint(sessionId: Long): TrackPoint? = points.value.lastOrNull()
        }
        val noOpWork = object : ActivityWorkScheduler {
            override fun scheduleSessionConsolidation(sessionId: Long) = Unit
            override fun scheduleInterruptedRecovery() = Unit
        }
        val noOpLauncher = object : TrackingServiceLauncher {
            override fun startTracking(type: ActivityType) = Unit
            override fun pauseTracking() = Unit
            override fun resumeTracking() = Unit
            override fun stopTracking() = Unit
        }

        composeTestRule.setContent {
            OneTheme {
                AppNavHost(
                    characterRepository = characterRepo,
                    activityRepository = activityRepo,
                    trackingCoordinator = ActivityTrackingCoordinator(activityRepo, noOpWork),
                    trackingServiceLauncher = noOpLauncher,
                    isOnlineOverride = false,
                )
            }
        }

        composeTestRule
            .onNodeWithTag(HomeTestTags.completedSessionCard(7L))
            .performScrollTo()
            .performClick()

        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.PACE).assertIsDisplayed()
        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.MAP_OFFLINE_CANVAS).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun tappingRouteMapOpensAndClosesFullScreenViewer() {
        val examplePoints = listOf(
            TrackPoint(1L, 1L, segmentIndex = 0, latitude = 0.0, longitude = 0.0, timestampMillis = 0L, accuracyMeters = 5f, speedMetersPerSecond = 3.0f),
            TrackPoint(2L, 1L, segmentIndex = 0, latitude = 0.001, longitude = 0.001, timestampMillis = 50_000L, accuracyMeters = 5f, speedMetersPerSecond = 3.5f),
        )
        val computed = ActivitySummaryCalculator.computeMetrics(ActivityType.CYCLING, 50_000L, examplePoints)
        val session = ActivitySession(
            id = 1L,
            type = ActivityType.CYCLING,
            status = ActivityStatus.COMPLETED,
            startedAtMillis = 0L,
            endedAtMillis = 50_000L,
            activeDurationMillis = 50_000L,
            totalDistanceMeters = computed.totalDistanceMeters,
            averageSpeedMps = computed.averageSpeedMps,
            maxSpeedMps = computed.maxSpeedMps,
            validPointCount = computed.validPointCount,
        )
        val route = ActivitySummaryCalculator.buildRoute(ActivityType.CYCLING, examplePoints)

        composeTestRule.setContent {
            OneTheme {
                ActivitySummaryScreen(
                    uiState = ActivitySummaryUiState.Loaded(session = session, route = route),
                    isOnline = false,
                    onReturnHomeClick = {},
                )
            }
        }

        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.MAP_EXPAND_BUTTON)
            .performScrollTo()
            .performClick()

        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.MAP_FULLSCREEN_DIALOG).assertIsDisplayed()
        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.MAP_FULLSCREEN_CLOSE).performClick()
        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.MAP_FULLSCREEN_DIALOG).assertDoesNotExist()
    }
}
