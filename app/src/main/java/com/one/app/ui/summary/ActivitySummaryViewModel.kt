package com.one.app.ui.summary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivitySummaryCalculator
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Carrega uma sessão salva no Room e seus pontos GPS para exibição do resumo e percurso.
 */
class ActivitySummaryViewModel(
    private val sessionId: Long,
    private val activityRepository: ActivityRepository,
) : ViewModel() {

    private var backfillAttempted = false

    val uiState: StateFlow<ActivitySummaryUiState> = combine(
        activityRepository.observeSession(sessionId),
        activityRepository.observeTrackPoints(sessionId),
    ) { session, points ->
        if (session == null) {
            ActivitySummaryUiState.NotFound
        } else {
            val needsBackfill = session.status == ActivityStatus.COMPLETED &&
                points.isNotEmpty() &&
                session.validPointCount == 0

            val resolvedSession = if (needsBackfill) {
                val computed = ActivitySummaryCalculator.computeMetrics(
                    activityType = session.type,
                    activeDurationMillis = session.activeDurationMillis,
                    points = points,
                )
                val updated = session.copy(
                    totalDistanceMeters = computed.totalDistanceMeters,
                    averageSpeedMps = computed.averageSpeedMps,
                    maxSpeedMps = computed.maxSpeedMps,
                    averagePaceSecondsPerKm = computed.averagePaceSecondsPerKm,
                    validPointCount = computed.validPointCount,
                )
                if (!backfillAttempted) {
                    backfillAttempted = true
                    viewModelScope.launch {
                        activityRepository.updateSession(updated)
                    }
                }
                updated
            } else {
                session
            }

            val route = ActivitySummaryCalculator.buildRoute(
                activityType = resolvedSession.type,
                points = points,
            )

            ActivitySummaryUiState.Loaded(
                session = resolvedSession,
                route = route,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ActivitySummaryUiState.Loading,
    )

    companion object {
        fun factory(
            sessionId: Long,
            activityRepository: ActivityRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ActivitySummaryViewModel(
                    sessionId = sessionId,
                    activityRepository = activityRepository,
                ) as T
        }
    }
}
