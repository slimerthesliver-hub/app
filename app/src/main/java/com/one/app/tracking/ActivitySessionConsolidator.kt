package com.one.app.tracking

import com.one.app.domain.activity.ActivityMetricsCalculator
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStateMachine
import com.one.app.domain.activity.ActivityStatus

/**
 * Regras puras executadas pelos Workers para consolidar métricas finais e recuperar
 * sessões interrompidas após fechamento inesperado do processo.
 */
class ActivitySessionConsolidator(
    private val activityRepository: ActivityRepository,
) {
    suspend fun consolidateCompletedSession(sessionId: Long): ActivitySession? {
        val session = activityRepository.getSession(sessionId) ?: return null
        val points = activityRepository.getTrackPoints(sessionId)
        val recomputedDistance = ActivityMetricsCalculator.calculateTotalDistanceMeters(
            points = points,
            activityType = session.type,
        )
        val updated = session.copy(totalDistanceMeters = recomputedDistance)
        activityRepository.updateSession(updated)
        return updated
    }

    suspend fun recoverDanglingRecordingSession(isTrackingServiceRunning: Boolean): ActivitySession? {
        if (isTrackingServiceRunning) return null
        val activeSession = activityRepository.getActiveSession() ?: return null
        if (activeSession.status != ActivityStatus.RECORDING) return activeSession

        val lastPoint = activityRepository.getLastTrackPoint(activeSession.id)
        val interruptionTimestamp = maxOf(
            lastPoint?.timestampMillis ?: 0L,
            activeSession.lastResumedAtMillis ?: activeSession.startedAtMillis,
        )
        val interrupted = ActivityStateMachine.markInterrupted(activeSession, interruptionTimestamp)
        val points = activityRepository.getTrackPoints(activeSession.id)
        val recomputedDistance = ActivityMetricsCalculator.calculateTotalDistanceMeters(
            points = points,
            activityType = interrupted.type,
        )
        val finalSession = interrupted.copy(totalDistanceMeters = recomputedDistance)
        activityRepository.updateSession(finalSession)
        return finalSession
    }
}
