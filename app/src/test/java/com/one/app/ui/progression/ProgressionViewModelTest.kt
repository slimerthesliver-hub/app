package com.one.app.ui.progression

import com.one.app.domain.progression.AchievementProgress
import com.one.app.domain.progression.CharacterProgression
import com.one.app.domain.progression.QuestProgress
import com.one.app.testutil.FakeProgressionRepository
import com.one.app.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressionViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `exposes level snapshot quests and achievements from local repository`() = runTest {
        val quests = listOf(
            QuestProgress("weekly_3_days", "Passos Constantes", "Desc", "2026-12-14", 2, 3, 60, "dias", false, 1),
        )
        val achievements = listOf(
            AchievementProgress("first_run", "Primeira Corrida", "Desc", 30, true, 1_000L, 1),
        )
        val viewModel = ProgressionViewModel(
            FakeProgressionRepository(
                initialProgression = CharacterProgression(totalXp = 155, level = 2, updatedAtMillis = 1_000L),
                initialQuests = quests,
                initialAchievements = achievements,
            ),
        )

        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }

        val state = viewModel.uiState.value
        assertEquals(2, state.levelSnapshot.level)
        assertEquals(55, state.levelSnapshot.xpIntoCurrentLevel)
        assertEquals(150, state.levelSnapshot.xpRequiredForNextLevel)
        assertEquals(quests, state.quests)
        assertEquals(achievements, state.achievements)
        collector.cancel()
    }
}
