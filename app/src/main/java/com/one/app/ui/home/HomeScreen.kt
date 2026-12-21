package com.one.app.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.one.app.R
import com.one.app.domain.Character
import com.one.app.domain.CharacterRepository
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.auth.AuthRepository
import com.one.app.domain.progression.LevelProgressCalculator
import com.one.app.domain.progression.ProgressionRepository
import com.one.app.domain.sync.SyncStatus
import com.one.app.sync.SyncOrchestrator
import com.one.app.tracking.ActivityWorkScheduler
import com.one.app.ui.activity.ActivityFormatters
import com.one.app.ui.character.illustrationRes
import com.one.app.ui.privacy.PrivacyPolicyDialog
import com.one.app.ui.theme.OneTheme

object HomeTestTags {
    const val CHARACTER_NAME = "home_character_name"
    const val CHARACTER_RACE = "home_character_race"
    const val CHARACTER_LEVEL = "home_character_level"
    const val CHARACTER_XP = "home_character_xp"
    const val OPEN_PROGRESSION_BUTTON = "home_open_progression_button"
    const val OPEN_KINGDOMS_BUTTON = "home_open_kingdoms_button"
    const val START_RUNNING_BUTTON = "home_start_running_button"
    const val START_CYCLING_BUTTON = "home_start_cycling_button"
    const val RESUME_ACTIVE_BUTTON = "home_resume_active_button"
    const val ACCOUNT_SIGN_IN_BUTTON = "home_account_sign_in_button"
    const val SYNC_NOW_BUTTON = "home_sync_now_button"
    const val DELETE_ACCOUNT_BUTTON = "home_delete_account_button"
    const val PRIVACY_POLICY_BUTTON = "home_privacy_policy_button"

    fun completedSessionCard(sessionId: Long): String = "home_completed_session_$sessionId"
}

@Composable
fun HomeRoute(
    characterRepository: CharacterRepository,
    activityRepository: ActivityRepository,
    onStartActivity: (ActivityType) -> Unit,
    onOpenActiveSession: () -> Unit,
    onOpenSessionSummary: (Long) -> Unit,
    onOpenProgression: () -> Unit = {},
    onOpenKingdoms: () -> Unit = {},
    onOpenAuth: () -> Unit = {},
    onSignedOut: () -> Unit = {},
    authRepository: AuthRepository? = null,
    syncOrchestrator: SyncOrchestrator? = null,
    workScheduler: ActivityWorkScheduler? = null,
    progressionRepository: ProgressionRepository? = null,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.factory(
            characterRepository = characterRepository,
            activityRepository = activityRepository,
            authRepository = authRepository,
            syncOrchestrator = syncOrchestrator,
            workScheduler = workScheduler,
            progressionRepository = progressionRepository,
        ),
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(
        uiState = uiState,
        onStartActivity = onStartActivity,
        onOpenActiveSession = onOpenActiveSession,
        onOpenSessionSummary = onOpenSessionSummary,
        onOpenProgression = onOpenProgression,
        onOpenKingdoms = onOpenKingdoms,
        onOpenAuth = onOpenAuth,
        onSyncNowClick = viewModel::onSyncNowClick,
        onConfirmSignOut = { viewModel.onSignOutConfirmed(onSignedOut) },
        onConfirmDeleteAccount = { viewModel.onDeleteAccountConfirmed(onSignedOut) },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onStartActivity: (ActivityType) -> Unit = {},
    onOpenActiveSession: () -> Unit = {},
    onOpenSessionSummary: (Long) -> Unit = {},
    onOpenProgression: () -> Unit = {},
    onOpenKingdoms: () -> Unit = {},
    onOpenAuth: () -> Unit = {},
    onSyncNowClick: () -> Unit = {},
    onConfirmSignOut: () -> Unit = {},
    onConfirmDeleteAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteAccountDialog by rememberSaveable { mutableStateOf(false) }
    var showPrivacyPolicyDialog by rememberSaveable { mutableStateOf(false) }

    if (showPrivacyPolicyDialog) {
        PrivacyPolicyDialog(onDismiss = { showPrivacyPolicyDialog = false })
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            title = { Text(text = stringResource(R.string.home_delete_account_dialog_title)) },
            text = { Text(text = stringResource(R.string.home_delete_account_dialog_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountDialog = false
                        onConfirmDeleteAccount()
                    },
                ) {
                    Text(text = stringResource(R.string.home_delete_account_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) {
                    Text(text = stringResource(R.string.activity_finish_dialog_cancel))
                }
            },
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text(text = stringResource(R.string.home_sign_out_dialog_title)) },
            text = { Text(text = stringResource(R.string.home_sign_out_dialog_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onConfirmSignOut()
                    },
                ) {
                    Text(text = stringResource(R.string.home_sign_out_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text(text = stringResource(R.string.activity_finish_dialog_cancel))
                }
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(text = stringResource(R.string.home_screen_title))
                },
            )
        },
    ) { innerPadding ->
        when (uiState) {
            HomeUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            HomeUiState.Empty -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.home_missing_character),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }

            is HomeUiState.Loaded -> {
                val character = uiState.character
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    val levelSnapshot = LevelProgressCalculator.snapshotFromTotalXp(uiState.progression.totalXp)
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = character.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.testTag(HomeTestTags.CHARACTER_NAME),
                                )
                                Text(
                                    text = stringResource(R.string.progression_level_label, levelSnapshot.level),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.testTag(HomeTestTags.CHARACTER_LEVEL),
                                )
                            }
                            Text(
                                text = stringResource(
                                    R.string.home_race_label,
                                    character.race.displayNameFor(character.gender),
                                    character.gender.displayName,
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.testTag(HomeTestTags.CHARACTER_RACE),
                            )
                            LinearProgressIndicator(
                                progress = { levelSnapshot.progressFraction },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.progression_xp_progress_label,
                                        levelSnapshot.xpIntoCurrentLevel,
                                        levelSnapshot.xpRequiredForNextLevel,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = stringResource(R.string.progression_total_xp_label, levelSnapshot.totalXp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.testTag(HomeTestTags.CHARACTER_XP),
                                )
                            }
                        }
                    }

                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.home_progression_card_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(
                                    R.string.home_progression_card_summary,
                                    uiState.completedQuestsCount,
                                    uiState.totalQuestsCount,
                                    uiState.unlockedAchievementsCount,
                                    uiState.totalAchievementsCount,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = onOpenProgression,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(HomeTestTags.OPEN_PROGRESSION_BUTTON),
                            ) {
                                Text(text = stringResource(R.string.home_progression_open_button))
                            }
                        }
                    }

                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.home_kingdoms_card_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.home_kingdoms_card_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = onOpenKingdoms,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(HomeTestTags.OPEN_KINGDOMS_BUTTON),
                            ) {
                                Text(text = stringResource(R.string.home_kingdoms_open_button))
                            }
                        }
                    }

                    val activeSession = uiState.activeSession
                    if (activeSession != null) {
                        val activeStatusLabel = when (activeSession.status) {
                            ActivityStatus.RECORDING -> stringResource(R.string.activity_status_recording)
                            ActivityStatus.PAUSED -> stringResource(R.string.activity_status_paused)
                            ActivityStatus.INTERRUPTED -> stringResource(R.string.activity_status_interrupted)
                            ActivityStatus.COMPLETED -> stringResource(R.string.activity_status_completed)
                        }
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.home_active_session_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = stringResource(
                                        R.string.home_active_session_body,
                                        activeSession.type.displayName,
                                        activeStatusLabel,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Button(
                                    onClick = onOpenActiveSession,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag(HomeTestTags.RESUME_ACTIVE_BUTTON),
                                ) {
                                    Text(text = stringResource(R.string.home_resume_active_button))
                                }
                            }
                        }
                    } else {
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.home_activity_section_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = stringResource(R.string.home_activity_section_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Button(
                                        onClick = { onStartActivity(ActivityType.RUNNING) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag(HomeTestTags.START_RUNNING_BUTTON),
                                    ) {
                                        Text(text = stringResource(R.string.home_start_running_button))
                                    }
                                    OutlinedButton(
                                        onClick = { onStartActivity(ActivityType.CYCLING) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag(HomeTestTags.START_CYCLING_BUTTON),
                                    ) {
                                        Text(text = stringResource(R.string.home_start_cycling_button))
                                    }
                                }
                            }
                        }
                    }

                    AccountSyncCard(
                        signedInEmail = uiState.signedInEmail,
                        isSyncing = uiState.isSyncing,
                        isDeletingAccount = uiState.isDeletingAccount,
                        pendingSyncCount = uiState.pendingSyncCount,
                        syncErrorMessage = uiState.syncErrorMessage,
                        accountActionError = uiState.accountActionError,
                        onOpenAuth = onOpenAuth,
                        onSyncNowClick = onSyncNowClick,
                        onSignOutClick = { showSignOutDialog = true },
                        onDeleteAccountClick = { showDeleteAccountDialog = true },
                        onOpenPrivacyPolicy = { showPrivacyPolicyDialog = true },
                    )

                    if (uiState.completedSessions.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.home_recent_activities_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            uiState.completedSessions.forEach { session ->
                                val syncLabel = when {
                                    uiState.signedInEmail == null && session.syncStatus != SyncStatus.SYNCED ->
                                        stringResource(R.string.sync_status_local_only)

                                    session.syncStatus == SyncStatus.SYNCED ->
                                        stringResource(R.string.sync_status_synced)

                                    session.syncStatus == SyncStatus.SYNCING ->
                                        stringResource(R.string.sync_status_syncing)

                                    session.syncStatus == SyncStatus.FAILED ->
                                        stringResource(R.string.sync_status_failed)

                                    else -> stringResource(R.string.sync_status_pending)
                                }
                                OutlinedCard(
                                    onClick = { onOpenSessionSummary(session.id) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag(HomeTestTags.completedSessionCard(session.id)),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = session.type.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = "${ActivityFormatters.formatDuration(session.activeDurationMillis)} • ${ActivityFormatters.formatDistanceKm(session.totalDistanceMeters)}",
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.home_recent_activity_tap_hint),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                text = syncLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (session.syncStatus == SyncStatus.FAILED) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedCard(
                        colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Image(
                                painter = painterResource(id = character.race.illustrationRes(character.gender)),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Black.copy(alpha = 0.55f),
                                                Color.Black.copy(alpha = 0.78f),
                                            ),
                                        ),
                                    ),
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.home_lore_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                )
                                Text(
                                    text = character.race.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.92f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountSyncCard(
    signedInEmail: String?,
    isSyncing: Boolean,
    isDeletingAccount: Boolean,
    pendingSyncCount: Int,
    syncErrorMessage: String?,
    accountActionError: String?,
    onOpenAuth: () -> Unit,
    onSyncNowClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
) {
    val isBusy = isSyncing || isDeletingAccount
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.home_account_card_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (signedInEmail == null) {
                Text(
                    text = stringResource(R.string.home_account_offline_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = onOpenAuth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(HomeTestTags.ACCOUNT_SIGN_IN_BUTTON),
                ) {
                    Text(text = stringResource(R.string.home_account_sign_in_button))
                }
            } else {
                Text(
                    text = stringResource(R.string.home_account_signed_in_as, signedInEmail),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = when {
                        isDeletingAccount -> stringResource(R.string.home_deleting_account_label)
                        isSyncing -> stringResource(R.string.sync_status_syncing)
                        pendingSyncCount > 0 -> stringResource(R.string.home_account_pending_count, pendingSyncCount)
                        else -> stringResource(R.string.home_account_all_synced)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                (accountActionError ?: syncErrorMessage)?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = onSyncNowClick,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(HomeTestTags.SYNC_NOW_BUTTON),
                    ) {
                        Text(text = stringResource(R.string.sync_retry_button))
                    }
                    OutlinedButton(
                        onClick = onSignOutClick,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = stringResource(R.string.home_account_sign_out_button))
                    }
                }
                TextButton(
                    onClick = onDeleteAccountClick,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(HomeTestTags.DELETE_ACCOUNT_BUTTON),
                ) {
                    Text(
                        text = stringResource(R.string.home_delete_account_button),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            TextButton(
                onClick = onOpenPrivacyPolicy,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(HomeTestTags.PRIVACY_POLICY_BUTTON),
            ) {
                Text(text = stringResource(R.string.privacy_policy_button))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    OneTheme {
        HomeScreen(
            uiState = HomeUiState.Loaded(
                character = Character(
                    name = "Thorin",
                    race = Race.ANAO,
                ),
            ),
        )
    }
}
