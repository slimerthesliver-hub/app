package com.one.app.domain.activity

import kotlinx.coroutines.flow.Flow

/**
 * Contrato de persistência local das sessões de atividade e seus pontos GPS.
 */
interface ActivityRepository {
    fun observeActiveSession(): Flow<ActivitySession?>
    suspend fun getActiveSession(): ActivitySession?
    fun observeSession(sessionId: Long): Flow<ActivitySession?>
    suspend fun getSession(sessionId: Long): ActivitySession?
    fun observeCompletedSessions(): Flow<List<ActivitySession>>
    fun observeTrackPoints(sessionId: Long): Flow<List<TrackPoint>>
    suspend fun createSession(session: ActivitySession): Long
    suspend fun updateSession(session: ActivitySession)
    suspend fun addTrackPoint(point: TrackPoint)
    suspend fun getTrackPoints(sessionId: Long): List<TrackPoint>
    suspend fun getLastTrackPoint(sessionId: Long): TrackPoint?

    suspend fun getSessionByClientId(clientId: String): ActivitySession? = null
    suspend fun getPendingCompletedSessions(): List<ActivitySession> = emptyList()
    suspend fun bindUnassignedSessionsToUser(userId: String, nowMillis: Long) = Unit
    suspend fun upsertSyncedSessionWithPoints(session: ActivitySession, points: List<TrackPoint>) = Unit
    suspend fun clearAllSessions() = Unit
}
