package com.one.app.ui.activity

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.one.app.R
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.GpsSignalStatus
import com.one.app.tracking.ActivityTrackingCoordinator
import com.one.app.tracking.TrackingServiceLauncher
import com.one.app.ui.theme.OneTheme

object ActivityRecordingTestTags {
    const val START_BUTTON = "activity_start_button"
    const val PAUSE_BUTTON = "activity_pause_button"
    const val RESUME_BUTTON = "activity_resume_button"
    const val FINISH_BUTTON = "activity_finish_button"
    const val CONFIRM_FINISH_BUTTON = "activity_confirm_finish_button"
    const val CANCEL_FINISH_BUTTON = "activity_cancel_finish_button"
    const val RETURN_HOME_BUTTON = "activity_return_home_button"
    const val PERMISSION_CARD = "activity_permission_card"
    const val STATUS_TEXT = "activity_status_text"
    const val GPS_STATUS_TEXT = "activity_gps_status_text"
    const val DURATION_TEXT = "activity_duration_text"
    const val DISTANCE_TEXT = "activity_distance_text"
    const val SUMMARY_CARD = "activity_summary_card"

    fun typeChip(type: ActivityType): String = "activity_type_chip_${type.storageKey}"
}

@Composable
fun ActivityRecordingRoute(
    initialActivityType: ActivityType,
    activityRepository: ActivityRepository,
    trackingCoordinator: ActivityTrackingCoordinator,
    serviceLauncher: TrackingServiceLauncher,
    onNavigateHome: () -> Unit,
    onActivityFinished: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: ActivityRecordingViewModel = viewModel(
        factory = ActivityRecordingViewModel.factory(
            initialActivityType = initialActivityType,
            activityRepository = activityRepository,
            trackingCoordinator = trackingCoordinator,
            serviceLauncher = serviceLauncher,
        ),
    ),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var hasRequestedPermissionsOnce by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(uiState.completedSession?.id) {
        val completedId = uiState.completedSession?.id
        if (completedId != null) {
            onActivityFinished(completedId)
        }
    }

    fun refreshPermissions() {
        val status = evaluateLocationPermissionStatus(
            context = context,
            hasRequestedOnce = hasRequestedPermissionsOnce,
        )
        val notificationsDenied = isNotificationPermissionDenied(
            context = context,
            hasRequestedOnce = hasRequestedPermissionsOnce,
        )
        viewModel.onPermissionStatusUpdated(
            status = status,
            notificationPermissionDenied = notificationsDenied,
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        hasRequestedPermissionsOnce = true
        refreshPermissions()
    }

    LaunchedEffect(Unit) {
        refreshPermissions()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = uiState.activeSession != null) {
        viewModel.onRequestLeaveActiveScreen()
    }

    ActivityRecordingScreen(
        uiState = uiState,
        onActivityTypeSelected = viewModel::onActivityTypeSelected,
        onRequestPermissionsClick = {
            val permissions = buildList {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            permissionLauncher.launch(permissions)
        },
        onOpenAppSettingsClick = {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            )
            context.startActivity(intent)
        },
        onStartClick = viewModel::onStartClick,
        onPauseClick = viewModel::onPauseClick,
        onResumeClick = viewModel::onResumeClick,
        onRequestFinishClick = viewModel::onRequestFinishClick,
        onDismissFinishDialog = viewModel::onDismissFinishDialog,
        onConfirmFinishClick = viewModel::onConfirmFinishClick,
        onDismissLeaveDialog = viewModel::onDismissLeaveDialog,
        onConfirmLeaveToHome = {
            viewModel.onDismissLeaveDialog()
            onNavigateHome()
        },
        onReturnHomeClick = onNavigateHome,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityRecordingScreen(
    uiState: ActivityRecordingUiState,
    onActivityTypeSelected: (ActivityType) -> Unit,
    onRequestPermissionsClick: () -> Unit,
    onOpenAppSettingsClick: () -> Unit,
    onStartClick: () -> Unit,
    onPauseClick: () -> Unit,
    onResumeClick: () -> Unit,
    onRequestFinishClick: () -> Unit,
    onDismissFinishDialog: () -> Unit,
    onConfirmFinishClick: () -> Unit,
    onDismissLeaveDialog: () -> Unit,
    onConfirmLeaveToHome: () -> Unit,
    onReturnHomeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (uiState.showFinishConfirmation) {
        AlertDialog(
            onDismissRequest = onDismissFinishDialog,
            title = { Text(text = stringResource(R.string.activity_finish_dialog_title)) },
            text = { Text(text = stringResource(R.string.activity_finish_dialog_body)) },
            confirmButton = {
                Button(
                    onClick = onConfirmFinishClick,
                    modifier = Modifier.testTag(ActivityRecordingTestTags.CONFIRM_FINISH_BUTTON),
                ) {
                    Text(text = stringResource(R.string.activity_finish_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissFinishDialog,
                    modifier = Modifier.testTag(ActivityRecordingTestTags.CANCEL_FINISH_BUTTON),
                ) {
                    Text(text = stringResource(R.string.activity_finish_dialog_cancel))
                }
            },
        )
    }

    if (uiState.showLeaveConfirmation) {
        AlertDialog(
            onDismissRequest = onDismissLeaveDialog,
            title = { Text(text = stringResource(R.string.activity_leave_dialog_title)) },
            text = { Text(text = stringResource(R.string.activity_leave_dialog_body)) },
            confirmButton = {
                Button(onClick = onDismissLeaveDialog) {
                    Text(text = stringResource(R.string.activity_leave_dialog_stay))
                }
            },
            dismissButton = {
                TextButton(onClick = onConfirmLeaveToHome) {
                    Text(text = stringResource(R.string.activity_leave_dialog_leave))
                }
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(text = stringResource(R.string.activity_screen_title))
                },
            )
        },
        bottomBar = {
            if (uiState.completedSession == null) {
                ActivityActionBar(
                    uiState = uiState,
                    onStartClick = onStartClick,
                    onPauseClick = onPauseClick,
                    onResumeClick = onResumeClick,
                    onRequestFinishClick = onRequestFinishClick,
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val completed = uiState.completedSession
            if (completed != null) {
                ActivitySummaryContent(
                    session = completed,
                    onReturnHomeClick = onReturnHomeClick,
                )
            } else {
                if (uiState.activeSession == null) {
                    ActivityTypeSelector(
                        selectedType = uiState.selectedType,
                        onSelect = onActivityTypeSelected,
                    )
                }

                if (uiState.permissionStatus != LocationPermissionUiStatus.GRANTED) {
                    PermissionGuidanceCard(
                        status = uiState.permissionStatus,
                        onRequestPermissionsClick = onRequestPermissionsClick,
                        onOpenAppSettingsClick = onOpenAppSettingsClick,
                    )
                }

                if (uiState.notificationPermissionDenied) {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.activity_notifications_denied_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                LiveMetricsCard(uiState = uiState)
            }
        }
    }
}

@Composable
private fun ActivityTypeSelector(
    selectedType: ActivityType,
    onSelect: (ActivityType) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.activity_select_type_label),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ActivityType.entries.forEach { type ->
                FilterChip(
                    selected = selectedType == type,
                    onClick = { onSelect(type) },
                    label = { Text(text = type.displayName) },
                    modifier = Modifier.testTag(ActivityRecordingTestTags.typeChip(type)),
                )
            }
        }
    }
}

@Composable
private fun PermissionGuidanceCard(
    status: LocationPermissionUiStatus,
    onRequestPermissionsClick: () -> Unit,
    onOpenAppSettingsClick: () -> Unit,
) {
    val bodyRes = when (status) {
        LocationPermissionUiStatus.COARSE_ONLY -> R.string.activity_permission_coarse_only
        LocationPermissionUiStatus.PERMANENTLY_DENIED -> R.string.activity_permission_permanently_denied
        LocationPermissionUiStatus.NOT_REQUESTED,
        LocationPermissionUiStatus.RATIONALE_NEEDED,
        LocationPermissionUiStatus.GRANTED -> R.string.activity_permission_rationale
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ActivityRecordingTestTags.PERMISSION_CARD),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.activity_permission_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                text = stringResource(bodyRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (status != LocationPermissionUiStatus.PERMANENTLY_DENIED) {
                    Button(onClick = onRequestPermissionsClick) {
                        Text(text = stringResource(R.string.activity_permission_grant_button))
                    }
                }
                if (status == LocationPermissionUiStatus.PERMANENTLY_DENIED ||
                    status == LocationPermissionUiStatus.COARSE_ONLY
                ) {
                    OutlinedButton(onClick = onOpenAppSettingsClick) {
                        Text(text = stringResource(R.string.activity_permission_settings_button))
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveMetricsCard(uiState: ActivityRecordingUiState) {
    val active = uiState.activeSession
    val statusText = when (active?.status) {
        null -> stringResource(R.string.activity_status_ready)
        ActivityStatus.RECORDING -> stringResource(R.string.activity_status_recording)
        ActivityStatus.PAUSED -> stringResource(R.string.activity_status_paused)
        ActivityStatus.INTERRUPTED -> stringResource(R.string.activity_status_interrupted)
        ActivityStatus.COMPLETED -> stringResource(R.string.activity_status_completed)
    }

    val gpsStatusText = when (uiState.gpsSignalStatus) {
        GpsSignalStatus.ACQUIRING -> stringResource(R.string.activity_gps_acquiring)
        GpsSignalStatus.AVAILABLE -> stringResource(R.string.activity_gps_available)
        GpsSignalStatus.WEAK -> stringResource(R.string.activity_gps_weak)
        GpsSignalStatus.LOST -> stringResource(R.string.activity_gps_lost)
        GpsSignalStatus.PROVIDER_DISABLED -> stringResource(R.string.activity_gps_provider_disabled)
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "${uiState.selectedType.displayName} • $statusText",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.testTag(ActivityRecordingTestTags.STATUS_TEXT),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.activity_metric_duration_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = ActivityFormatters.formatDuration(uiState.elapsedDurationMillis),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag(ActivityRecordingTestTags.DURATION_TEXT),
                    )
                }

                Column {
                    Text(
                        text = stringResource(R.string.activity_metric_distance_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = ActivityFormatters.formatDistanceKm(active?.totalDistanceMeters ?: 0.0),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag(ActivityRecordingTestTags.DISTANCE_TEXT),
                    )
                }
            }

            if (active != null && active.status == ActivityStatus.RECORDING) {
                Text(
                    text = gpsStatusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.testTag(ActivityRecordingTestTags.GPS_STATUS_TEXT),
                )
            }
        }
    }
}

@Composable
private fun ActivityActionBar(
    uiState: ActivityRecordingUiState,
    onStartClick: () -> Unit,
    onPauseClick: () -> Unit,
    onResumeClick: () -> Unit,
    onRequestFinishClick: () -> Unit,
) {
    Surface(
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        val active = uiState.activeSession
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (active == null) {
                Button(
                    onClick = onStartClick,
                    enabled = uiState.permissionStatus == LocationPermissionUiStatus.GRANTED,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(ActivityRecordingTestTags.START_BUTTON),
                ) {
                    Text(text = stringResource(R.string.activity_start_button))
                }
            } else {
                if (active.status == ActivityStatus.RECORDING) {
                    OutlinedButton(
                        onClick = onPauseClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(ActivityRecordingTestTags.PAUSE_BUTTON),
                    ) {
                        Text(text = stringResource(R.string.activity_pause_button))
                    }
                } else {
                    Button(
                        onClick = onResumeClick,
                        enabled = uiState.permissionStatus == LocationPermissionUiStatus.GRANTED,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(ActivityRecordingTestTags.RESUME_BUTTON),
                    ) {
                        Text(text = stringResource(R.string.activity_resume_button))
                    }
                }

                Button(
                    onClick = onRequestFinishClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag(ActivityRecordingTestTags.FINISH_BUTTON),
                ) {
                    Text(text = stringResource(R.string.activity_finish_button))
                }
            }
        }
    }
}

@Composable
private fun ActivitySummaryContent(
    session: ActivitySession,
    onReturnHomeClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ActivityRecordingTestTags.SUMMARY_CARD),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.activity_summary_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.activity_summary_saved_badge),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.activity_summary_type_label, session.type.displayName),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "${stringResource(R.string.activity_metric_duration_label)}: ${ActivityFormatters.formatDuration(session.activeDurationMillis)}",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = "${stringResource(R.string.activity_metric_distance_label)}: ${ActivityFormatters.formatDistanceKm(session.totalDistanceMeters)}",
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onReturnHomeClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ActivityRecordingTestTags.RETURN_HOME_BUTTON),
            ) {
                Text(text = stringResource(R.string.activity_back_home_button))
            }
        }
    }
}

private fun evaluateLocationPermissionStatus(
    context: Context,
    hasRequestedOnce: Boolean,
): LocationPermissionUiStatus {
    val fineGranted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    if (fineGranted) return LocationPermissionUiStatus.GRANTED

    val coarseGranted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    if (coarseGranted) return LocationPermissionUiStatus.COARSE_ONLY

    if (!hasRequestedOnce) return LocationPermissionUiStatus.NOT_REQUESTED

    val activity = context.findActivity()
    val showRationale = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(
        activity,
        Manifest.permission.ACCESS_FINE_LOCATION,
    )
    return if (showRationale) {
        LocationPermissionUiStatus.RATIONALE_NEEDED
    } else {
        LocationPermissionUiStatus.PERMANENTLY_DENIED
    }
}

private fun isNotificationPermissionDenied(
    context: Context,
    hasRequestedOnce: Boolean,
): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !hasRequestedOnce) {
        return false
    }
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) != PackageManager.PERMISSION_GRANTED
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Preview(showBackground = true)
@Composable
private fun ActivityRecordingScreenPreview() {
    OneTheme {
        ActivityRecordingScreen(
            uiState = ActivityRecordingUiState(
                selectedType = ActivityType.RUNNING,
                activeSession = ActivitySession(
                    id = 1L,
                    type = ActivityType.RUNNING,
                    status = ActivityStatus.RECORDING,
                    startedAtMillis = 0L,
                    activeDurationMillis = 125_000L,
                    lastResumedAtMillis = 0L,
                    totalDistanceMeters = 1_450.0,
                ),
                elapsedDurationMillis = 125_000L,
                gpsSignalStatus = GpsSignalStatus.AVAILABLE,
                permissionStatus = LocationPermissionUiStatus.GRANTED,
            ),
            onActivityTypeSelected = {},
            onRequestPermissionsClick = {},
            onOpenAppSettingsClick = {},
            onStartClick = {},
            onPauseClick = {},
            onResumeClick = {},
            onRequestFinishClick = {},
            onDismissFinishDialog = {},
            onConfirmFinishClick = {},
            onDismissLeaveDialog = {},
            onConfirmLeaveToHome = {},
            onReturnHomeClick = {},
        )
    }
}
