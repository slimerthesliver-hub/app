package com.one.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Operações de leitura, escrita e sincronização de sessões de atividade e pontos GPS no Room.
 */
@Dao
interface ActivityDao {
    @Query(
        """
        SELECT * FROM activity_sessions
        WHERE statusKey IN ('recording', 'paused', 'interrupted')
        ORDER BY startedAtMillis DESC
        LIMIT 1
        """,
    )
    fun observeActiveSession(): Flow<ActivitySessionEntity?>

    @Query(
        """
        SELECT * FROM activity_sessions
        WHERE statusKey IN ('recording', 'paused', 'interrupted')
        ORDER BY startedAtMillis DESC
        LIMIT 1
        """,
    )
    suspend fun getActiveSession(): ActivitySessionEntity?

    @Query("SELECT * FROM activity_sessions WHERE id = :sessionId LIMIT 1")
    fun observeSession(sessionId: Long): Flow<ActivitySessionEntity?>

    @Query("SELECT * FROM activity_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSession(sessionId: Long): ActivitySessionEntity?

    @Query("SELECT * FROM activity_sessions WHERE clientId = :clientId LIMIT 1")
    suspend fun getSessionByClientId(clientId: String): ActivitySessionEntity?

    @Query(
        """
        SELECT * FROM activity_sessions
        WHERE statusKey = 'completed'
        ORDER BY startedAtMillis DESC
        """,
    )
    fun observeCompletedSessions(): Flow<List<ActivitySessionEntity>>

    @Query(
        """
        SELECT * FROM activity_sessions
        WHERE statusKey = 'completed' AND syncStatusKey IN ('pending', 'failed', 'syncing')
        ORDER BY startedAtMillis ASC
        """,
    )
    suspend fun getPendingCompletedSessions(): List<ActivitySessionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSession(session: ActivitySessionEntity): Long

    @Update
    suspend fun updateSession(session: ActivitySessionEntity)

    @Query(
        """
        UPDATE activity_sessions
        SET userId = :userId, updatedAtMillis = :updatedAtMillis
        WHERE userId IS NULL OR userId = ''
        """,
    )
    suspend fun bindUnassignedSessionsToUser(userId: String, updatedAtMillis: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrackPoint(point: TrackPointEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrackPoints(points: List<TrackPointEntity>)

    @Query("DELETE FROM track_points WHERE sessionId = :sessionId")
    suspend fun deleteTrackPointsForSession(sessionId: Long)

    @Query("DELETE FROM activity_sessions")
    suspend fun deleteAllSessions()

    @Query(
        """
        SELECT * FROM track_points
        WHERE sessionId = :sessionId
        ORDER BY timestampMillis ASC, id ASC
        """,
    )
    fun observeTrackPoints(sessionId: Long): Flow<List<TrackPointEntity>>

    @Query(
        """
        SELECT * FROM track_points
        WHERE sessionId = :sessionId
        ORDER BY timestampMillis ASC, id ASC
        """,
    )
    suspend fun getTrackPoints(sessionId: Long): List<TrackPointEntity>

    @Query(
        """
        SELECT * FROM track_points
        WHERE sessionId = :sessionId
        ORDER BY timestampMillis DESC, id DESC
        LIMIT 1
        """,
    )
    suspend fun getLastTrackPoint(sessionId: Long): TrackPointEntity?

    @Transaction
    suspend fun upsertSyncedSessionWithPoints(
        session: ActivitySessionEntity,
        points: List<TrackPointEntity>,
    ) {
        val existing = getSessionByClientId(session.clientId)
        if (existing != null && existing.statusKey != "completed") {
            return
        }
        val sessionId = if (existing == null) {
            insertSession(session.copy(id = 0L))
        } else {
            val preserveExistingXp = session.xpAwarded == null &&
                session.xpStatusKey == "pending_validation" &&
                existing.xpStatusKey != "pending_validation"
            val merged = session.copy(
                id = existing.id,
                xpAwarded = if (preserveExistingXp) existing.xpAwarded else session.xpAwarded,
                bonusXpAwarded = if (preserveExistingXp) existing.bonusXpAwarded else session.bonusXpAwarded,
                xpStatusKey = if (preserveExistingXp) existing.xpStatusKey else session.xpStatusKey,
                leveledUp = session.leveledUp || existing.leveledUp,
            )
            updateSession(merged)
            existing.id
        }
        if (points.isNotEmpty()) {
            deleteTrackPointsForSession(sessionId)
            insertTrackPoints(points.map { it.copy(id = 0L, sessionId = sessionId) })
        }
    }
}
