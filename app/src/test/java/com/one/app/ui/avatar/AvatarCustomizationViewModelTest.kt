package com.one.app.ui.avatar

import com.one.app.domain.Character
import com.one.app.domain.CharacterGender
import com.one.app.domain.Race
import com.one.app.domain.avatar.AvatarCatalogDefaults
import com.one.app.domain.avatar.AvatarLoadout
import com.one.app.domain.avatar.AvatarOverview
import com.one.app.domain.avatar.AvatarRepository
import com.one.app.domain.avatar.AvatarSyncResult
import com.one.app.domain.avatar.CosmeticSlot
import com.one.app.testutil.FakeCharacterRepository
import com.one.app.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AvatarCustomizationViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeAvatarRepository(
        private val saveResult: AvatarSyncResult = AvatarSyncResult.Synced,
    ) : AvatarRepository {
        val loadoutFlow = MutableStateFlow(AvatarLoadout.DEFAULT)
        var refreshCalls = 0

        override fun observeLoadout(): Flow<AvatarLoadout> = loadoutFlow

        override suspend fun getLoadout(): AvatarLoadout = loadoutFlow.value

        override fun observeOverview(): Flow<AvatarOverview> = loadoutFlow.map {
            AvatarOverview(
                freeTestMode = true,
                loadout = it,
                catalog = AvatarCatalogDefaults.items,
            )
        }

        override suspend fun saveLoadout(loadout: AvatarLoadout): AvatarSyncResult {
            loadoutFlow.value = loadout
            return saveResult
        }

        override suspend fun refreshFromRemote(): AvatarSyncResult {
            refreshCalls++
            return AvatarSyncResult.Synced
        }

        override suspend fun clearLocalAvatar() {
            loadoutFlow.value = AvatarLoadout.DEFAULT
        }
    }

    @Test
    fun equipsRoadBikeAndTitleAndResetsToDefault() = runTest {
        val charRepo = FakeCharacterRepository(
            Character(name = "Leonardo", race = Race.ELFO, gender = CharacterGender.MASCULINO),
        )
        val avatarRepo = FakeAvatarRepository(saveResult = AvatarSyncResult.Synced)
        val vm = AvatarCustomizationViewModel(charRepo, avatarRepo)

        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(1, avatarRepo.refreshCalls)
        assertEquals(CosmeticSlot.ROAD_BIKE, vm.uiState.value.selectedSlot)
        assertTrue(vm.uiState.value.freeTestMode)
        assertEquals(4, vm.uiState.value.itemsForSelectedSlot.size)

        val obsidianBike = AvatarCatalogDefaults.findByCode("bike_obsidiana_forja")!!
        vm.onEquipCosmetic(obsidianBike)
        advanceUntilIdle()
        assertEquals("bike_obsidiana_forja", vm.uiState.value.loadout.roadBikeCode)

        vm.onSelectSlot(CosmeticSlot.TITLE)
        advanceUntilIdle()
        assertEquals(CosmeticSlot.TITLE, vm.uiState.value.selectedSlot)

        val masterTitle = AvatarCatalogDefaults.findByCode("title_mestre_reinos")!!
        vm.onEquipCosmetic(masterTitle)
        advanceUntilIdle()
        assertEquals("title_mestre_reinos", vm.uiState.value.loadout.titleCode)

        vm.onResetDefaults()
        advanceUntilIdle()
        assertEquals(AvatarLoadout.DEFAULT, vm.uiState.value.loadout)

        collectJob.cancel()
    }
}
