package com.one.app.ui.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStateMachine
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.tracking.ActivityTrackingCoordinator
import com.one.app.tracking.TrackingServiceLauncher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Gerencia o estado de gravação, permissões, cronômetro e resumo final da atividade.
 */
class ActivityRecordingViewModel(
    initialActivityType: ActivityType,
    private val activityRepository: ActivityRepository,
    private val trackingCoordinator: ActivityTrackingCoordinator,
    private val serviceLauncher: TrackingServiceLauncher,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val enableTicker: Boolean = true,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ActivityRecordingUiState(selectedType = initialActivityType),
    )
    val uiState: StateFlow<ActivityRecordingUiState> = _uiState.asStateFlow()

    private var trackedSessionId: Long? = null

    init {
        observeTrackingState()
        if (enableTicker) {
            startElapsedClockTicker()
        }
    }

    private fun observeTrackingState() {
        viewModelScope.launch {
            combine(
                activityRepository.observeActiveSession(),
                trackingCoordinator.runtimeState,
            ) { activeSession, runtime ->
                activeSession to runtime
            }.collect { (activeSession, runtime) ->
                if (activeSession != null) {
                    trackedSessionId = activeSession.id
                    val elapsed = ActivityStateMachine.computeElapsedDurationMillis(
                        session = activeSession,
                        nowMillis = clockMillis(),
                    )
                    _uiState.update { current ->
                        current.copy(
                            selectedType = activeSession.type,
                            activeSession = activeSession,
                            completedSession = null,
                            elapsedDurationMillis = elapsed,
                            gpsSignalStatus = runtime.gpsSignalStatus,
                        )
                    }
                } else {
                    val finishedId = trackedSessionId
                    val completed: ActivitySession? = if (finishedId != null) {
                        activityRepository.getSession(finishedId)
                            ?.takeIf { it.status == ActivityStatus.COMPLETED }
                    } else {
                        null
                    }
                    _uiState.update { current ->
                        current.copy(
                            activeSession = null,
                            completedSession = completed ?: current.completedSession,
                            elapsedDurationMillis = completed?.activeDurationMillis ?: 0L,
                            gpsSignalStatus = runtime.gpsSignalStatus,
                            showFinishConfirmation = false,
                            showLeaveConfirmation = false,
                        )
                    }
                }
            }
        }
    }

    private fun startElapsedClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                val active = _uiState.value.activeSession
                if (active != null && active.status == ActivityStatus.RECORDING) {
                    val elapsed = ActivityStateMachine.computeElapsedDurationMillis(
                        session = active,
                        nowMillis = clockMillis(),
                    )
                    _uiState.update { it.copy(elapsedDurationMillis = elapsed) }
                }
                delay(1_000L)
            }
        }
    }

    fun onActivityTypeSelected(type: ActivityType) {
        if (_uiState.value.activeSession != null) return
        _uiState.update { it.copy(selectedType = type) }
    }

    fun onPermissionStatusUpdated(
        status: LocationPermissionUiStatus,
        notificationPermissionDenied: Boolean,
    ) {
        _uiState.update {
            it.copy(
                permissionStatus = status,
                notificationPermissionDenied = notificationPermissionDenied,
            )
        }
    }

    fun onStartClick() {
        val current = _uiState.value
        if (current.activeSession != null) return
        if (current.permissionStatus != LocationPermissionUiStatus.GRANTED) return

        _uiState.update { it.copy(completedSession = null) }
        serviceLauncher.startTracking(current.selectedType)
    }

    fun onPauseClick() {
        val active = _uiState.value.activeSession ?: return
        if (active.status != ActivityStatus.RECORDING) return
        serviceLauncher.pauseTracking()
    }

    fun onResumeClick() {
        val current = _uiState.value
        val active = current.activeSession ?: return
        if (active.status != ActivityStatus.PAUSED && active.status != ActivityStatus.INTERRUPTED) return
        if (current.permissionStatus != LocationPermissionUiStatus.GRANTED) return
        serviceLauncher.resumeTracking()
    }

    fun onRequestFinishClick() {
        if (_uiState.value.activeSession == null) return
        _uiState.update { it.copy(showFinishConfirmation = true) }
    }

    fun onDismissFinishDialog() {
        _uiState.update { it.copy(showFinishConfirmation = false) }
    }

    fun onConfirmFinishClick() {
        val active = _uiState.value.activeSession ?: return
        _uiState.update { it.copy(showFinishConfirmation = false) }

        if (trackingCoordinator.runtimeState.value.isServiceRunning) {
            serviceLauncher.stopTracking()
        } else {
            viewModelScope.launch {
                val completed = trackingCoordinator.completeActiveSession()
                if (completed != null) {
                    _uiState.update {
                        it.copy(
                            activeSession = null,
                            completedSession = completed,
                            elapsedDurationMillis = completed.activeDurationMillis,
                        )
                    }
                }
            }
        }
    }

    fun onRequestLeaveActiveScreen() {
        if (_uiState.value.activeSession == null) return
        _uiState.update { it.copy(showLeaveConfirmation = true) }
    }

    fun onDismissLeaveDialog() {
        _uiState.update { it.copy(showLeaveConfirmation = false) }
    }

    companion object {
        fun factory(
            initialActivityType: ActivityType,
            activityRepository: ActivityRepository,
            trackingCoordinator: ActivityTrackingCoordinator,
            serviceLauncher: TrackingServiceLauncher,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ActivityRecordingViewModel(
                    initialActivityType = initialActivityType,
                    activityRepository = activityRepository,
                    trackingCoordinator = trackingCoordinator,
                    serviceLauncher = serviceLauncher,
                ) as T
        }
    }
}
