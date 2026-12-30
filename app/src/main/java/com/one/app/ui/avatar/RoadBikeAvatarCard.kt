package com.one.app.ui.avatar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.one.app.R
import com.one.app.domain.Character
import com.one.app.domain.avatar.AvatarCatalogDefaults
import com.one.app.domain.avatar.AvatarLoadout

object AvatarCardTestTags {
    const val CARD_ROOT = "avatar_showcase_card"
    const val CANVAS_STAGE = "avatar_canvas_stage"
    const val TITLE_TEXT = "avatar_equipped_title"
    const val BIKE_NAME = "avatar_equipped_bike_name"
    const val HELMET_BADGE = "avatar_equipped_helmet_badge"
    const val JERSEY_BADGE = "avatar_equipped_jersey_badge"
    const val CUSTOMIZE_BUTTON = "avatar_customize_button"
}

/**
 * Cartão completo do Avatar estilo anime (Frieren) + Road Bike equipada + camadas cosméticas visíveis.
 * 100% estético — usado tanto na Home quanto no preview em tempo real da tela de personalização.
 */
@Composable
fun RoadBikeAvatarCard(
    character: Character,
    loadout: AvatarLoadout,
    modifier: Modifier = Modifier,
    levelLabel: String? = null,
    characterNameTag: String? = null,
    characterRaceTag: String? = null,
    characterLevelTag: String? = null,
    onCustomizeClick: (() -> Unit)? = null,
) {
    val frameStyle = frameVisualStyle(loadout.frameCode)
    val jerseyStyle = jerseyVisualStyle(loadout.jerseyCode)
    val helmetStyle = helmetVisualStyle(loadout.helmetCode)

    val bikeItem = AvatarCatalogDefaults.findByCode(loadout.roadBikeCode)
    val helmetItem = AvatarCatalogDefaults.findByCode(loadout.helmetCode)
    val jerseyItem = AvatarCatalogDefaults.findByCode(loadout.jerseyCode)
    val titleItem = AvatarCatalogDefaults.findByCode(loadout.titleCode)

    val cardShape = RoundedCornerShape(20.dp)

    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
        border = BorderStroke(if (frameStyle.doubleStroke) 2.5.dp else 1.5.dp, frameStyle.borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag(AvatarCardTestTags.CARD_ROOT),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 1. Avatar Paper-Doll anime em camadas PNG transparentes (personagem + manto + capacete + road bike + aura)
                val heroContentDescription = stringResource(
                    R.string.avatar_hero_content_description,
                    character.name,
                    character.race.displayNameFor(character.gender),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 2f)
                        .semantics { contentDescription = heroContentDescription },
                ) {
                    PaperDollAvatarView(
                        character = character,
                        loadout = loadout,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag(AvatarCardTestTags.CANVAS_STAGE),
                    )

                    // Gradiente sutil apenas na base para legibilidade do nome e título
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.14f),
                                    0.58f to Color.Transparent,
                                    0.80f to jerseyStyle.primaryColor.copy(alpha = 0.25f),
                                    1.0f to Color(0xFF0E131B).copy(alpha = 0.82f),
                                ),
                            ),
                    )

                    // Detalhe de cantoneiras da Moldura
                    AvatarFrameCornersOverlay(
                        style = frameStyle,
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Barra superior: emblema do Capacete equipado + selo de Nível
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xCC121720),
                            border = BorderStroke(1.dp, helmetStyle.accentColor.copy(alpha = 0.75f)),
                            modifier = Modifier.testTag(AvatarCardTestTags.HELMET_BADGE),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                HelmetEmblemIcon(
                                    style = helmetStyle,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = helmetItem?.name ?: "Aero Marfim",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFF8F4EC),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (!levelLabel.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = jerseyStyle.primaryColor.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, jerseyStyle.accentColor),
                            ) {
                                Text(
                                    text = levelLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = jerseyStyle.trimColor,
                                    modifier = Modifier
                                        .padding(horizontal = 11.dp, vertical = 5.dp)
                                        .then(
                                            if (characterLevelTag != null) Modifier.testTag(characterLevelTag) else Modifier,
                                        ),
                                )
                            }
                        }
                    }

                    // Identidade do personagem no rodapé da arte
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "« ${titleItem?.name ?: "Ciclista Errante"} »",
                            style = MaterialTheme.typography.labelMedium,
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.SemiBold,
                            color = jerseyStyle.accentColor,
                            modifier = Modifier.testTag(AvatarCardTestTags.TITLE_TEXT),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Text(
                                text = character.name,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .then(
                                        if (characterNameTag != null) Modifier.testTag(characterNameTag) else Modifier,
                                    ),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    R.string.home_race_label,
                                    character.race.displayNameFor(character.gender),
                                    character.gender.displayName,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFE7E2D8),
                                modifier = if (characterRaceTag != null) {
                                    Modifier.testTag(characterRaceTag)
                                } else {
                                    Modifier
                                },
                            )
                        }
                    }
                }

                // Faixa estilizada do Uniforme & Manto equipado
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    jerseyStyle.primaryColor,
                                    jerseyStyle.accentColor,
                                    jerseyStyle.primaryColor,
                                ),
                            ),
                        ),
                )

                // 2. Vitrine da Road Bike equipada + Uniforme + Botão de Personalizar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(136.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = 1.dp,
                                    color = frameStyle.borderColor.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(12.dp),
                                ),
                        ) {
                            Image(
                                painter = painterResource(id = roadBikeDrawableRes(loadout.roadBikeCode)),
                                contentDescription = bikeItem?.name ?: "Road Bike",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.avatar_equipped_bike_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = bikeItem?.name ?: "Alvorada de Marfim",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag(AvatarCardTestTags.BIKE_NAME),
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.testTag(AvatarCardTestTags.JERSEY_BADGE),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(jerseyStyle.primaryColor)
                                        .border(1.dp, jerseyStyle.accentColor, CircleShape),
                                )
                                Text(
                                    text = jerseyItem?.name ?: "Manto Turquesa",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (onCustomizeClick != null) {
                        OutlinedButton(
                            onClick = onCustomizeClick,
                            border = BorderStroke(1.dp, jerseyStyle.primaryColor.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(AvatarCardTestTags.CUSTOMIZE_BUTTON),
                        ) {
                            Text(text = stringResource(R.string.home_customize_avatar_button))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HelmetEmblemIcon(
    style: HelmetVisualStyle,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (style.shape) {
            HelmetShapeStyle.ELVEN_CIRCLET -> {
                drawArc(
                    color = style.primaryColor,
                    startAngle = 190f,
                    sweepAngle = 160f,
                    useCenter = false,
                    topLeft = Offset(w * 0.1f, h * 0.25f),
                    size = Size(w * 0.8f, h * 0.65f),
                    style = Stroke(width = w * 0.14f, cap = StrokeCap.Round),
                )
                drawCircle(
                    color = style.accentColor,
                    radius = w * 0.14f,
                    center = Offset(w * 0.5f, h * 0.34f),
                )
            }

            HelmetShapeStyle.WINGED_CROWN -> {
                val crown = Path().apply {
                    moveTo(w * 0.12f, h * 0.78f)
                    lineTo(w * 0.18f, h * 0.32f)
                    lineTo(w * 0.42f, h * 0.52f)
                    lineTo(w * 0.50f, h * 0.18f)
                    lineTo(w * 0.58f, h * 0.52f)
                    lineTo(w * 0.82f, h * 0.32f)
                    lineTo(w * 0.88f, h * 0.78f)
                    close()
                }
                drawPath(crown, color = style.primaryColor)
                drawPath(crown, color = style.accentColor, style = Stroke(width = w * 0.08f))
            }

            else -> {
                // Capacete aero road-bike estilizado
                val dome = Path().apply {
                    moveTo(w * 0.10f, h * 0.68f)
                    quadraticTo(w * 0.22f, h * 0.18f, w * 0.62f, h * 0.24f)
                    quadraticTo(w * 0.90f, h * 0.30f, w * 0.92f, h * 0.66f)
                    lineTo(w * 0.16f, h * 0.74f)
                    close()
                }
                drawPath(dome, color = style.primaryColor)
                drawPath(dome, color = style.accentColor, style = Stroke(width = w * 0.08f))
                drawLine(
                    color = style.accentColor,
                    start = Offset(w * 0.30f, h * 0.52f),
                    end = Offset(w * 0.72f, h * 0.46f),
                    strokeWidth = w * 0.09f,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun AvatarFrameCornersOverlay(
    style: FrameVisualStyle,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val inset = 8.dp.toPx()
        val arm = 18.dp.toPx()
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)

        if (style.doubleStroke) {
            drawRoundRect(
                color = style.innerAccentColor.copy(alpha = 0.55f),
                topLeft = Offset(inset * 0.6f, inset * 0.6f),
                size = Size(size.width - inset * 1.2f, size.height - inset * 1.2f),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                style = Stroke(width = 1.dp.toPx()),
            )
        }

        // Cantoneiras ornamentais nos 4 cantos
        val corners = listOf(
            Offset(inset, inset) to Pair(Offset(inset + arm, inset), Offset(inset, inset + arm)),
            Offset(size.width - inset, inset) to Pair(Offset(size.width - inset - arm, inset), Offset(size.width - inset, inset + arm)),
            Offset(inset, size.height - inset) to Pair(Offset(inset + arm, size.height - inset), Offset(inset, size.height - inset - arm)),
            Offset(size.width - inset, size.height - inset) to Pair(Offset(size.width - inset - arm, size.height - inset), Offset(size.width - inset, size.height - inset - arm)),
        )
        corners.forEach { (origin, ends) ->
            drawLine(style.cornerColor.copy(alpha = 0.85f), origin, ends.first, strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(style.cornerColor.copy(alpha = 0.85f), origin, ends.second, strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
    }
}
