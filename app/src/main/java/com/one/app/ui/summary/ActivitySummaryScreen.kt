package com.one.app.ui.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.one.app.R
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.kingdom.KingdomRepository
import com.one.app.domain.kingdom.KingdomResult
import com.one.app.domain.progression.ActivityXpStatus
import com.one.app.domain.sync.SyncStatus
import com.one.app.ui.activity.ActivityFormatters
import com.one.app.ui.kingdom.CreateKingdomDialog
import com.one.app.ui.kingdom.KingdomsViewModel
import kotlinx.coroutines.launch

object ActivitySummaryTestTags {
    const val DISTANCE = "summary_distance"
    const val DURATION = "summary_duration"
    const val AVG_SPEED = "summary_avg_speed"
    const val MAX_SPEED = "summary_max_speed"
    const val PACE = "summary_pace"
    const val SYNC_STATUS = "summary_sync_status"
    const val XP_CARD = "summary_xp_card"
    const val XP_TEXT = "summary_xp_text"
    const val LEVEL_UP_BADGE = "summary_level_up_badge"
    const val MAP_ONLINE_VIEW = "summary_map_online"
    const val MAP_OFFLINE_CANVAS = "summary_map_offline_canvas"
    const val MAP_OFFLINE_BADGE = "summary_map_offline_badge"
    const val MAP_EMPTY_STATE = "summary_map_empty"
    const val MAP_SINGLE_POINT_LABEL = "summary_map_single_point"
    const val MAP_EXPAND_BUTTON = "summary_map_expand_button"
    const val MAP_FULLSCREEN_DIALOG = "summary_map_fullscreen_dialog"
    const val MAP_FULLSCREEN_CLOSE = "summary_map_fullscreen_close"
    const val CREATE_KINGDOM_BUTTON = "summary_create_kingdom_button"
    const val BACK_HOME_BUTTON = "summary_back_home_button"
}

@Composable
fun ActivitySummaryRoute(
    sessionId: Long,
    activityRepository: ActivityRepository,
    onReturnHome: () -> Unit,
    onRetrySyncClick: (() -> Unit)? = null,
    kingdomRepository: KingdomRepository? = null,
    onKingdomCreated: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    isOnlineOverride: Boolean? = null,
    viewModel: ActivitySummaryViewModel = viewModel(
        factory = ActivitySummaryViewModel.factory(
            sessionId = sessionId,
            activityRepository = activityRepository,
        ),
    ),
) {
    val context = LocalContext.current
    val isOnline = isOnlineOverride ?: remember(context) { isNetworkAvailable(context) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()
    var isCreatingKingdom by rememberSaveable { mutableStateOf(false) }
    var createKingdomError by rememberSaveable { mutableStateOf<String?>(null) }

    ActivitySummaryScreen(
        uiState = uiState,
        isOnline = isOnline,
        onReturnHomeClick = onReturnHome,
        onRetrySyncClick = onRetrySyncClick,
        canCreateKingdom = kingdomRepository != null && onKingdomCreated != null,
        isCreatingKingdom = isCreatingKingdom,
        createKingdomError = createKingdomError,
        onClearCreateKingdomError = { createKingdomError = null },
        onCreateKingdom = if (kingdomRepository != null && onKingdomCreated != null) {
            { sourceClientId, name, description, onDismiss ->
                if (!isCreatingKingdom) {
                    coroutineScope.launch {
                        isCreatingKingdom = true
                        createKingdomError = null
                        when (val res = kingdomRepository.createKingdom(sourceClientId, name, description)) {
                            is KingdomResult.Success -> {
                                isCreatingKingdom = false
                                onDismiss()
                                onKingdomCreated(res.data.kingdom.id)
                            }

                            KingdomResult.NotAuthenticated -> {
                                isCreatingKingdom = false
                                createKingdomError = "Faça login na sua conta antes de criar um reino."
                            }

                            KingdomResult.NetworkError -> {
                                isCreatingKingdom = false
                                createKingdomError = "Sem conexão com o servidor no momento."
                            }

                            is KingdomResult.Error -> {
                                isCreatingKingdom = false
                                createKingdomError = res.message
                            }
                        }
                    }
                }
            }
        } else {
            null
        },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivitySummaryScreen(
    uiState: ActivitySummaryUiState,
    isOnline: Boolean,
    onReturnHomeClick: () -> Unit,
    onRetrySyncClick: (() -> Unit)? = null,
    canCreateKingdom: Boolean = false,
    isCreatingKingdom: Boolean = false,
    createKingdomError: String? = null,
    onClearCreateKingdomError: () -> Unit = {},
    onCreateKingdom: ((String, String, String, () -> Unit) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(text = stringResource(R.string.activity_summary_title))
                },
            )
        },
    ) { innerPadding ->
        when (uiState) {
            ActivitySummaryUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            ActivitySummaryUiState.NotFound -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.activity_summary_not_found),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Button(
                        onClick = onReturnHomeClick,
                        modifier = Modifier.testTag(ActivitySummaryTestTags.BACK_HOME_BUTTON),
                    ) {
                        Text(text = stringResource(R.string.activity_back_home_button))
                    }
                }
            }

            is ActivitySummaryUiState.Loaded -> {
                val session = uiState.session
                var showFullScreenMap by rememberSaveable { mutableStateOf(false) }
                var showCreateKingdomDialog by rememberSaveable { mutableStateOf(false) }

                if (showFullScreenMap && !uiState.route.isEmpty) {
                    FullScreenRouteMapDialog(
                        route = uiState.route,
                        isOnline = isOnline,
                        onDismiss = { showFullScreenMap = false },
                    )
                }

                if (showCreateKingdomDialog && onCreateKingdom != null) {
                    CreateKingdomDialog(
                        eligibleActivities = listOf(session),
                        lockedActivity = session,
                        isSubmitting = isCreatingKingdom,
                        errorMessage = createKingdomError,
                        onDismiss = {
                            showCreateKingdomDialog = false
                            onClearCreateKingdomError()
                        },
                        onConfirm = { clientId, name, description ->
                            onCreateKingdom(clientId, name, description) {
                                showCreateKingdomDialog = false
                            }
                        },
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.activity_summary_type_label,
                                    session.type.displayName,
                                ),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            val syncBadgeText = when (session.syncStatus) {
                                SyncStatus.SYNCED -> stringResource(R.string.sync_status_synced)
                                SyncStatus.SYNCING -> stringResource(R.string.sync_status_syncing)
                                SyncStatus.FAILED -> stringResource(R.string.sync_status_failed)
                                SyncStatus.PENDING -> stringResource(R.string.sync_status_pending)
                            }
                            Text(
                                text = syncBadgeText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.testTag(ActivitySummaryTestTags.SYNC_STATUS),
                            )
                            if (session.syncStatus == SyncStatus.FAILED && onRetrySyncClick != null) {
                                androidx.compose.material3.TextButton(onClick = onRetrySyncClick) {
                                    Text(text = stringResource(R.string.sync_retry_button))
                                }
                            }
                        }
                    }

                    ActivityXpRewardCard(session = session)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MetricTile(
                            label = stringResource(R.string.activity_metric_distance_label),
                            value = ActivityFormatters.formatDistanceKm(session.totalDistanceMeters),
                            valueTag = ActivitySummaryTestTags.DISTANCE,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = stringResource(R.string.activity_metric_duration_label),
                            value = ActivityFormatters.formatDuration(session.activeDurationMillis),
                            valueTag = ActivitySummaryTestTags.DURATION,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MetricTile(
                            label = stringResource(R.string.activity_metric_avg_speed_label),
                            value = ActivityFormatters.formatSpeedKmh(session.averageSpeedMps),
                            valueTag = ActivitySummaryTestTags.AVG_SPEED,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = stringResource(R.string.activity_metric_max_speed_label),
                            value = ActivityFormatters.formatSpeedKmh(session.maxSpeedMps),
                            valueTag = ActivitySummaryTestTags.MAX_SPEED,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (session.type == ActivityType.RUNNING) {
                        MetricTile(
                            label = stringResource(R.string.activity_metric_pace_label),
                            value = ActivityFormatters.formatPaceMinPerKm(session.averagePaceSecondsPerKm),
                            valueTag = ActivitySummaryTestTags.PACE,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.activity_map_section_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            RouteMapView(
                                route = uiState.route,
                                isOnline = isOnline,
                                onExpandClick = if (!uiState.route.isEmpty) {
                                    { showFullScreenMap = true }
                                } else {
                                    null
                                },
                            )
                        }
                    }

                    val isEligibleForKingdom = canCreateKingdom &&
                        onCreateKingdom != null &&
                        session.syncStatus == SyncStatus.SYNCED &&
                        session.totalDistanceMeters >= KingdomsViewModel.MIN_ELIGIBLE_DISTANCE_METERS &&
                        session.validPointCount >= KingdomsViewModel.MIN_ELIGIBLE_POINTS

                    if (isEligibleForKingdom) {
                        OutlinedButton(
                            onClick = {
                                onClearCreateKingdomError()
                                showCreateKingdomDialog = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(ActivitySummaryTestTags.CREATE_KINGDOM_BUTTON),
                        ) {
                            Text(text = stringResource(R.string.kingdom_create_from_summary_button))
                        }
                    }

                    Button(
                        onClick = onReturnHomeClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(ActivitySummaryTestTags.BACK_HOME_BUTTON),
                    ) {
                        Text(text = stringResource(R.string.activity_back_home_button))
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityXpRewardCard(session: com.one.app.domain.activity.ActivitySession) {
    val xpMessage = when (session.xpStatus) {
        ActivityXpStatus.PENDING_VALIDATION -> stringResource(R.string.summary_xp_pending)
        ActivityXpStatus.AWARDED,
        ActivityXpStatus.AWARDED_CAPPED -> stringResource(R.string.summary_xp_awarded, session.xpAwarded ?: 0)
        ActivityXpStatus.DAILY_CAP_REACHED -> stringResource(R.string.summary_xp_daily_cap)
        ActivityXpStatus.TOO_SHORT -> stringResource(R.string.summary_xp_too_short)
        ActivityXpStatus.INSUFFICIENT_DATA -> stringResource(R.string.summary_xp_insufficient_data)
        ActivityXpStatus.IMPLAUSIBLE_SPEED -> stringResource(R.string.summary_xp_implausible_speed)
        ActivityXpStatus.OVERLAPPING_TIME -> stringResource(R.string.summary_xp_overlapping)
        ActivityXpStatus.OUTSIDE_RETROACTIVE_WINDOW -> stringResource(R.string.summary_xp_outside_window)
        ActivityXpStatus.PRE_PROGRESSION_ACTIVITY -> stringResource(R.string.summary_xp_pre_sprint5)
    }

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ActivitySummaryTestTags.XP_CARD),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.summary_xp_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (session.leveledUp) {
                    Text(
                        text = stringResource(R.string.summary_xp_level_up),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag(ActivitySummaryTestTags.LEVEL_UP_BADGE),
                    )
                }
            }
            Text(
                text = xpMessage,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.testTag(ActivitySummaryTestTags.XP_TEXT),
            )
            if (session.bonusXpAwarded > 0) {
                Text(
                    text = stringResource(R.string.summary_xp_bonus, session.bonusXpAwarded),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (session.xpStatus == ActivityXpStatus.AWARDED_CAPPED) {
                Text(
                    text = stringResource(R.string.summary_xp_capped_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    valueTag: String,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag(valueTag),
            )
        }
    }
}
