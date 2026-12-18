package com.one.app.ui.progression

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.one.app.R
import com.one.app.domain.progression.AchievementProgress
import com.one.app.domain.progression.ProgressionRepository
import com.one.app.domain.progression.QuestProgress

object ProgressionTestTags {
    const val LEVEL_HEADER = "progression_level_header"
    const val QUESTS_SECTION = "progression_quests_section"
    const val ACHIEVEMENTS_SECTION = "progression_achievements_section"
    const val BACK_BUTTON = "progression_back_button"

    fun questCard(code: String): String = "progression_quest_$code"
    fun achievementCard(code: String): String = "progression_achievement_$code"
}

@Composable
fun ProgressionRoute(
    progressionRepository: ProgressionRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProgressionViewModel = viewModel(
        factory = ProgressionViewModel.factory(progressionRepository),
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ProgressionScreen(
        uiState = uiState,
        onBackClick = onBack,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressionScreen(
    uiState: ProgressionUiState,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = uiState.levelSnapshot

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.progression_screen_title)) },
            )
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
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ProgressionTestTags.LEVEL_HEADER),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.progression_level_label, snapshot.level),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = stringResource(R.string.progression_total_xp_label, snapshot.totalXp),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { snapshot.progressFraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(
                            R.string.progression_xp_progress_label,
                            snapshot.xpIntoCurrentLevel,
                            snapshot.xpRequiredForNextLevel,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            if (uiState.quests.isEmpty() && uiState.achievements.isEmpty()) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.progression_empty_sync_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }

            if (uiState.quests.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(ProgressionTestTags.QUESTS_SECTION),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.progression_quests_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    uiState.quests.forEach { quest ->
                        QuestCard(quest = quest)
                    }
                }
            }

            if (uiState.achievements.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(ProgressionTestTags.ACHIEVEMENTS_SECTION),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.progression_achievements_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    uiState.achievements.forEach { achievement ->
                        AchievementCard(achievement = achievement)
                    }
                }
            }

            Button(
                onClick = onBackClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ProgressionTestTags.BACK_BUTTON),
            ) {
                Text(text = stringResource(R.string.activity_back_home_button))
            }
        }
    }
}

@Composable
private fun QuestCard(quest: QuestProgress) {
    val fraction = if (quest.targetValue > 0) {
        (quest.progressValue.toFloat() / quest.targetValue.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ProgressionTestTags.questCard(quest.code)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = quest.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (quest.isCompleted) {
                        stringResource(R.string.progression_quest_completed)
                    } else {
                        stringResource(R.string.progression_reward_xp, quest.rewardXp)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = quest.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "${quest.progressValue} / ${quest.targetValue} ${quest.unitLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AchievementCard(achievement: AchievementProgress) {
    val containerColor = if (achievement.isUnlocked) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ProgressionTestTags.achievementCard(achievement.code)),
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
                    text = achievement.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${
                        stringResource(
                            if (achievement.isUnlocked) {
                                R.string.progression_achievement_unlocked
                            } else {
                                R.string.progression_achievement_locked
                            },
                        )
                    } • ${stringResource(R.string.progression_reward_xp, achievement.rewardXp)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (achievement.isUnlocked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Text(
                text = achievement.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
