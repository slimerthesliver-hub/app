package com.one.app.ui.creation

import com.one.app.domain.Character
import com.one.app.domain.Race
import com.one.app.testutil.FakeCharacterRepository
import com.one.app.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CharacterCreationViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `confirm with empty name and no race sets validation errors and does not save`() = runTest {
        val repository = FakeCharacterRepository()
        val viewModel = CharacterCreationViewModel(repository)

        viewModel.onConfirmClick()

        val state = viewModel.uiState.value
        assertEquals(CharacterNameError.EMPTY, state.nameError)
        assertTrue(state.raceError)
        assertTrue(repository.savedCharacters.isEmpty())
    }

    @Test
    fun `typing more than twenty characters sets TOO_LONG error immediately`() = runTest {
        val repository = FakeCharacterRepository()
        val viewModel = CharacterCreationViewModel(repository)

        viewModel.onNameChange("123456789012345678901")

        assertEquals(CharacterNameError.TOO_LONG, viewModel.uiState.value.nameError)
    }

    @Test
    fun `selecting race clears raceError`() = runTest {
        val repository = FakeCharacterRepository()
        val viewModel = CharacterCreationViewModel(repository)

        viewModel.onConfirmClick()
        assertTrue(viewModel.uiState.value.raceError)

        viewModel.onRaceSelected(Race.ELFO)

        assertEquals(Race.ELFO, viewModel.uiState.value.selectedRace)
        assertFalse(viewModel.uiState.value.raceError)
    }

    @Test
    fun `confirm with valid trimmed name and race saves normalized character and emits event`() = runTest {
        val repository = FakeCharacterRepository()
        val viewModel = CharacterCreationViewModel(repository)

        viewModel.onNameChange("  Thorin  ")
        viewModel.onRaceSelected(Race.ANAO)
        viewModel.onConfirmClick()

        val event = viewModel.events.first()
        assertEquals(CharacterCreationEvent.CharacterCreated, event)
        assertEquals(listOf(Character("Thorin", Race.ANAO)), repository.savedCharacters)
        assertFalse(viewModel.uiState.value.isSaving)
        assertNull(viewModel.uiState.value.nameError)
    }

    @Test
    fun `save failure surfaces saveError and stops loading`() = runTest {
        val repository = FakeCharacterRepository().apply {
            shouldFailOnSave = true
        }
        val viewModel = CharacterCreationViewModel(repository)

        viewModel.onNameChange("Grom")
        viewModel.onRaceSelected(Race.ORC)
        viewModel.onConfirmClick()

        val state = viewModel.uiState.value
        assertFalse(state.isSaving)
        assertTrue(state.saveError)
        assertTrue(repository.savedCharacters.isEmpty())
    }
}
