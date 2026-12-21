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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.one.app.domain.kingdom.KingdomLeaderboardEntry
import com.one.app.domain.kingdom.KingdomRepository
import com.one.app.ui.activity.ActivityFormatters
import com.one.app.ui.summary.FullScreenRouteMapDialog
import com.one.app.ui.summary.RouteMapView
import com.one.app.ui.summary.isNetworkAvailable

object KingdomDetailTestTags {
    const val HEADER_NAME = "kingdom_detail_name"
    const val LEADERBOARD_TITLE = "kingdom_detail_leaderboard_title"
    const val DELETE_BUTTON = "kingdom_detail_delete_button"

    fun leaderboardRow(rank: Int): String = "kingdom_leaderboard_rank_$rank"
}

@Composable
fun KingdomDetailRoute(
    kingdomId: String,
    kingdomRepository: KingdomRepository,
    onBack: () -> Unit,
    isOnlineOverride: Boolean? = null,
    modifier: Modifier = Modifier,
    viewModel: KingdomDetailViewModel = viewModel(
        factory = KingdomDetailViewModel.factory(
            kingdomId = kingdomId,
            kingdomRepository = kingdomRepository,
        ),
    ),
) {
    val context = LocalContext.current
    val isOnline = isOnlineOverride ?: remember(context) { isNetworkAvailable(context) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    KingdomDetailScreen(
        uiState = uiState,
        isOnline = isOnline,
        onRefresh = viewModel::refresh,
        onConfirmDelete = { viewModel.deleteKingdom(onBack) },
        onBack = onBack,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KingdomDetailScreen(
    uiState: KingdomDetailUiState,
    isOnline: Boolean,
    onRefresh: () -> Unit,
    onConfirmDelete: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showFullScreenMap by rememberSaveable { mutableStateOf(false) }

    val detail = uiState.detail
    val route = remember(detail) { detail?.toActivityRoute() }

    if (showFullScreenMap && route != null && !route.isEmpty) {
        FullScreenRouteMapDialog(
            route = route,
            isOnline = isOnline,
            onDismiss = { showFullScreenMap = false },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(text = stringResource(R.string.kingdom_delete_dialog_title)) },
            text = { Text(text = stringResource(R.string.kingdom_delete_dialog_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onConfirmDelete()
                    },
                ) {
                    Text(text = stringResource(R.string.kingdom_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(text = stringResource(R.string.activity_finish_dialog_cancel))
                }
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = detail?.kingdom?.name ?: stringResource(R.string.kingdoms_screen_title)) },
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
            uiState.isLoading && detail == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            detail == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = uiState.errorMessage ?: stringResource(R.string.kingdom_not_found),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Button(onClick = onRefresh) {
                        Text(text = stringResource(R.string.kingdoms_refresh_button))
                    }
                }
            }

            else -> {
                val kingdom = detail.kingdom
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = kingdom.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.testTag(KingdomDetailTestTags.HEADER_NAME),
                                )
                                if (kingdom.description.isNotBlank()) {
                                    Text(
                                        text = kingdom.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                                Text(
                                    text = "${kingdom.activityType.displayName} • ${ActivityFormatters.formatDistanceKm(kingdom.distanceMeters)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                val masterLabel = if (kingdom.masterCharacterName != null && kingdom.masterBestTimeMillis != null) {
                                    val raceLabel = kingdom.masterRace?.displayNameFor(kingdom.masterGender)?.let { " ($it)" }.orEmpty()
                                    stringResource(
                                        R.string.kingdom_master_summary,
                                        "${kingdom.masterCharacterName}$raceLabel",
                                        ActivityFormatters.formatDuration(kingdom.masterBestTimeMillis),
                                    )
                                } else {
                                    stringResource(R.string.kingdom_no_master_yet)
                                }
                                Text(
                                    text = masterLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = stringResource(R.string.kingdom_detail_reward_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }

                    if (route != null) {
                        item {
                            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.kingdom_route_section_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    RouteMapView(
                                        route = route,
                                        isOnline = isOnline,
                                        onExpandClick = if (!route.isEmpty) {
                                            { showFullScreenMap = true }
                                        } else {
                                            null
                                        },
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = stringResource(R.string.kingdom_leaderboard_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag(KingdomDetailTestTags.LEADERBOARD_TITLE),
                        )
                    }

                    if (detail.leaderboard.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.kingdom_leaderboard_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        items(detail.leaderboard, key = { it.rank }) { entry ->
                            LeaderboardEntryCard(entry = entry)
                        }
                    }

                    uiState.errorMessage?.let { error ->
                        item {
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }

                    if (kingdom.isCreator) {
                        item {
                            TextButton(
                                onClick = { showDeleteDialog = true },
                                enabled = !uiState.isDeleting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(KingdomDetailTestTags.DELETE_BUTTON),
                            ) {
                                Text(
                                    text = stringResource(R.string.kingdom_delete_button),
                                    color = MaterialTheme.colorScheme.error,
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
private fun LeaderboardEntryCard(entry: KingdomLeaderboardEntry) {
    val containerColor = when {
        entry.isMaster -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
        entry.isCurrentUser -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.surface
    }
    OutlinedCard(
        colors = CardDefaults.outlinedCardColors(containerColor = containerColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(KingdomDetailTestTags.leaderboardRow(entry.rank)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val displayName = buildString {
                    append("#${entry.rank} ")
                    append(entry.characterName)
                    if (entry.isMaster) append(" • Mestre")
                    if (entry.isCurrentUser) append(" (Você)")
                }
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (entry.isMaster || entry.isCurrentUser) FontWeight.Bold else FontWeight.SemiBold,
                )
                Text(
                    text = "${entry.race.displayNameFor(entry.gender)} • ${ActivityFormatters.formatSpeedKmh(entry.averageSpeedMps)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = ActivityFormatters.formatDuration(entry.bestTimeMillis),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (entry.isMaster) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
