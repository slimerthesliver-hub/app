package com.one.app.tracking

import com.one.app.domain.activity.ActivityMetricsCalculator
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStateMachine
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivitySummaryCalculator
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.GpsSignalStatus
import com.one.app.domain.activity.TrackPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class TrackingRuntimeState(
    val isServiceRunning: Boolean = false,
    val gpsSignalStatus: GpsSignalStatus = GpsSignalStatus.ACQUIRING,
    val latestAccuracyMeters: Float? = null,
    val lastValidPointTimestampMillis: Long? = null,
    val isProviderEnabled: Boolean = true,
)

/**
 * Coordena as transições de estado da atividade, filtragem de pontos GPS e agendamento
 * de consolidação, mantendo a lógica isolada do Android Service para fácil testabilidade.
 */
class ActivityTrackingCoordinator(
    private val activityRepository: ActivityRepository,
    private val workScheduler: ActivityWorkScheduler,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()
    private val _runtimeState = MutableStateFlow(TrackingRuntimeState())
    val runtimeState: StateFlow<TrackingRuntimeState> = _runtimeState.asStateFlow()

    fun setServiceRunning(running: Boolean) {
        _runtimeState.update { current ->
            if (!running) {
                current.copy(isServiceRunning = false)
            } else {
                current.copy(isServiceRunning = true)
            }
        }
    }

    suspend fun startOrGetActiveSession(type: ActivityType): ActivitySession = mutex.withLock {
        val existing = activityRepository.getActiveSession()
        if (existing != null) {
            return@withLock existing
        }

        val now = clockMillis()
        val initial = ActivityStateMachine.start(type = type, nowMillis = now)
        val createdId = activityRepository.createSession(initial)
        _runtimeState.update {
            it.copy(
                gpsSignalStatus = GpsSignalStatus.ACQUIRING,
                latestAccuracyMeters = null,
                lastValidPointTimestampMillis = null,
                isProviderEnabled = true,
            )
        }
        initial.copy(id = createdId)
    }

    suspend fun pauseActiveSession(): ActivitySession? = mutex.withLock {
        val current = activityRepository.getActiveSession() ?: return@withLock null
        if (current.status != ActivityStatus.RECORDING) return@withLock current

        val paused = ActivityStateMachine.pause(current, clockMillis())
        activityRepository.updateSession(paused)
        paused
    }

    suspend fun resumeActiveSession(): ActivitySession? = mutex.withLock {
        val current = activityRepository.getActiveSession() ?: return@withLock null
        if (current.status != ActivityStatus.PAUSED && current.status != ActivityStatus.INTERRUPTED) {
            return@withLock current
        }

        val resumed = ActivityStateMachine.resume(current, clockMillis())
        activityRepository.updateSession(resumed)
        _runtimeState.update {
            it.copy(
                gpsSignalStatus = GpsSignalStatus.ACQUIRING,
                lastValidPointTimestampMillis = null,
            )
        }
        resumed
    }

    suspend fun completeActiveSession(): ActivitySession? = mutex.withLock {
        val current = activityRepository.getActiveSession() ?: return@withLock null
        if (!current.status.isOpen) return@withLock current

        val completed = ActivityStateMachine.complete(current, clockMillis())
        val points = activityRepository.getTrackPoints(completed.id)
        val computed = ActivitySummaryCalculator.computeMetrics(
            activityType = completed.type,
            activeDurationMillis = completed.activeDurationMillis,
            points = points,
        )
        val finalized = completed.copy(
            totalDistanceMeters = computed.totalDistanceMeters,
            averageSpeedMps = computed.averageSpeedMps,
            maxSpeedMps = computed.maxSpeedMps,
            averagePaceSecondsPerKm = computed.averagePaceSecondsPerKm,
            validPointCount = computed.validPointCount,
        )
        activityRepository.updateSession(finalized)
        workScheduler.scheduleSessionConsolidation(finalized.id)
        _runtimeState.update {
            TrackingRuntimeState(isServiceRunning = false)
        }
        finalized
    }

    suspend fun onLocationEvent(event: LocationSourceEvent) = mutex.withLock {
        when (event) {
            is LocationSourceEvent.ProviderAvailability -> {
                val now = clockMillis()
                _runtimeState.update { current ->
                    current.copy(
                        isProviderEnabled = event.isEnabled,
                        gpsSignalStatus = ActivityMetricsCalculator.classifySignal(
                            lastValidPointTimestampMillis = current.lastValidPointTimestampMillis,
                            latestAccuracyMeters = current.latestAccuracyMeters,
                            isProviderEnabled = event.isEnabled,
                            nowMillis = now,
                        ),
                    )
                }
            }

            is LocationSourceEvent.Sample -> {
                val activeSession = activityRepository.getActiveSession() ?: return@withLock
                if (activeSession.status != ActivityStatus.RECORDING) return@withLock

                val sample = event.sample
                val previousPoint = activityRepository.getLastTrackPoint(activeSession.id)
                val candidate = TrackPoint(
                    sessionId = activeSession.id,
                    segmentIndex = activeSession.currentSegmentIndex,
                    latitude = sample.latitude,
                    longitude = sample.longitude,
                    timestampMillis = sample.timestampMillis,
                    accuracyMeters = sample.accuracyMeters,
                    speedMetersPerSecond = sample.speedMetersPerSecond,
                )

                val accepted = ActivityMetricsCalculator.isAcceptablePoint(
                    candidate = candidate,
                    previousPoint = previousPoint,
                    activityType = activeSession.type,
                )

                val now = clockMillis()
                if (accepted) {
                    val deltaMeters = ActivityMetricsCalculator.segmentDeltaMeters(previousPoint, candidate)
                    activityRepository.addTrackPoint(candidate)
                    activityRepository.updateSession(
                        activeSession.copy(
                            totalDistanceMeters = activeSession.totalDistanceMeters + deltaMeters,
                            validPointCount = activeSession.validPointCount + 1,
                        ),
                    )
                    _runtimeState.update { current ->
                        current.copy(
                            latestAccuracyMeters = sample.accuracyMeters,
                            lastValidPointTimestampMillis = now,
                            isProviderEnabled = true,
                            gpsSignalStatus = ActivityMetricsCalculator.classifySignal(
                                lastValidPointTimestampMillis = now,
                                latestAccuracyMeters = sample.accuracyMeters,
                                isProviderEnabled = true,
                                nowMillis = now,
                            ),
                        )
                    }
                } else {
                    _runtimeState.update { current ->
                        current.copy(
                            latestAccuracyMeters = sample.accuracyMeters,
                            gpsSignalStatus = ActivityMetricsCalculator.classifySignal(
                                lastValidPointTimestampMillis = current.lastValidPointTimestampMillis,
                                latestAccuracyMeters = sample.accuracyMeters,
                                isProviderEnabled = current.isProviderEnabled,
                                nowMillis = now,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun refreshSignalTimeout() {
        val now = clockMillis()
        _runtimeState.update { current ->
            current.copy(
                gpsSignalStatus = ActivityMetricsCalculator.classifySignal(
                    lastValidPointTimestampMillis = current.lastValidPointTimestampMillis,
                    latestAccuracyMeters = current.latestAccuracyMeters,
                    isProviderEnabled = current.isProviderEnabled,
                    nowMillis = now,
                ),
            )
        }
    }
}
