package com.one.app.ui.home

import com.one.app.domain.Character
import com.one.app.domain.Race
import com.one.app.domain.auth.AuthSession
import com.one.app.domain.auth.DeleteAccountResult
import com.one.app.testutil.FakeActivityRepository
import com.one.app.testutil.FakeAuthRepository
import com.one.app.testutil.FakeCharacterRepository
import com.one.app.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelAccountDeletionTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `deleteAccountConfirmed triggers callback and clears session on success`() = runTest {
        val charRepo = FakeCharacterRepository(Character("Thorin", Race.ANAO))
        val actRepo = FakeActivityRepository()
        val authRepo = FakeAuthRepository(
            initialSession = AuthSession("u1", "thorin@example.com", "tok", "ref", 9_999_999_999L),
        ).apply {
            deleteAccountResult = DeleteAccountResult.Deleted
        }

        val vm = HomeViewModel(
            characterRepository = charRepo,
            activityRepository = actRepo,
            authRepository = authRepo,
        )
        val collector = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        var callbackInvoked = false
        vm.onDeleteAccountConfirmed { callbackInvoked = true }
        advanceUntilIdle()

        assertEquals(1, authRepo.deleteAccountCount)
        assertTrue(callbackInvoked)
        assertNull(authRepo.currentSession.value)
        collector.cancel()
    }

    @Test
    fun `deleteAccountConfirmed exposes error message when offline`() = runTest {
        val charRepo = FakeCharacterRepository(Character("Thorin", Race.ANAO))
        val actRepo = FakeActivityRepository()
        val authRepo = FakeAuthRepository(
            initialSession = AuthSession("u1", "thorin@example.com", "tok", "ref", 9_999_999_999L),
        ).apply {
            deleteAccountResult = DeleteAccountResult.NetworkError
        }

        val vm = HomeViewModel(
            characterRepository = charRepo,
            activityRepository = actRepo,
            authRepository = authRepo,
        )
        val collector = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        var callbackInvoked = false
        vm.onDeleteAccountConfirmed { callbackInvoked = true }
        advanceUntilIdle()

        assertFalse(callbackInvoked)
        val state = vm.uiState.value as HomeUiState.Loaded
        assertFalse(state.isDeletingAccount)
        assertNotNull(state.accountActionError)
        collector.cancel()
    }
}
