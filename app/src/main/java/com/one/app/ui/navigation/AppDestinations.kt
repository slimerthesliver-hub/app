package com.one.app.ui.navigation

import com.one.app.domain.activity.ActivityType

/**
 * Rotas de navegação das Sprints 1 a 4.
 */
object AppDestinations {
    const val CHARACTER_CREATION = "character_creation"
    const val HOME = "home"
    const val AUTH = "auth"
    const val PROGRESSION = "progression"
    const val KINGDOMS = "kingdoms"
    const val AVATAR_CUSTOMIZATION = "avatar_customization"
    const val ARG_KINGDOM_ID = "kingdomId"
    const val KINGDOM_DETAIL_PATTERN = "kingdom/{$ARG_KINGDOM_ID}"
    const val ARG_ACTIVITY_TYPE = "type"
    const val ACTIVITY_RECORDING_PATTERN = "activity_recording?$ARG_ACTIVITY_TYPE={$ARG_ACTIVITY_TYPE}"
    const val ARG_SESSION_ID = "sessionId"
    const val ACTIVITY_SUMMARY_PATTERN = "activity_summary/{$ARG_SESSION_ID}"

    fun activityRecordingRoute(type: ActivityType? = null): String =
        if (type != null) {
            "activity_recording?$ARG_ACTIVITY_TYPE=${type.storageKey}"
        } else {
            "activity_recording?$ARG_ACTIVITY_TYPE=${ActivityType.RUNNING.storageKey}"
        }

    fun activitySummaryRoute(sessionId: Long): String = "activity_summary/$sessionId"

    fun kingdomDetailRoute(kingdomId: String): String = "kingdom/$kingdomId"
}
