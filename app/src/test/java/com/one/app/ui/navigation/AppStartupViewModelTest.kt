package com.one.app.ui.navigation

import com.one.app.domain.Character
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.testutil.FakeActivityRepository
import com.one.app.testutil.FakeCharacterRepository
import com.one.app.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppStartupViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `routes to character creation when no character exists`() = runTest {
        val viewModel = AppStartupViewModel(
            characterRepository = FakeCharacterRepository(initialCharacter = null),
            activityRepository = FakeActivityRepository(),
        )

        assertEquals(
            StartupUiState.Ready(AppDestinations.CHARACTER_CREATION),
            viewModel.uiState.value,
        )
    }

    @Test
    fun `routes to home when character exists and no active session`() = runTest {
        val viewModel = AppStartupViewModel(
            characterRepository = FakeCharacterRepository(
                initialCharacter = Character(name = "Aria", race = Race.HUMANO),
            ),
            activityRepository = FakeActivityRepository(),
        )

        assertEquals(
            StartupUiState.Ready(AppDestinations.HOME),
            viewModel.uiState.value,
        )
    }

    @Test
    fun `routes directly to activity recording when open session exists`() = runTest {
        val activeSession = ActivitySession(
            id = 1L,
            type = ActivityType.CYCLING,
            status = ActivityStatus.PAUSED,
            startedAtMillis = 1_000L,
        )
        val viewModel = AppStartupViewModel(
            characterRepository = FakeCharacterRepository(
                initialCharacter = Character(name = "Aria", race = Race.HUMANO),
            ),
            activityRepository = FakeActivityRepository(initialSessions = listOf(activeSession)),
        )

        assertEquals(
            StartupUiState.Ready(AppDestinations.ACTIVITY_RECORDING_PATTERN),
            viewModel.uiState.value,
        )
    }
}
