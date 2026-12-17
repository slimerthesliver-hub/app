package com.one.app.ui.navigation

import com.one.app.domain.activity.ActivityType

/**
 * Rotas de navegação das Sprints 1 e 2.
 */
object AppDestinations {
    const val CHARACTER_CREATION = "character_creation"
    const val HOME = "home"
    const val ARG_ACTIVITY_TYPE = "type"
    const val ACTIVITY_RECORDING_PATTERN = "activity_recording?$ARG_ACTIVITY_TYPE={$ARG_ACTIVITY_TYPE}"

    fun activityRecordingRoute(type: ActivityType? = null): String =
        if (type != null) {
            "activity_recording?$ARG_ACTIVITY_TYPE=${type.storageKey}"
        } else {
            "activity_recording?$ARG_ACTIVITY_TYPE=${ActivityType.RUNNING.storageKey}"
        }
}
