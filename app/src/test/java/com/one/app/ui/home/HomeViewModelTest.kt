package com.one.app.ui.home

import com.one.app.domain.Character
import com.one.app.domain.Race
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
        val repository = FakeCharacterRepository(initialCharacter = expected)
        val viewModel = HomeViewModel(repository)

        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }

        assertEquals(HomeUiState.Loaded(expected), viewModel.uiState.value)
        collector.cancel()
    }

    @Test
    fun `emits Empty when repository has no character`() = runTest {
        val repository = FakeCharacterRepository(initialCharacter = null)
        val viewModel = HomeViewModel(repository)

        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }

        assertEquals(HomeUiState.Empty, viewModel.uiState.value)
        collector.cancel()
    }
}
