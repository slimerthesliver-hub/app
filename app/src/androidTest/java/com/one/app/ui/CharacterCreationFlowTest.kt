package com.one.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.one.app.domain.Character
import com.one.app.domain.CharacterGender
import com.one.app.domain.CharacterRepository
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.TrackPoint
import com.one.app.tracking.ActivityTrackingCoordinator
import com.one.app.tracking.ActivityWorkScheduler
import com.one.app.tracking.TrackingServiceLauncher
import com.one.app.ui.creation.CharacterCreationTestTags
import com.one.app.ui.home.HomeTestTags
import com.one.app.ui.navigation.AppNavHost
import com.one.app.ui.theme.OneTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CharacterCreationFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun creationScreenShowsAllFourRacesAndValidatesEmptySubmission() {
        val characterRepository = InMemoryCharacterRepository()
        val activityRepository = InMemoryActivityRepository()
        composeTestRule.setContent {
            OneTheme {
                AppNavHost(
                    characterRepository = characterRepository,
                    activityRepository = activityRepository,
                    trackingCoordinator = ActivityTrackingCoordinator(activityRepository, NoOpWorkScheduler),
                    trackingServiceLauncher = NoOpServiceLauncher,
                )
            }
        }

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.CONFIRM_BUTTON)
            .performClick()

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.NAME_ERROR, useUnmergedTree = true)
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.CREATION_LIST)
            .performScrollToNode(hasTestTag(CharacterCreationTestTags.RACE_ERROR))
        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.RACE_ERROR)
            .assertIsDisplayed()

        Race.entries.forEach { race ->
            composeTestRule
                .onNodeWithTag(CharacterCreationTestTags.CREATION_LIST)
                .performScrollToNode(hasTestTag(CharacterCreationTestTags.raceCard(race)))
            composeTestRule
                .onNodeWithTag(CharacterCreationTestTags.raceCard(race))
                .assertIsDisplayed()
        }
    }

    @Test
    fun creatingCharacterSavesAndNavigatesToHome() {
        val characterRepository = InMemoryCharacterRepository()
        val activityRepository = InMemoryActivityRepository()
        composeTestRule.setContent {
            OneTheme {
                AppNavHost(
                    characterRepository = characterRepository,
                    activityRepository = activityRepository,
                    trackingCoordinator = ActivityTrackingCoordinator(activityRepository, NoOpWorkScheduler),
                    trackingServiceLauncher = NoOpServiceLauncher,
                )
            }
        }

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.NAME_INPUT)
            .performTextInput("  Gimli  ")

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.CREATION_LIST)
            .performScrollToNode(hasTestTag(CharacterCreationTestTags.raceCard(Race.ANAO)))
        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.raceCard(Race.ANAO))
            .performClick()

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.CONFIRM_BUTTON)
            .performClick()

        composeTestRule
            .onNodeWithTag(HomeTestTags.CHARACTER_NAME)
            .assertIsDisplayed()
            .assertTextContains("Gimli")

        composeTestRule
            .onNodeWithTag(HomeTestTags.CHARACTER_RACE)
            .assertIsDisplayed()
            .assertTextContains("Anão", substring = true)

        assertEquals(Character(name = "Gimli", race = Race.ANAO), characterRepository.current)
    }

    @Test
    fun existingCharacterOpensDirectlyOnHome() {
        val characterRepository = InMemoryCharacterRepository(
            initial = Character(name = "Lira", race = Race.ELFO),
        )
        val activityRepository = InMemoryActivityRepository()
        composeTestRule.setContent {
            OneTheme {
                AppNavHost(
                    characterRepository = characterRepository,
                    activityRepository = activityRepository,
                    trackingCoordinator = ActivityTrackingCoordinator(activityRepository, NoOpWorkScheduler),
                    trackingServiceLauncher = NoOpServiceLauncher,
                )
            }
        }

        composeTestRule
            .onNodeWithTag(HomeTestTags.CHARACTER_NAME)
            .assertIsDisplayed()
            .assertTextContains("Lira")

        composeTestRule
            .onNodeWithTag(HomeTestTags.CHARACTER_RACE)
            .assertIsDisplayed()
            .assertTextContains("Elfo", substring = true)
    }

    @Test
    fun selectingFemaleGenderUpdatesRaceLabelAndSavesGender() {
        val characterRepository = InMemoryCharacterRepository()
        val activityRepository = InMemoryActivityRepository()
        composeTestRule.setContent {
            OneTheme {
                AppNavHost(
                    characterRepository = characterRepository,
                    activityRepository = activityRepository,
                    trackingCoordinator = ActivityTrackingCoordinator(activityRepository, NoOpWorkScheduler),
                    trackingServiceLauncher = NoOpServiceLauncher,
                )
            }
        }

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.NAME_INPUT)
            .performTextInput("Arwen")

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.CREATION_LIST)
            .performScrollToNode(hasTestTag(CharacterCreationTestTags.genderChip(CharacterGender.FEMININO)))
        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.genderChip(CharacterGender.FEMININO))
            .performClick()

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.CREATION_LIST)
            .performScrollToNode(hasTestTag(CharacterCreationTestTags.raceCard(Race.ELFO)))
        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.raceCard(Race.ELFO))
            .performClick()

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.CONFIRM_BUTTON)
            .performClick()

        composeTestRule
            .onNodeWithTag(HomeTestTags.CHARACTER_RACE)
            .assertIsDisplayed()
            .assertTextContains("Elfa", substring = true)

        assertEquals(
            Character(name = "Arwen", race = Race.ELFO, gender = CharacterGender.FEMININO),
            characterRepository.current,
        )
    }

    private class InMemoryCharacterRepository(
        initial: Character? = null,
    ) : CharacterRepository {
        private val state = MutableStateFlow(initial)
        val current: Character? get() = state.value

        override fun observeCharacter(): Flow<Character?> = state.asStateFlow()

        override suspend fun getCharacter(): Character? = state.value

        override suspend fun saveCharacter(character: Character) {
            state.value = character
        }
    }

    private class InMemoryActivityRepository : ActivityRepository {
        private val sessions = MutableStateFlow<List<ActivitySession>>(emptyList())

        override fun observeActiveSession(): Flow<ActivitySession?> =
            sessions.map { list -> list.firstOrNull { it.status.isOpen } }

        override suspend fun getActiveSession(): ActivitySession? =
            sessions.value.firstOrNull { it.status.isOpen }

        override fun observeSession(sessionId: Long): Flow<ActivitySession?> =
            sessions.map { list -> list.firstOrNull { it.id == sessionId } }

        override suspend fun getSession(sessionId: Long): ActivitySession? =
            sessions.value.firstOrNull { it.id == sessionId }

        override fun observeCompletedSessions(): Flow<List<ActivitySession>> =
            sessions.map { list -> list.filter { it.status == ActivityStatus.COMPLETED } }

        override fun observeTrackPoints(sessionId: Long): Flow<List<TrackPoint>> =
            MutableStateFlow(emptyList())

        override suspend fun createSession(session: ActivitySession): Long = 1L

        override suspend fun updateSession(session: ActivitySession) = Unit

        override suspend fun addTrackPoint(point: TrackPoint) = Unit

        override suspend fun getTrackPoints(sessionId: Long): List<TrackPoint> = emptyList()

        override suspend fun getLastTrackPoint(sessionId: Long): TrackPoint? = null
    }

    private object NoOpWorkScheduler : ActivityWorkScheduler {
        override fun scheduleSessionConsolidation(sessionId: Long) = Unit
        override fun scheduleInterruptedRecovery() = Unit
    }

    private object NoOpServiceLauncher : TrackingServiceLauncher {
        override fun startTracking(type: ActivityType) = Unit
        override fun pauseTracking() = Unit
        override fun resumeTracking() = Unit
        override fun stopTracking() = Unit
    }
}
