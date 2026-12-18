package com.one.app.sync

import com.one.app.domain.Character
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.TrackPoint
import com.one.app.domain.auth.AuthSession
import com.one.app.domain.sync.RemoteActivityBundle
import com.one.app.domain.sync.RemoteCharacterDto
import com.one.app.domain.sync.RemoteSyncException
import com.one.app.domain.sync.SyncErrorKind
import com.one.app.domain.sync.SyncStatus
import com.one.app.testutil.FakeActivityRepository
import com.one.app.testutil.FakeAuthRepository
import com.one.app.testutil.FakeCharacterRepository
import com.one.app.testutil.FakeRemoteSyncDataSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncOrchestratorTest {

    private val sampleAuthSession = AuthSession(
        userId = "user-1",
        email = "hero@example.com",
        accessToken = "token-1",
        refreshToken = "refresh-1",
        expiresAtEpochSeconds = 9_999_999_999L,
    )

    @Test
    fun `returns NotAuthenticated when no user is signed in`() = runTest {
        val orchestrator = SyncOrchestrator(
            authRepository = FakeAuthRepository(initialSession = null),
            characterRepository = FakeCharacterRepository(Character("Thorin", Race.ANAO)),
            activityRepository = FakeActivityRepository(),
            remoteSyncDataSource = FakeRemoteSyncDataSource(),
        )

        assertEquals(SyncOutcome.NotAuthenticated, orchestrator.syncAll())
    }

    @Test
    fun `pushes local character and completed activities while skipping open sessions`() = runTest {
        val completed = ActivitySession(
            id = 1L,
            clientId = "act-completed-1",
            type = ActivityType.RUNNING,
            status = ActivityStatus.COMPLETED,
            startedAtMillis = 1_000L,
            endedAtMillis = 61_000L,
            activeDurationMillis = 60_000L,
            totalDistanceMeters = 200.0,
            syncStatus = SyncStatus.PENDING,
        )
        val openRecording = ActivitySession(
            id = 2L,
            clientId = "act-recording-2",
            type = ActivityType.CYCLING,
            status = ActivityStatus.RECORDING,
            startedAtMillis = 70_000L,
            syncStatus = SyncStatus.PENDING,
        )
        val charRepo = FakeCharacterRepository(Character("Thorin", Race.ANAO))
        val actRepo = FakeActivityRepository(initialSessions = listOf(completed, openRecording))
        val remote = FakeRemoteSyncDataSource()

        val orchestrator = SyncOrchestrator(
            authRepository = FakeAuthRepository(initialSession = sampleAuthSession),
            characterRepository = charRepo,
            activityRepository = actRepo,
            remoteSyncDataSource = remote,
        )

        val outcome = orchestrator.syncAll()

        assertTrue(outcome is SyncOutcome.Success)
        assertEquals(1, remote.upsertCharacterCount)
        assertEquals(listOf("act-completed-1"), remote.pushedClientIds)
        assertEquals(SyncStatus.SYNCED, charRepo.getCharacterRecord()?.syncStatus)
        assertEquals(SyncStatus.SYNCED, actRepo.getSession(1L)?.syncStatus)
        assertEquals(ActivityStatus.RECORDING, actRepo.getSession(2L)?.status)
    }

    @Test
    fun `remote character prevails on conflict and pull does not duplicate or overwrite open session`() = runTest {
        val charRepo = FakeCharacterRepository(Character("LocalHero", Race.HUMANO))
        val openLocal = ActivitySession(
            id = 1L,
            clientId = "act-open",
            type = ActivityType.RUNNING,
            status = ActivityStatus.PAUSED,
            startedAtMillis = 5_000L,
        )
        val actRepo = FakeActivityRepository(initialSessions = listOf(openLocal))
        val remote = FakeRemoteSyncDataSource().apply {
            remoteCharacter = RemoteCharacterDto(
                clientId = "remote-char-id",
                userId = "user-1",
                name = "Lira",
                raceKey = "elfo",
                updatedAtMillis = 2_000L,
            )
            remoteActivitiesByClientId["act-remote-1"] = RemoteActivityBundle(
                session = ActivitySession(
                    clientId = "act-remote-1",
                    userId = "user-1",
                    type = ActivityType.CYCLING,
                    status = ActivityStatus.COMPLETED,
                    startedAtMillis = 1_000L,
                    endedAtMillis = 11_000L,
                    activeDurationMillis = 10_000L,
                    totalDistanceMeters = 100.0,
                    syncStatus = SyncStatus.SYNCED,
                ),
                points = listOf(
                    TrackPoint(sessionId = 0L, segmentIndex = 0, latitude = 0.0, longitude = 0.0, timestampMillis = 1_000L, accuracyMeters = 5f),
                ),
            )
            // Mesmo clientId de uma sessão local ainda PAUSED não pode sobrescrever
            remoteActivitiesByClientId["act-open"] = RemoteActivityBundle(
                session = ActivitySession(
                    clientId = "act-open",
                    userId = "user-1",
                    type = ActivityType.RUNNING,
                    status = ActivityStatus.COMPLETED,
                    startedAtMillis = 5_000L,
                    endedAtMillis = 9_000L,
                    activeDurationMillis = 4_000L,
                    syncStatus = SyncStatus.SYNCED,
                ),
                points = emptyList(),
            )
        }

        val orchestrator = SyncOrchestrator(
            authRepository = FakeAuthRepository(initialSession = sampleAuthSession),
            characterRepository = charRepo,
            activityRepository = actRepo,
            remoteSyncDataSource = remote,
        )

        orchestrator.syncAll()
        // Segunda execução testa idempotência do pull (sem duplicar)
        orchestrator.syncAll()

        assertEquals(Character("Lira", Race.ELFO), charRepo.getCharacter())
        assertEquals(ActivityStatus.PAUSED, actRepo.getSessionByClientId("act-open")?.status)
        assertEquals(1, actRepo.getTrackPoints(actRepo.getSessionByClientId("act-remote-1")!!.id).size)
    }

    @Test
    fun `transient failure schedules retry and subsequent idempotent retry succeeds without duplicate`() = runTest {
        val pending = ActivitySession(
            id = 1L,
            clientId = "act-retry-1",
            type = ActivityType.RUNNING,
            status = ActivityStatus.COMPLETED,
            startedAtMillis = 1_000L,
            endedAtMillis = 11_000L,
            activeDurationMillis = 10_000L,
            totalDistanceMeters = 50.0,
            syncStatus = SyncStatus.PENDING,
        )
        val actRepo = FakeActivityRepository(initialSessions = listOf(pending))
        val remote = FakeRemoteSyncDataSource()
        var failNext = true
        remote.pushHandler = { _, session, points ->
            // Simula servidor gravando, mas conexão caindo antes de responder na 1ª tentativa
            remote.remoteActivitiesByClientId[session.clientId] = RemoteActivityBundle(session, points)
            if (failNext) {
                failNext = false
                throw RemoteSyncException(SyncErrorKind.TRANSIENT, "Simulated timeout after server write")
            }
            "remote-${session.clientId}"
        }

        val orchestrator = SyncOrchestrator(
            authRepository = FakeAuthRepository(initialSession = sampleAuthSession),
            characterRepository = FakeCharacterRepository(Character("Thorin", Race.ANAO)),
            activityRepository = actRepo,
            remoteSyncDataSource = remote,
        )

        val firstOutcome = orchestrator.syncAll()
        assertTrue(firstOutcome is SyncOutcome.RetryNeeded)
        assertEquals(1, actRepo.getSession(1L)?.retryCount)
        assertEquals(SyncStatus.PENDING, actRepo.getSession(1L)?.syncStatus)

        val secondOutcome = orchestrator.syncAll()
        assertTrue(secondOutcome is SyncOutcome.Success)
        assertEquals(SyncStatus.SYNCED, actRepo.getSession(1L)?.syncStatus)
        assertEquals(1, remote.remoteActivitiesByClientId.size)
    }

    @Test
    fun `permanent failure isolates bad record without blocking other queued activities`() = runTest {
        val badSession = ActivitySession(
            id = 1L,
            clientId = "act-bad",
            type = ActivityType.RUNNING,
            status = ActivityStatus.COMPLETED,
            startedAtMillis = 1_000L,
            endedAtMillis = 2_000L,
        )
        val goodSession = ActivitySession(
            id = 2L,
            clientId = "act-good",
            type = ActivityType.CYCLING,
            status = ActivityStatus.COMPLETED,
            startedAtMillis = 3_000L,
            endedAtMillis = 4_000L,
        )
        val actRepo = FakeActivityRepository(initialSessions = listOf(badSession, goodSession))
        val remote = FakeRemoteSyncDataSource().apply {
            pushHandler = { _, session, points ->
                if (session.clientId == "act-bad") {
                    throw RemoteSyncException(SyncErrorKind.PERMANENT, "HTTP 400 validation error")
                }
                remoteActivitiesByClientId[session.clientId] = RemoteActivityBundle(session, points)
                "ok"
            }
        }

        val orchestrator = SyncOrchestrator(
            authRepository = FakeAuthRepository(initialSession = sampleAuthSession),
            characterRepository = FakeCharacterRepository(Character("Thorin", Race.ANAO)),
            activityRepository = actRepo,
            remoteSyncDataSource = remote,
        )

        val outcome = orchestrator.syncAll()

        assertTrue(outcome is SyncOutcome.PartialPermanentFailure)
        assertEquals(SyncStatus.FAILED, actRepo.getSession(1L)?.syncStatus)
        assertEquals(SyncStatus.SYNCED, actRepo.getSession(2L)?.syncStatus)
    }

    @Test
    fun `unauthorized error refreshes token once and returns AuthExpired if refresh fails`() = runTest {
        val authRepo = FakeAuthRepository(initialSession = sampleAuthSession).apply {
            refreshedAccessToken = null
        }
        val actRepo = FakeActivityRepository(
            initialSessions = listOf(
                ActivitySession(
                    id = 1L,
                    clientId = "act-1",
                    type = ActivityType.RUNNING,
                    status = ActivityStatus.COMPLETED,
                    startedAtMillis = 1_000L,
                    endedAtMillis = 5_000L,
                ),
            ),
        )
        val remote = FakeRemoteSyncDataSource().apply {
            pushHandler = { _, _, _ ->
                throw RemoteSyncException(SyncErrorKind.UNAUTHORIZED, "HTTP 401")
            }
        }

        val orchestrator = SyncOrchestrator(
            authRepository = authRepo,
            characterRepository = FakeCharacterRepository(Character("Thorin", Race.ANAO)),
            activityRepository = actRepo,
            remoteSyncDataSource = remote,
        )

        val outcome = orchestrator.syncAll()

        assertEquals(SyncOutcome.AuthExpired, outcome)
        assertEquals(1, authRepo.refreshCallCount)
        assertEquals(SyncStatus.PENDING, actRepo.getSession(1L)?.syncStatus)
        assertTrue(orchestrator.syncState.value.authExpired)
    }

    @Test
    fun `processes server-validated progression and caches snapshot after pushing activity`() = runTest {
        val pending = ActivitySession(
            id = 1L,
            clientId = "act-prog-1",
            type = ActivityType.RUNNING,
            status = ActivityStatus.COMPLETED,
            startedAtMillis = 1_000L,
            endedAtMillis = 1_201_000L,
            activeDurationMillis = 1_200_000L,
            totalDistanceMeters = 3_000.0,
            syncStatus = SyncStatus.PENDING,
        )
        val actRepo = FakeActivityRepository(initialSessions = listOf(pending))
        val progRepo = com.one.app.testutil.FakeProgressionRepository()
        val remote = FakeRemoteSyncDataSource().apply {
            progressionOutcomeHandler = { _, _, _ ->
                com.one.app.domain.progression.ActivityProgressionOutcome(
                    activityXp = 125,
                    bonusXp = 30,
                    reasonCode = "AWARDED",
                    previousLevel = 1,
                    newLevel = 2,
                    totalXp = 155,
                    leveledUp = true,
                    unlockedAchievementCodes = listOf("first_run"),
                )
            }
            remoteProgressionSnapshot = com.one.app.domain.progression.RemoteProgressionSnapshot(
                progression = com.one.app.domain.progression.CharacterProgression(totalXp = 155, level = 2, updatedAtMillis = 5_000L),
                quests = listOf(
                    com.one.app.domain.progression.QuestProgress("weekly_3_days", "Passos Constantes", "Desc", "2026-12-14", 1, 3, 60, "dias", false, 1),
                ),
                achievements = listOf(
                    com.one.app.domain.progression.AchievementProgress("first_run", "Primeira Corrida", "Desc", 30, true, 5_000L, 1),
                ),
            )
        }

        val orchestrator = SyncOrchestrator(
            authRepository = FakeAuthRepository(initialSession = sampleAuthSession),
            characterRepository = FakeCharacterRepository(Character("Thorin", Race.ANAO)),
            activityRepository = actRepo,
            remoteSyncDataSource = remote,
            progressionRepository = progRepo,
            timezoneOffsetMinutesProvider = { -180 },
        )

        val outcome = orchestrator.syncAll()

        assertTrue(outcome is SyncOutcome.Success)
        assertEquals(listOf("act-prog-1" to -180), remote.processedProgressionClientIds)
        val syncedSession = actRepo.getSession(1L)!!
        assertEquals(125, syncedSession.xpAwarded)
        assertEquals(30, syncedSession.bonusXpAwarded)
        assertEquals(com.one.app.domain.progression.ActivityXpStatus.AWARDED, syncedSession.xpStatus)
        assertTrue(syncedSession.leveledUp)
        assertEquals(2, progRepo.getProgression().level)
        assertEquals(155, progRepo.getProgression().totalXp)
    }
}
