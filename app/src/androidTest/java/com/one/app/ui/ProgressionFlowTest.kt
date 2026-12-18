package com.one.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.one.app.domain.Character
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivityRoute
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.progression.AchievementProgress
import com.one.app.domain.progression.ActivityXpStatus
import com.one.app.domain.progression.CharacterProgression
import com.one.app.domain.progression.LevelProgressCalculator
import com.one.app.domain.progression.QuestProgress
import com.one.app.domain.sync.SyncStatus
import com.one.app.ui.home.HomeScreen
import com.one.app.ui.home.HomeTestTags
import com.one.app.ui.home.HomeUiState
import com.one.app.ui.progression.ProgressionScreen
import com.one.app.ui.progression.ProgressionTestTags
import com.one.app.ui.progression.ProgressionUiState
import com.one.app.ui.summary.ActivitySummaryScreen
import com.one.app.ui.summary.ActivitySummaryTestTags
import com.one.app.ui.summary.ActivitySummaryUiState
import com.one.app.ui.theme.OneTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProgressionFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun summaryShowsPendingXpOfflineAndValidatedXpWithLevelUpWhenSynced() {
        val syncedSession = ActivitySession(
            id = 1L,
            clientId = "prog-ui-1",
            type = ActivityType.RUNNING,
            status = ActivityStatus.COMPLETED,
            startedAtMillis = 0L,
            endedAtMillis = 1_200_000L,
            activeDurationMillis = 1_200_000L,
            totalDistanceMeters = 3_000.0,
            syncStatus = SyncStatus.SYNCED,
            xpAwarded = 125,
            bonusXpAwarded = 30,
            xpStatus = ActivityXpStatus.AWARDED,
            leveledUp = true,
        )

        composeTestRule.setContent {
            OneTheme {
                ActivitySummaryScreen(
                    uiState = ActivitySummaryUiState.Loaded(
                        session = syncedSession,
                        route = ActivityRoute(emptyList(), null, null, null, 0),
                    ),
                    isOnline = false,
                    onReturnHomeClick = {},
                )
            }
        }

        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.XP_CARD).assertIsDisplayed()
        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.XP_TEXT).assertTextContains("+125 XP", substring = true)
        composeTestRule.onNodeWithTag(ActivitySummaryTestTags.LEVEL_UP_BADGE).assertIsDisplayed()
    }

    @Test
    fun progressionScreenDisplaysLevelQuestsAndAchievementsOffline() {
        val state = ProgressionUiState(
            progression = CharacterProgression(totalXp = 155, level = 2),
            levelSnapshot = LevelProgressCalculator.snapshotFromTotalXp(155),
            quests = listOf(
                QuestProgress("weekly_3_days", "Passos Constantes", "3 dias", "2026-12-14", 2, 3, 60, "dias", false, 1),
            ),
            achievements = listOf(
                AchievementProgress("first_run", "Primeira Corrida", "1ª corrida", 30, true, 1_000L, 1),
                AchievementProgress("first_ride", "Primeira Pedalada", "1ª pedalada", 30, false, null, 2),
            ),
        )

        composeTestRule.setContent {
            OneTheme {
                ProgressionScreen(
                    uiState = state,
                    onBackClick = {},
                )
            }
        }

        composeTestRule.onNodeWithTag(ProgressionTestTags.LEVEL_HEADER).assertIsDisplayed()
        composeTestRule.onNodeWithTag(ProgressionTestTags.questCard("weekly_3_days")).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag(ProgressionTestTags.achievementCard("first_run")).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag(ProgressionTestTags.achievementCard("first_ride")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun homeDisplaysCharacterLevelXpAndProgressionButton() {
        composeTestRule.setContent {
            OneTheme {
                HomeScreen(
                    uiState = HomeUiState.Loaded(
                        character = Character("Thorin", Race.ANAO),
                        progression = CharacterProgression(totalXp = 155, level = 2),
                        completedQuestsCount = 1,
                        totalQuestsCount = 3,
                        unlockedAchievementsCount = 2,
                        totalAchievementsCount = 5,
                    ),
                )
            }
        }

        composeTestRule.onNodeWithTag(HomeTestTags.CHARACTER_LEVEL).assertTextContains("Nível 2")
        composeTestRule.onNodeWithTag(HomeTestTags.CHARACTER_XP).assertTextContains("155", substring = true)
        composeTestRule.onNodeWithTag(HomeTestTags.OPEN_PROGRESSION_BUTTON).performScrollTo().assertIsDisplayed()
    }
}
