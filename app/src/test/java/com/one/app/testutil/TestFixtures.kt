package com.one.app.testutil

import com.one.app.domain.Character
import com.one.app.domain.CharacterRepository
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.TrackPoint
import com.one.app.tracking.ActivityWorkScheduler
import com.one.app.tracking.TrackingServiceLauncher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

class FakeCharacterRepository(
    initialCharacter: Character? = null,
) : CharacterRepository {
    private val characterFlow = MutableStateFlow(initialCharacter)
    var shouldFailOnSave: Boolean = false
    val savedCharacters = mutableListOf<Character>()

    override fun observeCharacter(): Flow<Character?> = characterFlow.asStateFlow()

    override suspend fun getCharacter(): Character? = characterFlow.value

    override suspend fun saveCharacter(character: Character) {
        if (shouldFailOnSave) {
            error("Simulated persistence failure")
        }
        savedCharacters.add(character)
        characterFlow.value = character
    }
}

class FakeActivityRepository(
    initialSessions: List<ActivitySession> = emptyList(),
    initialPoints: List<TrackPoint> = emptyList(),
) : ActivityRepository {
    private var nextSessionId = (initialSessions.maxOfOrNull { it.id } ?: 0L) + 1L
    private var nextPointId = (initialPoints.maxOfOrNull { it.id } ?: 0L) + 1L
    private val sessionsFlow = MutableStateFlow(initialSessions)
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
        val created = session.copy(id = assignedId)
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
}

class FakeActivityWorkScheduler : ActivityWorkScheduler {
    val consolidatedSessionIds = mutableListOf<Long>()
    var interruptedRecoveryScheduledCount = 0

    override fun scheduleSessionConsolidation(sessionId: Long) {
        consolidatedSessionIds.add(sessionId)
    }

    override fun scheduleInterruptedRecovery() {
        interruptedRecoveryScheduledCount++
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
