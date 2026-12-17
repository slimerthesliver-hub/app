package com.one.app.data.repository

import com.one.app.data.local.ActivityDao
import com.one.app.data.local.ActivitySessionEntity
import com.one.app.data.local.TrackPointEntity
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.TrackPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Implementação de [ActivityRepository] apoiada no Room.
 */
class RoomActivityRepository(
    private val activityDao: ActivityDao,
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

    override suspend fun createSession(session: ActivitySession): Long =
        activityDao.insertSession(session.toEntity())

    override suspend fun updateSession(session: ActivitySession) {
        activityDao.updateSession(session.toEntity())
    }

    override suspend fun addTrackPoint(point: TrackPoint) {
        activityDao.insertTrackPoint(point.toEntity())
    }

    override suspend fun getTrackPoints(sessionId: Long): List<TrackPoint> =
        activityDao.getTrackPoints(sessionId).map { it.toDomain() }

    override suspend fun getLastTrackPoint(sessionId: Long): TrackPoint? =
        activityDao.getLastTrackPoint(sessionId)?.toDomain()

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
