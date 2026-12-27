package com.one.app.ui.avatar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.one.app.domain.Character
import com.one.app.domain.CharacterRepository
import com.one.app.domain.avatar.AvatarCatalogDefaults
import com.one.app.domain.avatar.AvatarCosmeticItem
import com.one.app.domain.avatar.AvatarLoadout
import com.one.app.domain.avatar.AvatarRepository
import com.one.app.domain.avatar.AvatarSyncResult
import com.one.app.domain.avatar.CosmeticSlot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AvatarCustomizationUiState(
    val isLoading: Boolean = true,
    val character: Character? = null,
    val freeTestMode: Boolean = AvatarCatalogDefaults.FREE_TEST_MODE,
    val selectedSlot: CosmeticSlot = CosmeticSlot.ROAD_BIKE,
    val loadout: AvatarLoadout = AvatarLoadout.DEFAULT,
    val catalog: List<AvatarCosmeticItem> = AvatarCatalogDefaults.items,
    val isSaving: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
) {
    val itemsForSelectedSlot: List<AvatarCosmeticItem>
        get() = catalog
            .filter { it.slot == selectedSlot }
            .sortedBy { it.sortOrder }
}

class AvatarCustomizationViewModel(
    characterRepository: CharacterRepository,
    private val avatarRepository: AvatarRepository,
) : ViewModel() {

    private val selectedSlotFlow = MutableStateFlow(CosmeticSlot.ROAD_BIKE)
    private val saveStateFlow = MutableStateFlow(SaveFeedback())

    val uiState: StateFlow<AvatarCustomizationUiState> = combine(
        characterRepository.observeCharacter(),
        avatarRepository.observeOverview(),
        selectedSlotFlow,
        saveStateFlow,
    ) { character, overview, selectedSlot, feedback ->
        AvatarCustomizationUiState(
            isLoading = false,
            character = character,
            freeTestMode = overview.freeTestMode,
            selectedSlot = selectedSlot,
            loadout = overview.loadout,
            catalog = overview.catalog,
            isSaving = feedback.isSaving,
            statusMessage = feedback.statusMessage,
            errorMessage = feedback.errorMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AvatarCustomizationUiState(),
    )

    init {
        viewModelScope.launch {
            avatarRepository.refreshFromRemote()
        }
    }

    fun onSelectSlot(slot: CosmeticSlot) {
        selectedSlotFlow.value = slot
        saveStateFlow.value = saveStateFlow.value.copy(errorMessage = null)
    }

    fun onEquipCosmetic(item: AvatarCosmeticItem) {
        if (!item.isUnlocked) return
        val current = uiState.value.loadout
        if (current.equippedCodeFor(item.slot) == item.code) return

        val updated = current.withEquipped(item.slot, item.code)
        viewModelScope.launch {
            saveStateFlow.value = SaveFeedback(isSaving = true)
            when (val result = avatarRepository.saveLoadout(updated)) {
                AvatarSyncResult.Synced -> {
                    saveStateFlow.value = SaveFeedback(
                        isSaving = false,
                        statusMessage = "Visual salvo e sincronizado.",
                    )
                }

                AvatarSyncResult.SavedLocallyOnly -> {
                    saveStateFlow.value = SaveFeedback(
                        isSaving = false,
                        statusMessage = "Visual salvo neste aparelho.",
                    )
                }

                is AvatarSyncResult.Error -> {
                    saveStateFlow.value = SaveFeedback(
                        isSaving = false,
                        errorMessage = result.message,
                    )
                }
            }
        }
    }

    fun onResetDefaults() {
        viewModelScope.launch {
            saveStateFlow.value = SaveFeedback(isSaving = true)
            when (val result = avatarRepository.saveLoadout(AvatarLoadout.DEFAULT)) {
                AvatarSyncResult.Synced -> {
                    saveStateFlow.value = SaveFeedback(
                        isSaving = false,
                        statusMessage = "Visual restaurado para o conjunto inicial.",
                    )
                }

                AvatarSyncResult.SavedLocallyOnly -> {
                    saveStateFlow.value = SaveFeedback(
                        isSaving = false,
                        statusMessage = "Conjunto inicial aplicado localmente.",
                    )
                }

                is AvatarSyncResult.Error -> {
                    saveStateFlow.value = SaveFeedback(
                        isSaving = false,
                        errorMessage = result.message,
                    )
                }
            }
        }
    }

    private data class SaveFeedback(
        val isSaving: Boolean = false,
        val statusMessage: String? = null,
        val errorMessage: String? = null,
    )

    companion object {
        fun factory(
            characterRepository: CharacterRepository,
            avatarRepository: AvatarRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AvatarCustomizationViewModel(
                    characterRepository = characterRepository,
                    avatarRepository = avatarRepository,
                ) as T
        }
    }
}
