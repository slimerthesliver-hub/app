package com.one.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.one.app.domain.Character
import com.one.app.domain.CharacterRepository
import com.one.app.domain.Race
import com.one.app.ui.creation.CharacterCreationTestTags
import com.one.app.ui.home.HomeTestTags
import com.one.app.ui.navigation.AppNavHost
import com.one.app.ui.theme.OneTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CharacterCreationFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun creationScreenShowsAllFourRacesAndValidatesEmptySubmission() {
        val repository = InMemoryCharacterRepository()
        composeTestRule.setContent {
            OneTheme {
                AppNavHost(characterRepository = repository)
            }
        }

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.CONFIRM_BUTTON)
            .performClick()

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.NAME_ERROR, useUnmergedTree = true)
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.CREATION_LIST)
            .performScrollToNode(hasTestTag(CharacterCreationTestTags.RACE_ERROR))
        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.RACE_ERROR)
            .assertIsDisplayed()

        Race.entries.forEach { race ->
            composeTestRule
                .onNodeWithTag(CharacterCreationTestTags.CREATION_LIST)
                .performScrollToNode(hasTestTag(CharacterCreationTestTags.raceCard(race)))
            composeTestRule
                .onNodeWithTag(CharacterCreationTestTags.raceCard(race))
                .assertIsDisplayed()
        }
    }

    @Test
    fun creatingCharacterSavesAndNavigatesToHome() {
        val repository = InMemoryCharacterRepository()
        composeTestRule.setContent {
            OneTheme {
                AppNavHost(characterRepository = repository)
            }
        }

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.NAME_INPUT)
            .performTextInput("  Gimli  ")

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.CREATION_LIST)
            .performScrollToNode(hasTestTag(CharacterCreationTestTags.raceCard(Race.ANAO)))
        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.raceCard(Race.ANAO))
            .performClick()

        composeTestRule
            .onNodeWithTag(CharacterCreationTestTags.CONFIRM_BUTTON)
            .performClick()

        composeTestRule
            .onNodeWithTag(HomeTestTags.CHARACTER_NAME)
            .assertIsDisplayed()
            .assertTextContains("Gimli")

        composeTestRule
            .onNodeWithTag(HomeTestTags.CHARACTER_RACE)
            .assertIsDisplayed()
            .assertTextContains("Anão", substring = true)

        assertEquals(Character(name = "Gimli", race = Race.ANAO), repository.current)
    }

    @Test
    fun existingCharacterOpensDirectlyOnHome() {
        val repository = InMemoryCharacterRepository(
            initial = Character(name = "Lira", race = Race.ELFO),
        )
        composeTestRule.setContent {
            OneTheme {
                AppNavHost(characterRepository = repository)
            }
        }

        composeTestRule
            .onNodeWithTag(HomeTestTags.CHARACTER_NAME)
            .assertIsDisplayed()
            .assertTextContains("Lira")

        composeTestRule
            .onNodeWithTag(HomeTestTags.CHARACTER_RACE)
            .assertIsDisplayed()
            .assertTextContains("Elfo", substring = true)
    }

    private class InMemoryCharacterRepository(
        initial: Character? = null,
    ) : CharacterRepository {
        private val state = MutableStateFlow(initial)
        val current: Character? get() = state.value

        override fun observeCharacter(): Flow<Character?> = state.asStateFlow()

        override suspend fun getCharacter(): Character? = state.value

        override suspend fun saveCharacter(character: Character) {
            state.value = character
        }
    }
}
