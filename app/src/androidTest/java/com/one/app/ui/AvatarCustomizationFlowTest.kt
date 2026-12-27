package com.one.app.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.one.app.data.local.AppDatabase
import com.one.app.data.repository.HybridAvatarRepository
import com.one.app.data.repository.RoomActivityRepository
import com.one.app.data.repository.RoomCharacterRepository
import com.one.app.domain.Character
import com.one.app.domain.CharacterGender
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.avatar.CosmeticSlot
import com.one.app.tracking.ActivityTrackingCoordinator
import com.one.app.tracking.ActivityWorkScheduler
import com.one.app.tracking.TrackingServiceLauncher
import com.one.app.ui.avatar.AvatarCardTestTags
import com.one.app.ui.avatar.AvatarCustomizationTestTags
import com.one.app.ui.home.HomeTestTags
import com.one.app.ui.navigation.AppNavHost
import com.one.app.ui.theme.OneTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AvatarCustomizationFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun homeOpensAvatarCustomizationAndPersistsSelectedRoadBikeAndTitle() {
        val characterRepo = RoomCharacterRepository(db.characterDao())
        val activityRepo = RoomActivityRepository(db.activityDao())
        val avatarRepo = HybridAvatarRepository(avatarDao = db.avatarDao())

        runBlocking {
            characterRepo.saveCharacter(
                Character(name = "Leonardo", race = Race.ELFO, gender = CharacterGender.MASCULINO),
            )
        }

        val noOpWork = object : ActivityWorkScheduler {
            override fun scheduleSessionConsolidation(sessionId: Long) = Unit
            override fun scheduleInterruptedRecovery() = Unit
            override fun scheduleSync(forceRetryFailed: Boolean) = Unit
        }
        val coordinator = ActivityTrackingCoordinator(activityRepo, noOpWork)
        val noOpLauncher = object : TrackingServiceLauncher {
            override fun startTracking(type: ActivityType) = Unit
            override fun pauseTracking() = Unit
            override fun resumeTracking() = Unit
            override fun stopTracking() = Unit
        }

        composeRule.setContent {
            OneTheme {
                AppNavHost(
                    characterRepository = characterRepo,
                    activityRepository = activityRepo,
                    trackingCoordinator = coordinator,
                    trackingServiceLauncher = noOpLauncher,
                    avatarRepository = avatarRepo,
                )
            }
        }

        composeRule.onNodeWithTag(HomeTestTags.CHARACTER_NAME).assertIsDisplayed()
        composeRule.onNodeWithTag(AvatarCardTestTags.BIKE_NAME).assertTextContains("Alvorada de Marfim")

        composeRule.onNodeWithTag(HomeTestTags.OPEN_AVATAR_BUTTON).performScrollTo().performClick()

        composeRule.onNodeWithTag(AvatarCustomizationTestTags.FREE_TEST_BANNER).assertIsDisplayed()
        composeRule.onNodeWithTag(AvatarCustomizationTestTags.itemCard("bike_obsidiana_forja"))
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithTag(AvatarCardTestTags.BIKE_NAME)
            .assertTextContains("Forja de Obsidiana")

        composeRule.onNodeWithTag(AvatarCustomizationTestTags.slotTab(CosmeticSlot.TITLE))
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag(AvatarCustomizationTestTags.itemCard("title_mestre_reinos"))
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithTag(AvatarCardTestTags.TITLE_TEXT)
            .assertTextContains("Mestre dos Reinos", substring = true)
    }
}
