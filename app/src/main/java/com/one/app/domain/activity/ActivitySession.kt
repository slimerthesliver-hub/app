package com.one.app.domain.activity

/**
 * Representa uma sessão de corrida ou ciclismo gravada por GPS (sem cálculos de XP).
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
)
