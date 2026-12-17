package com.one.app.domain.activity

/**
 * Máquina de estados pura para transições válidas de uma sessão de atividade.
 */
object ActivityStateMachine {

    fun start(type: ActivityType, nowMillis: Long): ActivitySession =
        ActivitySession(
            type = type,
            status = ActivityStatus.RECORDING,
            startedAtMillis = nowMillis,
            endedAtMillis = null,
            activeDurationMillis = 0L,
            lastResumedAtMillis = nowMillis,
            totalDistanceMeters = 0.0,
            currentSegmentIndex = 0,
        )

    fun pause(session: ActivitySession, nowMillis: Long): ActivitySession {
        check(session.status == ActivityStatus.RECORDING) {
            "Cannot pause session in status ${session.status}"
        }
        val elapsed = computeElapsedDurationMillis(session, nowMillis)
        return session.copy(
            status = ActivityStatus.PAUSED,
            activeDurationMillis = elapsed,
            lastResumedAtMillis = null,
        )
    }

    fun resume(session: ActivitySession, nowMillis: Long): ActivitySession {
        check(session.status == ActivityStatus.PAUSED || session.status == ActivityStatus.INTERRUPTED) {
            "Cannot resume session in status ${session.status}"
        }
        return session.copy(
            status = ActivityStatus.RECORDING,
            lastResumedAtMillis = nowMillis,
            currentSegmentIndex = session.currentSegmentIndex + 1,
        )
    }

    fun markInterrupted(session: ActivitySession, nowMillis: Long): ActivitySession {
        check(session.status == ActivityStatus.RECORDING) {
            "Cannot mark session interrupted from status ${session.status}"
        }
        val elapsed = computeElapsedDurationMillis(session, nowMillis)
        return session.copy(
            status = ActivityStatus.INTERRUPTED,
            activeDurationMillis = elapsed,
            lastResumedAtMillis = null,
        )
    }

    fun complete(session: ActivitySession, nowMillis: Long): ActivitySession {
        check(session.status.isOpen) {
            "Cannot complete session already in status ${session.status}"
        }
        val elapsed = computeElapsedDurationMillis(session, nowMillis)
        return session.copy(
            status = ActivityStatus.COMPLETED,
            activeDurationMillis = elapsed,
            lastResumedAtMillis = null,
            endedAtMillis = nowMillis,
        )
    }

    fun computeElapsedDurationMillis(session: ActivitySession, nowMillis: Long): Long {
        if (session.status != ActivityStatus.RECORDING) {
            return session.activeDurationMillis
        }
        val resumedAt = session.lastResumedAtMillis ?: return session.activeDurationMillis
        val currentSlice = (nowMillis - resumedAt).coerceAtLeast(0L)
        return session.activeDurationMillis + currentSlice
    }
}
