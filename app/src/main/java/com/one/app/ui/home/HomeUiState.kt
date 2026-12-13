package com.one.app.ui.home

import com.one.app.domain.Character

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Loaded(val character: Character) : HomeUiState
    data object Empty : HomeUiState
}
