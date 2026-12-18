package com.one.app.data.repository

import com.one.app.data.local.ActivityDao
import com.one.app.data.local.ActivitySessionEntity
import com.one.app.data.local.TrackPointEntity
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.TrackPoint
import com.one.app.domain.progression.ActivityXpStatus
import com.one.app.domain.sync.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Implementação de [ActivityRepository] apoiada no Room com suporte a fila offline-first.
 */
class RoomActivityRepository(
    private val activityDao: ActivityDao,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val uuidGenerator: () -> String = { UUID.randomUUID().toString() },
) : ActivityRepository {

    override fun observeActiveSession(): Flow<ActivitySession?> =
        activityDao.observeActiveSession().map { entity -> entity?.toDomain() }

    override suspend fun getActiveSession(): ActivitySession? =
        activityDao.getActiveSession()?.toDomain()

    override fun observeSession(sessionId: Long): Flow<ActivitySession?> =
        activityDao.observeSession(sessionId).map { entity -> entity?.toDomain() }

    override suspend fun getSession(sessionId: Long): ActivitySession? =
        activityDao.getSession(sessionId)?.toDomain()

    override fun observeCompletedSessions(): Flow<List<ActivitySession>> =
        activityDao.observeCompletedSessions().map { entities -> entities.map { it.toDomain() } }

    override fun observeTrackPoints(sessionId: Long): Flow<List<TrackPoint>> =
        activityDao.observeTrackPoints(sessionId).map { entities -> entities.map { it.toDomain() } }

    override suspend fun createSession(session: ActivitySession): Long {
        val assignedClientId = session.clientId.ifBlank { uuidGenerator() }
        val updatedAt = if (session.updatedAtMillis > 0L) session.updatedAtMillis else clockMillis()
        return activityDao.insertSession(
            session.copy(
                clientId = assignedClientId,
                updatedAtMillis = updatedAt,
            ).toEntity(),
        )
    }

    override suspend fun updateSession(session: ActivitySession) {
        val assignedClientId = session.clientId.ifBlank { uuidGenerator() }
        val updatedAt = if (session.updatedAtMillis > 0L) session.updatedAtMillis else clockMillis()
        activityDao.updateSession(
            session.copy(
                clientId = assignedClientId,
                updatedAtMillis = updatedAt,
            ).toEntity(),
        )
    }

    override suspend fun addTrackPoint(point: TrackPoint) {
        activityDao.insertTrackPoint(point.toEntity())
    }

    override suspend fun getTrackPoints(sessionId: Long): List<TrackPoint> =
        activityDao.getTrackPoints(sessionId).map { it.toDomain() }

    override suspend fun getLastTrackPoint(sessionId: Long): TrackPoint? =
        activityDao.getLastTrackPoint(sessionId)?.toDomain()

    override suspend fun getSessionByClientId(clientId: String): ActivitySession? =
        activityDao.getSessionByClientId(clientId)?.toDomain()

    override suspend fun getPendingCompletedSessions(): List<ActivitySession> =
        activityDao.getPendingCompletedSessions().map { it.toDomain() }

    override suspend fun bindUnassignedSessionsToUser(userId: String, nowMillis: Long) {
        activityDao.bindUnassignedSessionsToUser(userId = userId, updatedAtMillis = nowMillis)
    }

    override suspend fun upsertSyncedSessionWithPoints(
        session: ActivitySession,
        points: List<TrackPoint>,
    ) {
        val entity = session.copy(
            clientId = session.clientId.ifBlank { uuidGenerator() },
            syncStatus = SyncStatus.SYNCED,
        ).toEntity()
        activityDao.upsertSyncedSessionWithPoints(
            session = entity,
            points = points.map { it.toEntity() },
        )
    }

    override suspend fun clearAllSessions() {
        activityDao.deleteAllSessions()
    }

    private fun ActivitySessionEntity.toDomain(): ActivitySession =
        ActivitySession(
            id = id,
            type = ActivityType.fromStorageKey(typeKey),
            status = ActivityStatus.fromStorageKey(statusKey),
            startedAtMillis = startedAtMillis,
            endedAtMillis = endedAtMillis,
            activeDurationMillis = activeDurationMillis,
            lastResumedAtMillis = lastResumedAtMillis,
            totalDistanceMeters = totalDistanceMeters,
            currentSegmentIndex = currentSegmentIndex,
            averageSpeedMps = averageSpeedMps,
            maxSpeedMps = maxSpeedMps,
            averagePaceSecondsPerKm = averagePaceSecondsPerKm,
            validPointCount = validPointCount,
            clientId = clientId,
            userId = userId,
            syncStatus = SyncStatus.fromStorageKey(syncStatusKey),
            retryCount = retryCount,
            lastSyncAttemptMillis = lastSyncAttemptMillis,
            lastSyncError = lastSyncError,
            updatedAtMillis = updatedAtMillis,
            xpAwarded = xpAwarded,
            bonusXpAwarded = bonusXpAwarded,
            xpStatus = ActivityXpStatus.fromStorageKey(xpStatusKey),
            leveledUp = leveledUp,
        )

    private fun ActivitySession.toEntity(): ActivitySessionEntity =
        ActivitySessionEntity(
            id = id,
            typeKey = type.storageKey,
            statusKey = status.storageKey,
            startedAtMillis = startedAtMillis,
            endedAtMillis = endedAtMillis,
            activeDurationMillis = activeDurationMillis,
            lastResumedAtMillis = lastResumedAtMillis,
            totalDistanceMeters = totalDistanceMeters,
            currentSegmentIndex = currentSegmentIndex,
            averageSpeedMps = averageSpeedMps,
            maxSpeedMps = maxSpeedMps,
            averagePaceSecondsPerKm = averagePaceSecondsPerKm,
            validPointCount = validPointCount,
            clientId = clientId,
            userId = userId,
            syncStatusKey = syncStatus.storageKey,
            retryCount = retryCount,
            lastSyncAttemptMillis = lastSyncAttemptMillis,
            lastSyncError = lastSyncError,
            updatedAtMillis = updatedAtMillis,
            xpAwarded = xpAwarded,
            bonusXpAwarded = bonusXpAwarded,
            xpStatusKey = xpStatus.storageKey,
            leveledUp = leveledUp,
        )

    private fun TrackPointEntity.toDomain(): TrackPoint =
        TrackPoint(
            id = id,
            sessionId = sessionId,
            segmentIndex = segmentIndex,
            latitude = latitude,
            longitude = longitude,
            timestampMillis = timestampMillis,
            accuracyMeters = accuracyMeters,
            speedMetersPerSecond = speedMetersPerSecond,
        )

    private fun TrackPoint.toEntity(): TrackPointEntity =
        TrackPointEntity(
            id = id,
            sessionId = sessionId,
            segmentIndex = segmentIndex,
            latitude = latitude,
            longitude = longitude,
            timestampMillis = timestampMillis,
            accuracyMeters = accuracyMeters,
            speedMetersPerSecond = speedMetersPerSecond,
        )
}
