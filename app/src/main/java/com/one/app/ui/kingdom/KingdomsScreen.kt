package com.one.app.ui.kingdom

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import com.one.app.domain.kingdom.KingdomSummary
import com.one.app.sync.SyncOrchestrator
import com.one.app.ui.activity.ActivityFormatters

object KingdomsTestTags {
    const val LIST = "kingdoms_list"
    const val CREATE_BUTTON = "kingdoms_create_button"
    const val DOMINION_BANNER = "kingdoms_dominion_banner"
    const val EMPTY_STATE = "kingdoms_empty_state"

    fun kingdomCard(id: String): String = "kingdom_card_$id"
}

@Composable
fun KingdomsRoute(
    kingdomRepository: KingdomRepository,
    activityRepository: ActivityRepository,
    syncOrchestrator: SyncOrchestrator?,
    onOpenKingdomDetail: (String) -> Unit,
    onOpenAuth: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: KingdomsViewModel = viewModel(
        factory = KingdomsViewModel.factory(
            kingdomRepository = kingdomRepository,
            activityRepository = activityRepository,
            syncOrchestrator = syncOrchestrator,
        ),
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    KingdomsScreen(
        uiState = uiState,
        onFilterSelected = viewModel::onFilterSelected,
        onRefresh = viewModel::refresh,
        onCreateKingdom = { clientId, name, desc, onDone ->
            viewModel.createKingdom(clientId, name, desc) { createdId ->
                onDone()
                onOpenKingdomDetail(createdId)
            }
        },
        onClearCreateError = viewModel::clearCreateError,
        onOpenKingdomDetail = onOpenKingdomDetail,
        onOpenAuth = onOpenAuth,
        onBack = onBack,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KingdomsScreen(
    uiState: KingdomsUiState,
    onFilterSelected: (ActivityType?) -> Unit,
    onRefresh: () -> Unit,
    onCreateKingdom: (sourceClientId: String, name: String, description: String, onSuccessClose: () -> Unit) -> Unit,
    onClearCreateError: () -> Unit,
    onOpenKingdomDetail: (String) -> Unit,
    onOpenAuth: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }

    if (showCreateDialog) {
        CreateKingdomDialog(
            eligibleActivities = uiState.eligibleActivities,
            isSubmitting = uiState.isCreating,
            errorMessage = uiState.createErrorMessage,
            onDismiss = {
                showCreateDialog = false
                onClearCreateError()
            },
            onConfirm = { clientId, name, description ->
                onCreateKingdom(clientId, name, description) {
                    showCreateDialog = false
                }
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.kingdoms_screen_title)) },
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text(text = stringResource(R.string.auth_back_button))
                    }
                },
                actions = {
                    TextButton(onClick = onRefresh, enabled = !uiState.isLoading) {
                        Text(text = stringResource(R.string.kingdoms_refresh_button))
                    }
                },
            )
        },
    ) { innerPadding ->
        when {
            uiState.isNotAuthenticated -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.kingdoms_auth_required),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Button(onClick = onOpenAuth) {
                        Text(text = stringResource(R.string.home_account_sign_in_button))
                    }
                }
            }

            uiState.isLoading && uiState.overview == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            else -> {
                val overview = uiState.overview
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .testTag(KingdomsTestTags.LIST),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (overview != null) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(KingdomsTestTags.DOMINION_BANNER),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.kingdoms_dominion_title,
                                            overview.dominatedKingdomCount,
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.kingdoms_dominion_rule,
                                            overview.weeklyDominionXpPerKingdom,
                                            overview.weeklyDominionMaxKingdoms,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    if (overview.newlyAwardedTributeXp > 0) {
                                        Text(
                                            text = stringResource(
                                                R.string.kingdoms_tribute_awarded_banner,
                                                overview.newlyAwardedTributeXp,
                                            ),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                onClearCreateError()
                                showCreateDialog = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(KingdomsTestTags.CREATE_BUTTON),
                        ) {
                            Text(text = stringResource(R.string.kingdoms_create_button))
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = uiState.selectedFilter == null,
                                onClick = { onFilterSelected(null) },
                                label = { Text(text = stringResource(R.string.kingdoms_filter_all)) },
                            )
                            FilterChip(
                                selected = uiState.selectedFilter == ActivityType.RUNNING,
                                onClick = { onFilterSelected(ActivityType.RUNNING) },
                                label = { Text(text = ActivityType.RUNNING.displayName) },
                            )
                            FilterChip(
                                selected = uiState.selectedFilter == ActivityType.CYCLING,
                                onClick = { onFilterSelected(ActivityType.CYCLING) },
                                label = { Text(text = ActivityType.CYCLING.displayName) },
                            )
                        }
                    }

                    uiState.errorMessage?.let { error ->
                        item {
                            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = error,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                    OutlinedButton(onClick = onRefresh) {
                                        Text(text = stringResource(R.string.kingdoms_refresh_button))
                                    }
                                }
                            }
                        }
                    }

                    val kingdoms = overview?.kingdoms.orEmpty()
                    if (kingdoms.isEmpty() && uiState.errorMessage == null) {
                        item {
                            OutlinedCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(KingdomsTestTags.EMPTY_STATE),
                            ) {
                                Text(
                                    text = stringResource(R.string.kingdoms_empty_state),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                    } else {
                        items(kingdoms, key = { it.id }) { kingdom ->
                            KingdomSummaryCard(
                                kingdom = kingdom,
                                onClick = { onOpenKingdomDetail(kingdom.id) },
                            )
                        }
                    }

                    val tributes = overview?.weeklyTributes.orEmpty()
                    if (tributes.isNotEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.kingdoms_tributes_history_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        items(tributes, key = { "${it.kingdomId}_${it.weekStartIso}" }) { tribute ->
                            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tribute.kingdomName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = stringResource(R.string.kingdoms_tribute_week_label, tribute.weekStartIso),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.progression_reward_xp, tribute.xpAwarded),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KingdomSummaryCard(
    kingdom: KingdomSummary,
    onClick: () -> Unit,
) {
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(KingdomsTestTags.kingdomCard(kingdom.id)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = kingdom.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (kingdom.isCurrentUserMaster) {
                    Text(
                        text = stringResource(R.string.kingdom_master_you_badge),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(
                text = "${kingdom.activityType.displayName} • ${ActivityFormatters.formatDistanceKm(kingdom.distanceMeters)} • ${stringResource(R.string.kingdom_participants_count, kingdom.participantCount)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val masterText = if (kingdom.masterCharacterName != null && kingdom.masterBestTimeMillis != null) {
                val raceSuffix = kingdom.masterRace?.displayNameFor(kingdom.masterGender)?.let { " ($it)" }.orEmpty()
                stringResource(
                    R.string.kingdom_master_summary,
                    "${kingdom.masterCharacterName}$raceSuffix",
                    ActivityFormatters.formatDuration(kingdom.masterBestTimeMillis),
                )
            } else {
                stringResource(R.string.kingdom_no_master_yet)
            }
            Text(
                text = masterText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            if (kingdom.currentUserRank != null && kingdom.currentUserBestTimeMillis != null) {
                Text(
                    text = stringResource(
                        R.string.kingdom_your_rank_summary,
                        kingdom.currentUserRank,
                        ActivityFormatters.formatDuration(kingdom.currentUserBestTimeMillis),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}
