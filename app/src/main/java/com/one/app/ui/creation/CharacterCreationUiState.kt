package com.one.app.ui.creation

import com.one.app.domain.CharacterGender
import com.one.app.domain.Race

enum class CharacterNameError {
    EMPTY,
    TOO_LONG,
    LINE_BREAK,
}

/**
 * Estado imutável da tela de criação de personagem.
 */
data class CharacterCreationUiState(
    val name: String = "",
    val selectedGender: CharacterGender = CharacterGender.MASCULINO,
    val selectedRace: Race? = null,
    val nameError: CharacterNameError? = null,
    val raceError: Boolean = false,
    val isSaving: Boolean = false,
    val saveError: Boolean = false,
)

sealed interface CharacterCreationEvent {
    data object CharacterCreated : CharacterCreationEvent
}
