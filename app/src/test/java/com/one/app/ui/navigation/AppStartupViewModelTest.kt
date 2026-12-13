package com.one.app.ui.navigation

import com.one.app.domain.Character
import com.one.app.domain.Race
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
        val repository = FakeCharacterRepository(initialCharacter = null)
        val viewModel = AppStartupViewModel(repository)

        assertEquals(
            StartupUiState.Ready(AppDestinations.CHARACTER_CREATION),
            viewModel.uiState.value,
        )
    }

    @Test
    fun `routes to home when character already exists`() = runTest {
        val repository = FakeCharacterRepository(
            initialCharacter = Character(name = "Aria", race = Race.HUMANO),
        )
        val viewModel = AppStartupViewModel(repository)

        assertEquals(
            StartupUiState.Ready(AppDestinations.HOME),
            viewModel.uiState.value,
        )
    }
}
