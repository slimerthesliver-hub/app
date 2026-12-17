package com.one.app.ui.home

import com.one.app.domain.Character
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.testutil.FakeActivityRepository
import com.one.app.testutil.FakeCharacterRepository
import com.one.app.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `emits Loaded when repository holds a character`() = runTest {
        val expected = Character(name = "Legolas", race = Race.ELFO)
        val characterRepository = FakeCharacterRepository(initialCharacter = expected)
        val activityRepository = FakeActivityRepository()
        val viewModel = HomeViewModel(characterRepository, activityRepository)

        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }

        assertEquals(HomeUiState.Loaded(character = expected), viewModel.uiState.value)
        collector.cancel()
    }

    @Test
    fun `emits Loaded with active and completed sessions`() = runTest {
        val character = Character(name = "Thorin", race = Race.ANAO)
        val active = ActivitySession(
            id = 2L,
            type = ActivityType.CYCLING,
            status = ActivityStatus.PAUSED,
            startedAtMillis = 2_000L,
            activeDurationMillis = 60_000L,
        )
        val completed = ActivitySession(
            id = 1L,
            type = ActivityType.RUNNING,
            status = ActivityStatus.COMPLETED,
            startedAtMillis = 1_000L,
            endedAtMillis = 5_000L,
            activeDurationMillis = 4_000L,
            totalDistanceMeters = 1_200.0,
        )
        val viewModel = HomeViewModel(
            characterRepository = FakeCharacterRepository(initialCharacter = character),
            activityRepository = FakeActivityRepository(initialSessions = listOf(completed, active)),
        )

        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }

        assertEquals(
            HomeUiState.Loaded(
                character = character,
                activeSession = active,
                completedSessions = listOf(completed),
            ),
            viewModel.uiState.value,
        )
        collector.cancel()
    }

    @Test
    fun `emits Empty when repository has no character`() = runTest {
        val viewModel = HomeViewModel(
            characterRepository = FakeCharacterRepository(initialCharacter = null),
            activityRepository = FakeActivityRepository(),
        )

        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }

        assertEquals(HomeUiState.Empty, viewModel.uiState.value)
        collector.cancel()
    }
}
