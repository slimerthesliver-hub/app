package com.one.app.ui.auth

import com.one.app.domain.Character
import com.one.app.domain.Race
import com.one.app.domain.auth.AuthResult
import com.one.app.domain.auth.AuthSession
import com.one.app.sync.SyncOrchestrator
import com.one.app.testutil.FakeActivityRepository
import com.one.app.testutil.FakeActivityWorkScheduler
import com.one.app.testutil.FakeAuthRepository
import com.one.app.testutil.FakeCharacterRepository
import com.one.app.testutil.FakeRemoteSyncDataSource
import com.one.app.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `validates invalid email and short password before calling repository`() = runTest {
        val authRepo = FakeAuthRepository()
        val charRepo = FakeCharacterRepository()
        val actRepo = FakeActivityRepository()
        val viewModel = AuthViewModel(
            authRepository = authRepo,
            characterRepository = charRepo,
            syncOrchestrator = SyncOrchestrator(authRepo, charRepo, actRepo, FakeRemoteSyncDataSource()),
            workScheduler = FakeActivityWorkScheduler(),
        )

        viewModel.onEmailChange("invalido")
        viewModel.onPasswordChange("123456")
        viewModel.onSubmitClick()
        assertNotNull(viewModel.uiState.value.errorMessage)

        viewModel.onEmailChange("hero@example.com")
        viewModel.onPasswordChange("123")
        viewModel.onSubmitClick()
        assertNotNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun `sign in with existing character syncs and navigates to Home`() = runTest {
        val session = AuthSession("u1", "hero@example.com", "tok", "ref", 9_999_999_999L)
        val authRepo = FakeAuthRepository().apply {
            signInResult = AuthResult.Authenticated(session)
        }
        val charRepo = FakeCharacterRepository(Character("Thorin", Race.ANAO))
        val actRepo = FakeActivityRepository()
        val scheduler = FakeActivityWorkScheduler()
        val viewModel = AuthViewModel(
            authRepository = authRepo,
            characterRepository = charRepo,
            syncOrchestrator = SyncOrchestrator(authRepo, charRepo, actRepo, FakeRemoteSyncDataSource()),
            workScheduler = scheduler,
        )

        viewModel.onEmailChange("hero@example.com")
        viewModel.onPasswordChange("secret123")
        viewModel.onSubmitClick()

        assertEquals(AuthNavigationEvent.NavigateHome, viewModel.events.first())
        assertEquals(listOf(false), scheduler.syncForceFlags)
    }

    @Test
    fun `sign up requiring confirmation shows info message and switches to sign in mode`() = runTest {
        val authRepo = FakeAuthRepository().apply {
            signUpResult = AuthResult.ConfirmationRequired("new@example.com")
        }
        val charRepo = FakeCharacterRepository()
        val actRepo = FakeActivityRepository()
        val viewModel = AuthViewModel(
            authRepository = authRepo,
            characterRepository = charRepo,
            syncOrchestrator = SyncOrchestrator(authRepo, charRepo, actRepo, FakeRemoteSyncDataSource()),
            workScheduler = FakeActivityWorkScheduler(),
        )

        viewModel.onModeSelected(AuthMode.SIGN_UP)
        viewModel.onEmailChange("new@example.com")
        viewModel.onPasswordChange("secret123")
        viewModel.onSubmitClick()

        assertEquals(AuthMode.SIGN_IN, viewModel.uiState.value.mode)
        assertNotNull(viewModel.uiState.value.infoMessage)
    }
}
