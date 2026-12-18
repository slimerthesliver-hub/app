package com.one.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.one.app.domain.Character
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.sync.SyncStatus
import com.one.app.ui.auth.AuthMode
import com.one.app.ui.auth.AuthScreen
import com.one.app.ui.auth.AuthTestTags
import com.one.app.ui.auth.AuthUiState
import com.one.app.ui.home.HomeScreen
import com.one.app.ui.home.HomeTestTags
import com.one.app.ui.home.HomeUiState
import com.one.app.ui.theme.OneTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AuthAndSyncFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun authScreenDisplaysModeChipsInputsAndErrorMessage() {
        composeTestRule.setContent {
            OneTheme {
                AuthScreen(
                    uiState = AuthUiState(
                        mode = AuthMode.SIGN_IN,
                        email = "hero@example.com",
                        errorMessage = "E-mail ou senha inválidos.",
                    ),
                    onModeSelected = {},
                    onEmailChange = {},
                    onPasswordChange = {},
                    onSubmitClick = {},
                    onBackClick = {},
                )
            }
        }

        composeTestRule.onNodeWithTag(AuthTestTags.SIGN_IN_CHIP).assertIsDisplayed()
        composeTestRule.onNodeWithTag(AuthTestTags.SIGN_UP_CHIP).assertIsDisplayed()
        composeTestRule.onNodeWithTag(AuthTestTags.EMAIL_INPUT).assertIsDisplayed()
        composeTestRule.onNodeWithTag(AuthTestTags.PASSWORD_INPUT).assertIsDisplayed()
        composeTestRule.onNodeWithTag(AuthTestTags.ERROR_TEXT).assertIsDisplayed()
    }

    @Test
    fun homeShowsSyncNowButtonWhenSignedInAndPendingStatusOnActivity() {
        val pendingSession = ActivitySession(
            id = 5L,
            clientId = "sync-test-5",
            type = ActivityType.RUNNING,
            status = ActivityStatus.COMPLETED,
            startedAtMillis = 0L,
            endedAtMillis = 10_000L,
            activeDurationMillis = 10_000L,
            totalDistanceMeters = 100.0,
            syncStatus = SyncStatus.PENDING,
        )

        composeTestRule.setContent {
            OneTheme {
                HomeScreen(
                    uiState = HomeUiState.Loaded(
                        character = Character("Thorin", Race.ANAO),
                        completedSessions = listOf(pendingSession),
                        signedInEmail = "hero@example.com",
                        pendingSyncCount = 1,
                    ),
                )
            }
        }

        composeTestRule.onNodeWithTag(HomeTestTags.SYNC_NOW_BUTTON).performScrollTo().assertIsDisplayed()
        composeTestRule
            .onNodeWithTag(HomeTestTags.completedSessionCard(5L))
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Pendente de sincronização", substring = true)
    }
}
