package com.one.app.ui.avatar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.one.app.R
import com.one.app.domain.CharacterRepository
import com.one.app.domain.avatar.AvatarCosmeticItem
import com.one.app.domain.avatar.AvatarRepository
import com.one.app.domain.avatar.CosmeticSlot

object AvatarCustomizationTestTags {
    const val FREE_TEST_BANNER = "avatar_free_test_banner"
    const val RESET_BUTTON = "avatar_reset_button"
    const val STATUS_MESSAGE = "avatar_status_message"

    fun slotTab(slot: CosmeticSlot): String = "avatar_slot_${slot.storageKey}"
    fun itemCard(code: String): String = "avatar_item_$code"
}

@Composable
fun AvatarCustomizationRoute(
    characterRepository: CharacterRepository,
    avatarRepository: AvatarRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AvatarCustomizationViewModel = viewModel(
        factory = AvatarCustomizationViewModel.factory(
            characterRepository = characterRepository,
            avatarRepository = avatarRepository,
        ),
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AvatarCustomizationScreen(
        uiState = uiState,
        onSelectSlot = viewModel::onSelectSlot,
        onEquipCosmetic = viewModel::onEquipCosmetic,
        onResetDefaults = viewModel::onResetDefaults,
        onBack = onBack,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AvatarCustomizationScreen(
    uiState: AvatarCustomizationUiState,
    onSelectSlot: (CosmeticSlot) -> Unit,
    onEquipCosmetic: (AvatarCosmeticItem) -> Unit,
    onResetDefaults: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.avatar_screen_title)) },
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text(text = stringResource(R.string.auth_back_button))
                    }
                },
                actions = {
                    TextButton(
                        onClick = onResetDefaults,
                        enabled = !uiState.isSaving,
                        modifier = Modifier.testTag(AvatarCustomizationTestTags.RESET_BUTTON),
                    ) {
                        Text(text = stringResource(R.string.avatar_reset_button))
                    }
                },
            )
        },
    ) { innerPadding ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            uiState.character == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = stringResource(R.string.home_missing_character))
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Preview em tempo real do Avatar Anime + Road Bike
                    RoadBikeAvatarCard(
                        character = uiState.character,
                        loadout = uiState.loadout,
                    )

                    if (uiState.freeTestMode) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(AvatarCustomizationTestTags.FREE_TEST_BANNER),
                        ) {
                            Text(
                                text = stringResource(R.string.avatar_free_test_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    uiState.errorMessage?.let { error ->
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    uiState.statusMessage?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag(AvatarCustomizationTestTags.STATUS_MESSAGE),
                        )
                    }

                    // Seletor horizontal de categorias cosméticas
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CosmeticSlot.entries.forEach { slot ->
                            FilterChip(
                                selected = uiState.selectedSlot == slot,
                                onClick = { onSelectSlot(slot) },
                                label = { Text(text = slot.displayName) },
                                modifier = Modifier.testTag(AvatarCustomizationTestTags.slotTab(slot)),
                            )
                        }
                    }

                    val equippedCode = uiState.loadout.equippedCodeFor(uiState.selectedSlot)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        uiState.itemsForSelectedSlot.forEach { item ->
                            CosmeticOptionCard(
                                item = item,
                                isEquipped = item.code == equippedCode,
                                onClick = { onEquipCosmetic(item) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CosmeticOptionCard(
    item: AvatarCosmeticItem,
    isEquipped: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = if (isEquipped) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    OutlinedCard(
        onClick = onClick,
        enabled = item.isUnlocked,
        border = BorderStroke(if (isEquipped) 2.dp else 1.dp, borderColor),
        colors = CardDefaults.outlinedCardColors(
            containerColor = if (isEquipped) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(AvatarCustomizationTestTags.itemCard(item.code)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CosmeticItemPreviewThumb(item = item)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = rarityBadgeColor(item.rarity).copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = item.rarity.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = rarityBadgeColor(item.rarity),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }

                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = when {
                        isEquipped -> stringResource(R.string.avatar_item_equipped_badge)
                        item.isUnlocked -> stringResource(R.string.avatar_item_tap_to_equip)
                        else -> stringResource(R.string.progression_achievement_locked)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isEquipped) FontWeight.Bold else FontWeight.Medium,
                    color = if (isEquipped) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun CosmeticItemPreviewThumb(item: AvatarCosmeticItem) {
    when (item.slot) {
        CosmeticSlot.ROAD_BIKE -> {
            Image(
                painter = painterResource(id = roadBikeDrawableRes(item.code)),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(104.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp)),
            )
        }

        CosmeticSlot.HELMET -> {
            val style = helmetVisualStyle(item.code)
            val helmetRes = helmetPaperDollResOrNull(item.code)
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1A202B))
                    .border(1.5.dp, style.accentColor, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (helmetRes != null) {
                    Image(
                        painter = painterResource(id = helmetRes),
                        contentDescription = item.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    HelmetEmblemIcon(
                        style = style,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }

        CosmeticSlot.JERSEY -> {
            val style = jerseyVisualStyle(item.code)
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(style.primaryColor.copy(alpha = 0.25f), Color(0xFF1A202B)),
                        ),
                    )
                    .border(1.5.dp, style.accentColor, RoundedCornerShape(12.dp))
                    .padding(3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = cloakPaperDollRes(item.code)),
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        CosmeticSlot.AURA -> {
            val brush = when (auraVisualType(item.code)) {
                AuraVisualType.FRIEREN_PETALS -> Brush.radialGradient(listOf(Color(0xFF9AD0FF), Color(0xFF1F3B5C)))
                AuraVisualType.FORGE_EMBERS -> Brush.radialGradient(listOf(Color(0xFFFFC15E), Color(0xFF57221B)))
                AuraVisualType.CELESTIAL_MANA -> Brush.radialGradient(listOf(Color(0xFF7BE8FF), Color(0xFF173A5E)))
                AuraVisualType.STARDUST_GOLD -> Brush.radialGradient(listOf(Color(0xFFFFEB99), Color(0xFF2B2547)))
                AuraVisualType.NONE -> Brush.radialGradient(listOf(Color(0xFFDDE7F0), Color(0xFF8FA3B3)))
            }
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(brush),
            )
        }

        CosmeticSlot.FRAME -> {
            val style = frameVisualStyle(item.code)
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(3.dp, style.borderColor, RoundedCornerShape(12.dp))
                    .padding(5.dp)
                    .border(1.5.dp, style.innerAccentColor, RoundedCornerShape(7.dp)),
            )
        }

        CosmeticSlot.TITLE -> {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(rarityBadgeColor(item.rarity).copy(alpha = 0.16f))
                    .border(1.dp, rarityBadgeColor(item.rarity).copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "«»",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = rarityBadgeColor(item.rarity),
                )
            }
        }
    }
}
