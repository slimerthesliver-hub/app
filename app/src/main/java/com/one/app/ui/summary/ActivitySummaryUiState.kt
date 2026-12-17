package com.one.app.ui.summary

import com.one.app.domain.activity.ActivityRoute
import com.one.app.domain.activity.ActivitySession

sealed interface ActivitySummaryUiState {
    data object Loading : ActivitySummaryUiState
    data object NotFound : ActivitySummaryUiState
    data class Loaded(
        val session: ActivitySession,
        val route: ActivityRoute,
    ) : ActivitySummaryUiState
}
