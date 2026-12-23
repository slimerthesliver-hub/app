package com.one.app.ui.navigation

import com.one.app.domain.Character
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.auth.AuthSession
import com.one.app.testutil.FakeActivityRepository
import com.one.app.testutil.FakeAuthRepository
import com.one.app.testutil.FakeCharacterRepository
import com.one.app.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppStartupViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `unauthenticated user without character starts on AUTH`() = runTest {
        val vm = AppStartupViewModel(
            characterRepository = FakeCharacterRepository(),
            activityRepository = FakeActivityRepository(),
            authRepository = FakeAuthRepository(initialSession = null),
        )
        advanceUntilIdle()
        assertEquals(StartupUiState.Ready(AppDestinations.AUTH), vm.uiState.value)
    }

    @Test
    fun `authenticated user without character starts on CHARACTER_CREATION`() = runTest {
        val session = AuthSession("u1", "novo@example.com", "tok", "ref", 9_999_999_999L)
        val vm = AppStartupViewModel(
            characterRepository = FakeCharacterRepository(),
            activityRepository = FakeActivityRepository(),
            authRepository = FakeAuthRepository(initialSession = session),
        )
        advanceUntilIdle()
        assertEquals(StartupUiState.Ready(AppDestinations.CHARACTER_CREATION), vm.uiState.value)
    }

    @Test
    fun `authenticated user with character starts on HOME`() = runTest {
        val session = AuthSession("u1", "leo@example.com", "tok", "ref", 9_999_999_999L)
        val vm = AppStartupViewModel(
            characterRepository = FakeCharacterRepository(Character("Leonardo", Race.ELFO)),
            activityRepository = FakeActivityRepository(),
            authRepository = FakeAuthRepository(initialSession = session),
        )
        advanceUntilIdle()
        assertEquals(StartupUiState.Ready(AppDestinations.HOME), vm.uiState.value)
    }

    @Test
    fun `user with active recording resumes ACTIVITY_RECORDING`() = runTest {
        val actRepo = FakeActivityRepository()
        actRepo.createSession(
            ActivitySession(
                type = ActivityType.RUNNING,
                status = ActivityStatus.RECORDING,
                startedAtMillis = 1_000L,
            ),
        )
        val session = AuthSession("u1", "leo@example.com", "tok", "ref", 9_999_999_999L)
        val vm = AppStartupViewModel(
            characterRepository = FakeCharacterRepository(Character("Leonardo", Race.ELFO)),
            activityRepository = actRepo,
            authRepository = FakeAuthRepository(initialSession = session),
        )
        advanceUntilIdle()
        assertEquals(StartupUiState.Ready(AppDestinations.ACTIVITY_RECORDING_PATTERN), vm.uiState.value)
    }
}
