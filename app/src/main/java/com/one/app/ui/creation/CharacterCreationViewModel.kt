package com.one.app.ui.creation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.one.app.domain.Character
import com.one.app.domain.CharacterGender
import com.one.app.domain.CharacterNameValidationResult
import com.one.app.domain.CharacterNameValidator
import com.one.app.domain.CharacterRepository
import com.one.app.domain.Race
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Gerencia o estado, validações e persistência da criação de personagem.
 */
class CharacterCreationViewModel(
    private val characterRepository: CharacterRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CharacterCreationUiState())
    val uiState: StateFlow<CharacterCreationUiState> = _uiState.asStateFlow()

    private val _events = Channel<CharacterCreationEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun onNameChange(newName: String) {
        val inlineError = when (CharacterNameValidator.validate(newName)) {
            CharacterNameValidationResult.ContainsLineBreak -> CharacterNameError.LINE_BREAK
            is CharacterNameValidationResult.TooLong -> CharacterNameError.TOO_LONG
            CharacterNameValidationResult.Empty,
            is CharacterNameValidationResult.Valid -> null
        }

        _uiState.update { current ->
            current.copy(
                name = newName,
                nameError = inlineError,
                saveError = false,
            )
        }
    }

    fun onGenderSelected(gender: CharacterGender) {
        _uiState.update { current ->
            current.copy(
                selectedGender = gender,
                saveError = false,
            )
        }
    }

    fun onRaceSelected(race: Race) {
        _uiState.update { current ->
            current.copy(
                selectedRace = race,
                raceError = false,
                saveError = false,
            )
        }
    }

    fun onConfirmClick() {
        val currentState = _uiState.value
        if (currentState.isSaving) return

        val validationResult = CharacterNameValidator.validate(currentState.name)
        val nameError = when (validationResult) {
            is CharacterNameValidationResult.Valid -> null
            CharacterNameValidationResult.Empty -> CharacterNameError.EMPTY
            is CharacterNameValidationResult.TooLong -> CharacterNameError.TOO_LONG
            CharacterNameValidationResult.ContainsLineBreak -> CharacterNameError.LINE_BREAK
        }
        val raceError = currentState.selectedRace == null

        if (nameError != null || raceError) {
            _uiState.update { state ->
                state.copy(
                    nameError = nameError,
                    raceError = raceError,
                )
            }
            return
        }

        val validName = (validationResult as CharacterNameValidationResult.Valid).normalizedName
        val selectedRace = requireNotNull(currentState.selectedRace)

        _uiState.update { it.copy(isSaving = true, saveError = false) }

        viewModelScope.launch {
            runCatching {
                characterRepository.saveCharacter(
                    Character(
                        name = validName,
                        race = selectedRace,
                        gender = currentState.selectedGender,
                    ),
                )
            }.onSuccess {
                _uiState.update { it.copy(isSaving = false) }
                _events.send(CharacterCreationEvent.CharacterCreated)
            }.onFailure {
                _uiState.update { it.copy(isSaving = false, saveError = true) }
            }
        }
    }

    companion object {
        fun factory(characterRepository: CharacterRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    CharacterCreationViewModel(characterRepository) as T
            }
    }
}
