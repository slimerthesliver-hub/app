package com.one.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Entidade Room que representa uma sessão de corrida ou ciclismo e suas métricas consolidadas.
 */
@Entity(tableName = "activity_sessions")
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
)
