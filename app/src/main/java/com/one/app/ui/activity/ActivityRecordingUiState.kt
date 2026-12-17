package com.one.app.ui.activity

import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.GpsSignalStatus

enum class LocationPermissionUiStatus {
    NOT_REQUESTED,
    GRANTED,
    COARSE_ONLY,
    RATIONALE_NEEDED,
    PERMANENTLY_DENIED,
}

data class ActivityRecordingUiState(
    val selectedType: ActivityType = ActivityType.RUNNING,
    val activeSession: ActivitySession? = null,
    val completedSession: ActivitySession? = null,
    val elapsedDurationMillis: Long = 0L,
    val gpsSignalStatus: GpsSignalStatus = GpsSignalStatus.ACQUIRING,
    val permissionStatus: LocationPermissionUiStatus = LocationPermissionUiStatus.NOT_REQUESTED,
    val notificationPermissionDenied: Boolean = false,
    val showFinishConfirmation: Boolean = false,
    val showLeaveConfirmation: Boolean = false,
)
