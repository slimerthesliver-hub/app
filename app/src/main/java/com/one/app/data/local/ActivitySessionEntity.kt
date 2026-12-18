package com.one.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.one.app.domain.progression.ActivityXpStatus
import com.one.app.domain.sync.SyncStatus

/**
 * Entidade Room que representa uma sessão de corrida ou ciclismo, métricas, sync e XP validado.
 */
@Entity(
    tableName = "activity_sessions",
    indices = [
        Index(value = ["clientId"], unique = true),
    ],
)
data class ActivitySessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val typeKey: String,
    val statusKey: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long?,
    val activeDurationMillis: Long,
    val lastResumedAtMillis: Long?,
    val totalDistanceMeters: Double,
    val currentSegmentIndex: Int,
    val averageSpeedMps: Double? = null,
    val maxSpeedMps: Double? = null,
    val averagePaceSecondsPerKm: Double? = null,
    @ColumnInfo(defaultValue = "0")
    val validPointCount: Int = 0,
    @ColumnInfo(defaultValue = "''")
    val clientId: String = "",
    val userId: String? = null,
    @ColumnInfo(defaultValue = "'pending'")
    val syncStatusKey: String = SyncStatus.PENDING.storageKey,
    @ColumnInfo(defaultValue = "0")
    val retryCount: Int = 0,
    val lastSyncAttemptMillis: Long? = null,
    val lastSyncError: String? = null,
    @ColumnInfo(defaultValue = "0")
    val updatedAtMillis: Long = 0L,
    val xpAwarded: Int? = null,
    @ColumnInfo(defaultValue = "0")
    val bonusXpAwarded: Int = 0,
    @ColumnInfo(defaultValue = "'pending_validation'")
    val xpStatusKey: String = ActivityXpStatus.PENDING_VALIDATION.storageKey,
    @ColumnInfo(defaultValue = "0")
    val leveledUp: Boolean = false,
)
