package com.one.app.ui.kingdom

import com.one.app.domain.CharacterGender
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.kingdom.KingdomDetail
import com.one.app.domain.kingdom.KingdomOverview
import com.one.app.domain.kingdom.KingdomRepository
import com.one.app.domain.kingdom.KingdomResult
import com.one.app.domain.kingdom.KingdomSummary
import com.one.app.domain.sync.SyncStatus
import com.one.app.testutil.FakeActivityRepository
import com.one.app.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KingdomsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `filters eligible synced activities and loads kingdom overview`() = runTest {
        val actRepo = FakeActivityRepository()
        actRepo.createSession(
            ActivitySession(
                type = ActivityType.RUNNING,
                status = ActivityStatus.COMPLETED,
                startedAtMillis = 0L,
                endedAtMillis = 200_000L,
                activeDurationMillis = 200_000L,
                totalDistanceMeters = 800.0,
                validPointCount = 10,
                clientId = "eligible-1",
                syncStatus = SyncStatus.SYNCED,
            ),
        )
        actRepo.createSession(
            ActivitySession(
                type = ActivityType.RUNNING,
                status = ActivityStatus.COMPLETED,
                startedAtMillis = 0L,
                endedAtMillis = 30_000L,
                activeDurationMillis = 30_000L,
                totalDistanceMeters = 100.0,
                validPointCount = 2,
                clientId = "too-short",
                syncStatus = SyncStatus.SYNCED,
            ),
        )

        val fakeSummary = KingdomSummary(
            id = "k-1",
            name = "Reino da Colina",
            description = "",
            activityType = ActivityType.RUNNING,
            distanceMeters = 800.0,
            isCreator = true,
            masterCharacterName = "Leonardo",
            masterRace = Race.ELFO,
            masterGender = CharacterGender.MASCULINO,
            masterBestTimeMillis = 200_000L,
            isCurrentUserMaster = true,
            currentUserBestTimeMillis = 200_000L,
            currentUserRank = 1,
            participantCount = 1,
            createdAtMillis = 1_000L,
        )

        val kingdomRepo = object : KingdomRepository {
            override suspend fun fetchOverview(activityType: ActivityType?): KingdomResult<KingdomOverview> =
                KingdomResult.Success(
                    KingdomOverview(
                        kingdoms = listOf(fakeSummary),
                        dominatedKingdomCount = 1,
                        newlyAwardedTributeXp = 40,
                    ),
                )

            override suspend fun fetchDetail(kingdomId: String): KingdomResult<KingdomDetail> =
                KingdomResult.Success(KingdomDetail(fakeSummary, emptyList(), emptyList()))

            override suspend fun createKingdom(
                sourceActivityClientId: String,
                name: String,
                description: String,
            ): KingdomResult<KingdomDetail> =
                KingdomResult.Success(KingdomDetail(fakeSummary, emptyList(), emptyList()))

            override suspend fun deleteKingdom(kingdomId: String): KingdomResult<Unit> =
                KingdomResult.Success(Unit)
        }

        val vm = KingdomsViewModel(kingdomRepo, actRepo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(1, state.eligibleActivities.size)
        assertEquals("eligible-1", state.eligibleActivities.first().clientId)
        assertEquals(1, state.overview?.kingdoms?.size)
        assertEquals(40, state.overview?.newlyAwardedTributeXp)

        var createdId: String? = null
        vm.createKingdom("eligible-1", "Reino Novo", "Desc") { createdId = it }
        advanceUntilIdle()
        assertEquals("k-1", createdId)
    }

    @Test
    fun `sets notAuthenticated state when user is logged out`() = runTest {
        val actRepo = FakeActivityRepository()
        val kingdomRepo = object : KingdomRepository {
            override suspend fun fetchOverview(activityType: ActivityType?): KingdomResult<KingdomOverview> =
                KingdomResult.NotAuthenticated

            override suspend fun fetchDetail(kingdomId: String): KingdomResult<KingdomDetail> =
                KingdomResult.NotAuthenticated

            override suspend fun createKingdom(
                sourceActivityClientId: String,
                name: String,
                description: String,
            ): KingdomResult<KingdomDetail> = KingdomResult.NotAuthenticated

            override suspend fun deleteKingdom(kingdomId: String): KingdomResult<Unit> =
                KingdomResult.NotAuthenticated
        }

        val vm = KingdomsViewModel(kingdomRepo, actRepo)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isNotAuthenticated)
    }
}
