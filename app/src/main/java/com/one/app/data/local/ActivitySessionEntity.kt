package com.one.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Entidade Room que representa uma sessão de corrida ou ciclismo.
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
)
