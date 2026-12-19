package com.one.app.testutil

import com.one.app.domain.Character
import com.one.app.domain.CharacterRepository
import com.one.app.domain.LocalCharacterRecord
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.TrackPoint
import com.one.app.domain.auth.AuthRepository
import com.one.app.domain.auth.AuthResult
import com.one.app.domain.auth.AuthSession
import com.one.app.domain.auth.DeleteAccountResult
import com.one.app.domain.progression.AchievementProgress
import com.one.app.domain.progression.ActivityProgressionOutcome
import com.one.app.domain.progression.CharacterProgression
import com.one.app.domain.progression.ProgressionRepository
import com.one.app.domain.progression.QuestProgress
import com.one.app.domain.progression.RemoteProgressionSnapshot
import com.one.app.domain.sync.RemoteActivityBundle
import com.one.app.domain.sync.RemoteCharacterDto
import com.one.app.domain.sync.RemoteSyncDataSource
import com.one.app.domain.sync.SyncStatus
import com.one.app.tracking.ActivityWorkScheduler
import com.one.app.tracking.TrackingServiceLauncher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.util.UUID

class FakeCharacterRepository(
    initialCharacter: Character? = null,
    initialSyncStatus: SyncStatus = SyncStatus.PENDING,
) : CharacterRepository {
    private val recordFlow = MutableStateFlow(
        initialCharacter?.let {
            LocalCharacterRecord(
                character = it,
                clientId = "char-client-1",
                syncStatus = initialSyncStatus,
            )
        },
    )
    var shouldFailOnSave: Boolean = false
    val savedCharacters = mutableListOf<Character>()

    override fun observeCharacter(): Flow<Character?> = recordFlow.map { it?.character }

    override suspend fun getCharacter(): Character? = recordFlow.value?.character

    override suspend fun saveCharacter(character: Character) {
        if (shouldFailOnSave) {
            error("Simulated persistence failure")
        }
        savedCharacters.add(character)
        val existing = recordFlow.value
        recordFlow.value = LocalCharacterRecord(
            character = character,
            clientId = existing?.clientId ?: UUID.randomUUID().toString(),
            userId = existing?.userId,
            syncStatus = SyncStatus.PENDING,
        )
    }

    override fun observeCharacterRecord(): Flow<LocalCharacterRecord?> = recordFlow.asStateFlow()

    override suspend fun getCharacterRecord(): LocalCharacterRecord? = recordFlow.value

    override suspend fun upsertCharacterRecord(record: LocalCharacterRecord) {
        recordFlow.value = record
    }

    override suspend fun bindCharacterToUser(userId: String, nowMillis: Long) {
        recordFlow.value = recordFlow.value?.let {
            if (it.userId.isNullOrBlank()) it.copy(userId = userId, updatedAtMillis = nowMillis) else it
        }
    }

    override suspend fun updateCharacterSyncStatus(status: SyncStatus, updatedAtMillis: Long) {
        recordFlow.value = recordFlow.value?.copy(syncStatus = status, updatedAtMillis = updatedAtMillis)
    }

    override suspend fun clearCharacter() {
        recordFlow.value = null
    }
}

class FakeActivityRepository(
    initialSessions: List<ActivitySession> = emptyList(),
    initialPoints: List<TrackPoint> = emptyList(),
) : ActivityRepository {
    private var nextSessionId = (initialSessions.maxOfOrNull { it.id } ?: 0L) + 1L
    private var nextPointId = (initialPoints.maxOfOrNull { it.id } ?: 0L) + 1L
    private val sessionsFlow = MutableStateFlow(
        initialSessions.mapIndexed { idx, s ->
            if (s.clientId.isBlank()) s.copy(clientId = "session-client-${s.id.takeIf { it > 0 } ?: (idx + 1)}") else s
        },
    )
    private val pointsFlow = MutableStateFlow(initialPoints)

    override fun observeActiveSession(): Flow<ActivitySession?> =
        sessionsFlow.map { list ->
            list.filter { it.status.isOpen }.maxByOrNull { it.startedAtMillis }
        }

    override suspend fun getActiveSession(): ActivitySession? =
        sessionsFlow.value.filter { it.status.isOpen }.maxByOrNull { it.startedAtMillis }

    override fun observeSession(sessionId: Long): Flow<ActivitySession?> =
        sessionsFlow.map { list -> list.firstOrNull { it.id == sessionId } }

    override suspend fun getSession(sessionId: Long): ActivitySession? =
        sessionsFlow.value.firstOrNull { it.id == sessionId }

    override fun observeCompletedSessions(): Flow<List<ActivitySession>> =
        sessionsFlow.map { list ->
            list.filter { it.status == ActivityStatus.COMPLETED }
                .sortedByDescending { it.startedAtMillis }
        }

    override fun observeTrackPoints(sessionId: Long): Flow<List<TrackPoint>> =
        pointsFlow.map { list ->
            list.filter { it.sessionId == sessionId }.sortedBy { it.timestampMillis }
        }

    override suspend fun createSession(session: ActivitySession): Long {
        val assignedId = if (session.id > 0L) session.id else nextSessionId++
        val assignedClientId = session.clientId.ifBlank { UUID.randomUUID().toString() }
        val created = session.copy(id = assignedId, clientId = assignedClientId)
        sessionsFlow.value = sessionsFlow.value + created
        return assignedId
    }

    override suspend fun updateSession(session: ActivitySession) {
        sessionsFlow.value = sessionsFlow.value.map { existing ->
            if (existing.id == session.id) session else existing
        }
    }

    override suspend fun addTrackPoint(point: TrackPoint) {
        val assignedId = if (point.id > 0L) point.id else nextPointId++
        pointsFlow.value = pointsFlow.value + point.copy(id = assignedId)
    }

    override suspend fun getTrackPoints(sessionId: Long): List<TrackPoint> =
        pointsFlow.value.filter { it.sessionId == sessionId }.sortedBy { it.timestampMillis }

    override suspend fun getLastTrackPoint(sessionId: Long): TrackPoint? =
        pointsFlow.value.filter { it.sessionId == sessionId }.maxByOrNull { it.timestampMillis }

    override suspend fun getSessionByClientId(clientId: String): ActivitySession? =
        sessionsFlow.value.firstOrNull { it.clientId == clientId }

    override suspend fun getPendingCompletedSessions(): List<ActivitySession> =
        sessionsFlow.value
            .filter {
                it.status == ActivityStatus.COMPLETED &&
                    (it.syncStatus == SyncStatus.PENDING || it.syncStatus == SyncStatus.FAILED || it.syncStatus == SyncStatus.SYNCING)
            }
            .sortedBy { it.startedAtMillis }

    override suspend fun bindUnassignedSessionsToUser(userId: String, nowMillis: Long) {
        sessionsFlow.value = sessionsFlow.value.map { s ->
            if (s.userId.isNullOrBlank()) s.copy(userId = userId, updatedAtMillis = nowMillis) else s
        }
    }

    override suspend fun upsertSyncedSessionWithPoints(session: ActivitySession, points: List<TrackPoint>) {
        val existing = getSessionByClientId(session.clientId)
        if (existing != null && existing.status.isOpen) return
        val sessionId = if (existing == null) {
            createSession(session.copy(id = 0L, syncStatus = SyncStatus.SYNCED))
        } else {
            updateSession(session.copy(id = existing.id, syncStatus = SyncStatus.SYNCED))
            existing.id
        }
        if (points.isNotEmpty()) {
            pointsFlow.value = pointsFlow.value.filterNot { it.sessionId == sessionId } +
                points.map { it.copy(id = nextPointId++, sessionId = sessionId) }
        }
    }

    override suspend fun clearAllSessions() {
        sessionsFlow.value = emptyList()
        pointsFlow.value = emptyList()
    }
}

class FakeAuthRepository(
    initialSession: AuthSession? = null,
    override val isConfigured: Boolean = true,
) : AuthRepository {
    private val _currentSession = MutableStateFlow(initialSession)
    override val currentSession: StateFlow<AuthSession?> = _currentSession.asStateFlow()

    var signInResult: AuthResult = AuthResult.InvalidCredentials
    var signUpResult: AuthResult = AuthResult.InvalidCredentials
    var refreshedAccessToken: String? = "refreshed-token"
    var refreshCallCount = 0
    var signOutCount = 0
    var deleteAccountCount = 0
    var deleteAccountResult: DeleteAccountResult = DeleteAccountResult.Deleted

    override suspend fun signIn(email: String, password: String): AuthResult {
        if (signInResult is AuthResult.Authenticated) {
            _currentSession.value = (signInResult as AuthResult.Authenticated).session
        }
        return signInResult
    }

    override suspend fun signUp(email: String, password: String): AuthResult {
        if (signUpResult is AuthResult.Authenticated) {
            _currentSession.value = (signUpResult as AuthResult.Authenticated).session
        }
        return signUpResult
    }

    override suspend fun getValidAccessToken(forceRefresh: Boolean): String? {
        if (forceRefresh) {
            refreshCallCount++
            val token = refreshedAccessToken ?: return null
            _currentSession.value = _currentSession.value?.copy(accessToken = token)
            return token
        }
        return _currentSession.value?.accessToken
    }

    override suspend fun signOut() {
        signOutCount++
        _currentSession.value = null
    }

    override suspend fun deleteAccount(): DeleteAccountResult {
        deleteAccountCount++
        if (deleteAccountResult == DeleteAccountResult.Deleted) {
            _currentSession.value = null
        }
        return deleteAccountResult
    }
}

class FakeRemoteSyncDataSource : RemoteSyncDataSource {
    var remoteCharacter: RemoteCharacterDto? = null
    val remoteActivitiesByClientId = linkedMapOf<String, RemoteActivityBundle>()
    var pushHandler: (suspend (String, ActivitySession, List<TrackPoint>) -> String)? = null
    var fetchActivitiesHandler: (suspend (String) -> List<RemoteActivityBundle>)? = null
    var progressionOutcomeHandler: (suspend (String, String, Int) -> ActivityProgressionOutcome?)? = null
    var remoteProgressionSnapshot: RemoteProgressionSnapshot? = null
    var upsertCharacterCount = 0
    val pushedClientIds = mutableListOf<String>()
    val processedProgressionClientIds = mutableListOf<Pair<String, Int>>()

    override suspend fun upsertCharacter(accessToken: String, record: LocalCharacterRecord): RemoteCharacterDto {
        upsertCharacterCount++
        val dto = RemoteCharacterDto(
            clientId = record.clientId,
            userId = record.userId.orEmpty(),
            name = record.character.name,
            raceKey = record.character.race.storageKey,
            updatedAtMillis = record.updatedAtMillis,
        )
        remoteCharacter = dto
        return dto
    }

    override suspend fun fetchCharacter(accessToken: String): RemoteCharacterDto? = remoteCharacter

    override suspend fun pushActivityWithPoints(
        accessToken: String,
        session: ActivitySession,
        points: List<TrackPoint>,
    ): String {
        pushedClientIds.add(session.clientId)
        pushHandler?.let { return it(accessToken, session, points) }
        remoteActivitiesByClientId[session.clientId] = RemoteActivityBundle(
            session = session.copy(syncStatus = SyncStatus.SYNCED),
            points = points,
        )
        return "remote-${session.clientId}"
    }

    override suspend fun fetchActivitiesWithPoints(accessToken: String): List<RemoteActivityBundle> {
        fetchActivitiesHandler?.let { return it(accessToken) }
        return remoteActivitiesByClientId.values.toList()
    }

    override suspend fun processActivityProgression(
        accessToken: String,
        clientId: String,
        timezoneOffsetMinutes: Int,
    ): ActivityProgressionOutcome? {
        processedProgressionClientIds.add(clientId to timezoneOffsetMinutes)
        return progressionOutcomeHandler?.invoke(accessToken, clientId, timezoneOffsetMinutes)
    }

    override suspend fun fetchProgressionSnapshot(accessToken: String): RemoteProgressionSnapshot? =
        remoteProgressionSnapshot
}

class FakeProgressionRepository(
    initialProgression: CharacterProgression = CharacterProgression(),
    initialQuests: List<QuestProgress> = emptyList(),
    initialAchievements: List<AchievementProgress> = emptyList(),
) : ProgressionRepository {
    private val progressionFlow = MutableStateFlow(initialProgression)
    private val questsFlow = MutableStateFlow(initialQuests)
    private val achievementsFlow = MutableStateFlow(initialAchievements)

    override fun observeProgression(): Flow<CharacterProgression> = progressionFlow.asStateFlow()

    override suspend fun getProgression(): CharacterProgression = progressionFlow.value

    override fun observeQuests(): Flow<List<QuestProgress>> = questsFlow.asStateFlow()

    override fun observeAchievements(): Flow<List<AchievementProgress>> = achievementsFlow.asStateFlow()

    override suspend fun saveProgressionSnapshot(snapshot: RemoteProgressionSnapshot) {
        progressionFlow.value = snapshot.progression
        questsFlow.value = snapshot.quests
        achievementsFlow.value = snapshot.achievements
    }

    override suspend fun saveProgression(progression: CharacterProgression) {
        progressionFlow.value = progression
    }

    override suspend fun clearProgression() {
        progressionFlow.value = CharacterProgression()
        questsFlow.value = emptyList()
        achievementsFlow.value = emptyList()
    }
}

class FakeActivityWorkScheduler : ActivityWorkScheduler {
    val consolidatedSessionIds = mutableListOf<Long>()
    var interruptedRecoveryScheduledCount = 0
    val syncForceFlags = mutableListOf<Boolean>()

    override fun scheduleSessionConsolidation(sessionId: Long) {
        consolidatedSessionIds.add(sessionId)
    }

    override fun scheduleInterruptedRecovery() {
        interruptedRecoveryScheduledCount++
    }

    override fun scheduleSync(forceRetryFailed: Boolean) {
        syncForceFlags.add(forceRetryFailed)
    }
}

class FakeTrackingServiceLauncher : TrackingServiceLauncher {
    val startedTypes = mutableListOf<ActivityType>()
    var pauseCount = 0
    var resumeCount = 0
    var stopCount = 0

    override fun startTracking(type: ActivityType) {
        startedTypes.add(type)
    }

    override fun pauseTracking() {
        pauseCount++
    }

    override fun resumeTracking() {
        resumeCount++
    }

    override fun stopTracking() {
        stopCount++
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
