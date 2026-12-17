package com.one.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Operações de leitura e escrita de sessões de atividade e pontos GPS no Room.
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

    @Query(
        """
        SELECT * FROM activity_sessions
        WHERE statusKey = 'completed'
        ORDER BY startedAtMillis DESC
        """,
    )
    fun observeCompletedSessions(): Flow<List<ActivitySessionEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSession(session: ActivitySessionEntity): Long

    @Update
    suspend fun updateSession(session: ActivitySessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrackPoint(point: TrackPointEntity): Long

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
}
