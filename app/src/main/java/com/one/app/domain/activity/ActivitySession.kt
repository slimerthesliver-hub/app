package com.one.app.domain.activity

import com.one.app.domain.progression.ActivityXpStatus
import com.one.app.domain.sync.SyncStatus

/**
 * Representa uma sessão de corrida ou ciclismo gravada por GPS com métricas,
 * estado de sincronização e resultado de XP validado pelo backend.
 */
data class ActivitySession(
    val id: Long = 0L,
    val type: ActivityType,
    val status: ActivityStatus,
    val startedAtMillis: Long,
    val endedAtMillis: Long? = null,
    val activeDurationMillis: Long = 0L,
    val lastResumedAtMillis: Long? = null,
    val totalDistanceMeters: Double = 0.0,
    val currentSegmentIndex: Int = 0,
    val averageSpeedMps: Double? = null,
    val maxSpeedMps: Double? = null,
    val averagePaceSecondsPerKm: Double? = null,
    val validPointCount: Int = 0,
    val clientId: String = "",
    val userId: String? = null,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
    val retryCount: Int = 0,
    val lastSyncAttemptMillis: Long? = null,
    val lastSyncError: String? = null,
    val updatedAtMillis: Long = 0L,
    val xpAwarded: Int? = null,
    val bonusXpAwarded: Int = 0,
    val xpStatus: ActivityXpStatus = ActivityXpStatus.PENDING_VALIDATION,
    val leveledUp: Boolean = false,
)
