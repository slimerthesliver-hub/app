package com.one.app.ui.avatar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.one.app.R
import com.one.app.domain.Character
import com.one.app.domain.CharacterGender
import com.one.app.domain.Race
import com.one.app.domain.avatar.AvatarLoadout
import java.util.Collections
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Métricas anatômicas calibradas individualmente para cada uma das 8 combinações (Raça × Gênero),
 * garantindo encaixe proporcional de capacete, gola do manto e escala realista em relação à Road Bike.
 */
internal data class PaperDollCharacterMetrics(
    val aspectRatio: Float,
    val heightFrac: Float,
    val faceCenterXFrac: Float,
    val helmetWidthFracOfStageH: Float,
    val helmetTopOffsetFrac: Float,
    val shoulderYFrac: Float,
    val jerseyYStartFrac: Float = 0.165f,
    val jerseyYEndFrac: Float = 0.470f,
    val isOrcGreenSkin: Boolean = false,
)

internal fun paperDollMetricsFor(race: Race, gender: CharacterGender): PaperDollCharacterMetrics = when (race) {
    Race.ANAO -> when (gender) {
        CharacterGender.MASCULINO -> PaperDollCharacterMetrics(
            aspectRatio = 0.395f,
            heightFrac = 0.68f,
            faceCenterXFrac = 0.495f,
            helmetWidthFracOfStageH = 0.140f,
            helmetTopOffsetFrac = -0.015f,
            shoulderYFrac = 0.215f,
            jerseyYStartFrac = 0.220f,
            jerseyYEndFrac = 0.520f,
        )

        CharacterGender.FEMININO -> PaperDollCharacterMetrics(
            aspectRatio = 0.363f,
            heightFrac = 0.66f,
            faceCenterXFrac = 0.457f,
            helmetWidthFracOfStageH = 0.138f,
            helmetTopOffsetFrac = -0.014f,
            shoulderYFrac = 0.215f,
            jerseyYStartFrac = 0.215f,
            jerseyYEndFrac = 0.510f,
        )
    }

    Race.ELFO -> when (gender) {
        CharacterGender.MASCULINO -> PaperDollCharacterMetrics(
            aspectRatio = 0.279f,
            heightFrac = 0.75f,
            faceCenterXFrac = 0.493f,
            helmetWidthFracOfStageH = 0.136f,
            helmetTopOffsetFrac = -0.018f,
            shoulderYFrac = 0.165f,
        )

        CharacterGender.FEMININO -> PaperDollCharacterMetrics(
            aspectRatio = 0.302f,
            heightFrac = 0.73f,
            faceCenterXFrac = 0.448f,
            helmetWidthFracOfStageH = 0.134f,
            helmetTopOffsetFrac = -0.018f,
            shoulderYFrac = 0.168f,
        )
    }

    Race.ORC -> when (gender) {
        CharacterGender.MASCULINO -> PaperDollCharacterMetrics(
            aspectRatio = 0.358f,
            heightFrac = 0.78f,
            faceCenterXFrac = 0.434f,
            helmetWidthFracOfStageH = 0.132f,
            helmetTopOffsetFrac = -0.020f,
            shoulderYFrac = 0.168f,
            isOrcGreenSkin = true,
        )

        CharacterGender.FEMININO -> PaperDollCharacterMetrics(
            aspectRatio = 0.282f,
            heightFrac = 0.76f,
            faceCenterXFrac = 0.460f,
            helmetWidthFracOfStageH = 0.134f,
            helmetTopOffsetFrac = -0.014f,
            shoulderYFrac = 0.172f,
            isOrcGreenSkin = true,
        )
    }

    Race.HUMANO -> when (gender) {
        CharacterGender.MASCULINO -> PaperDollCharacterMetrics(
            aspectRatio = 0.294f,
            heightFrac = 0.75f,
            faceCenterXFrac = 0.498f,
            helmetWidthFracOfStageH = 0.134f,
            helmetTopOffsetFrac = -0.018f,
            shoulderYFrac = 0.165f,
        )

        CharacterGender.FEMININO -> PaperDollCharacterMetrics(
            aspectRatio = 0.302f,
            heightFrac = 0.73f,
            faceCenterXFrac = 0.448f,
            helmetWidthFracOfStageH = 0.134f,
            helmetTopOffsetFrac = -0.018f,
            shoulderYFrac = 0.168f,
        )
    }
}

/**
 * Palco Paper-Doll híbrido em estilo anime Frieren:
 * empilha PNGs transparentes recortados (Cenário + Manto + Ciclista com uniforme tingido +
 * Capacete/Diadema + Road Bike em primeiro plano + Aura atmosférica) com alinhamento calibrado.
 */
@Composable
fun PaperDollAvatarView(
    character: Character,
    loadout: AvatarLoadout,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val metrics = remember(character.race, character.gender) {
        paperDollMetricsFor(character.race, character.gender)
    }
    val auraType = auraVisualType(loadout.auraCode)
    val helmetRes = helmetPaperDollResOrNull(loadout.helmetCode)
    val cloakRes = cloakPaperDollRes(loadout.jerseyCode)
    val bikeRes = roadBikePaperDollRes(loadout.roadBikeCode)
    val tintedCharacterBitmap = remember(context, character.race, character.gender, loadout.jerseyCode) {
        AvatarJerseyTintCache.getOrCreate(
            context = context,
            race = character.race,
            gender = character.gender,
            jerseyCode = loadout.jerseyCode,
            metrics = metrics,
        )
    }

    BoxWithConstraints(modifier = modifier) {
        val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val density = androidx.compose.ui.platform.LocalDensity.current

        val groundY = stageH * 0.915f
        val charAnchorX = stageW * 0.285f

        val charH = stageH * metrics.heightFrac
        val charW = charH * metrics.aspectRatio
        val charX = charAnchorX - charW * metrics.faceCenterXFrac
        val charY = groundY - charH

        // Manto centralizado nos ombros/pescoço do personagem
        val cloakH = charH * 0.56f
        val cloakW = cloakH * 0.90f
        val cloakX = charAnchorX - cloakW * 0.59f
        val cloakY = charY + charH * metrics.shoulderYFrac

        // Road Bike com proporção realista (selim alinhado próximo ao quadril do ciclista)
        val bikeH = stageH * 0.535f
        val bikeW = bikeH * 1.66f
        val bikeX = stageW * 0.365f
        val bikeY = groundY - bikeH

        // Capacete ajustado proporcionalmente ao crânio de cada raça/gênero
        val isWingedHelmet = loadout.helmetCode == "helmet_coroa_tormenta"
        val helmetW = stageH * metrics.helmetWidthFracOfStageH * (if (isWingedHelmet) 1.12f else 1.0f)
        val helmetAspect = if (isWingedHelmet) 0.72f else 0.65f
        val helmetH = helmetW * helmetAspect
        val helmetX = charAnchorX - helmetW * 0.50f
        val helmetY = charY + charH * (metrics.helmetTopOffsetFrac + if (isWingedHelmet) -0.022f else 0f)

        // 1. Cenário europeu medieval estilo Frieren
        Image(
            painter = painterResource(id = R.drawable.avatar_bg_countryside),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // Clima atmosférico sutil conforme a Aura equipada
        val atmosphereTint = when (auraType) {
            AuraVisualType.FORGE_EMBERS -> Color(0x22FF8A2B)
            AuraVisualType.CELESTIAL_MANA -> Color(0x1E3FD2E8)
            AuraVisualType.STARDUST_GOLD -> Color(0x32182258)
            else -> Color.Transparent
        }
        if (atmosphereTint != Color.Transparent) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(atmosphereTint),
            )
        }

        // 2. Sombras de contato no chão + halo suave atrás do personagem
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawOval(
                color = Color(0x46161210),
                topLeft = Offset(charAnchorX - charW * 0.56f, groundY - stageH * 0.024f),
                size = Size(charW * 1.12f, stageH * 0.040f),
            )
            drawOval(
                color = Color(0x48161210),
                topLeft = Offset(bikeX - stageW * 0.015f, groundY - stageH * 0.020f),
                size = Size(bikeW * 1.03f, stageH * 0.038f),
            )
            val backGlow = when (auraType) {
                AuraVisualType.FRIEREN_PETALS -> Color(0x369AD4FF)
                AuraVisualType.FORGE_EMBERS -> Color(0x3EFF9D3B)
                AuraVisualType.CELESTIAL_MANA -> Color(0x4267E8F9)
                AuraVisualType.STARDUST_GOLD -> Color(0x42FFE082)
                AuraVisualType.NONE -> null
            }
            if (backGlow != null) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(backGlow, Color.Transparent),
                        center = Offset(charAnchorX, charY + charH * 0.42f),
                        radius = charH * 0.55f,
                    ),
                    radius = charH * 0.55f,
                    center = Offset(charAnchorX, charY + charH * 0.42f),
                )
            }
        }

        // 3. Manto/Capa esvoaçante atrás do ciclista
        Image(
            painter = painterResource(id = cloakRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .offset { IntOffset(cloakX.roundToInt(), cloakY.roundToInt()) }
                .size(
                    width = with(density) { cloakW.toDp() },
                    height = with(density) { cloakH.toDp() },
                ),
        )

        // 4. Personagem base anime (4 raças × 2 gêneros) com camisa aero tingida pelo Uniforme equipado
        Image(
            bitmap = tintedCharacterBitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .offset { IntOffset(charX.roundToInt(), charY.roundToInt()) }
                .size(
                    width = with(density) { charW.toDp() },
                    height = with(density) { charH.toDp() },
                ),
        )

        // 5. Capacete aero PNG recortado OU Diadema Élfica sobre o cabelo solto
        if (helmetRes != null) {
            Image(
                painter = painterResource(id = helmetRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .offset { IntOffset(helmetX.roundToInt(), helmetY.roundToInt()) }
                    .size(
                        width = with(density) { helmetW.toDp() },
                        height = with(density) { helmetH.toDp() },
                    ),
            )
            // Viseira translúcida sutil no Capacete Astral
            if (loadout.helmetCode == "helmet_astral_celeste") {
                Canvas(
                    modifier = Modifier
                        .offset { IntOffset(helmetX.roundToInt(), (helmetY + helmetH * 0.72f).roundToInt()) }
                        .size(
                            width = with(density) { helmetW.toDp() },
                            height = with(density) { (helmetH * 0.34f).toDp() },
                        ),
                ) {
                    val visor = Path().apply {
                        moveTo(size.width * 0.14f, size.height * 0.15f)
                        quadraticTo(size.width * 0.50f, size.height * 0.55f, size.width * 0.86f, size.height * 0.15f)
                        lineTo(size.width * 0.78f, size.height * 0.88f)
                        quadraticTo(size.width * 0.50f, size.height * 1.05f, size.width * 0.22f, size.height * 0.88f)
                        close()
                    }
                    drawPath(visor, color = Color(0x708AD8FF))
                    drawPath(visor, color = Color(0xCCCAE8FF), style = Stroke(width = 1.1.dp.toPx()))
                }
            }
        } else if (loadout.helmetCode == "helmet_diadema_elfica") {
            // Diadema Élfica prateada + gema turquesa na testa (mantém o cabelo anime solto!)
            val tiaraW = stageH * metrics.helmetWidthFracOfStageH * 0.82f
            val tiaraH = tiaraW * 0.36f
            val tiaraX = charAnchorX - tiaraW * 0.50f
            val tiaraY = charY + charH * 0.045f
            Canvas(
                modifier = Modifier
                    .offset { IntOffset(tiaraX.roundToInt(), tiaraY.roundToInt()) }
                    .size(
                        width = with(density) { tiaraW.toDp() },
                        height = with(density) { tiaraH.toDp() },
                    ),
            ) {
                val band = Path().apply {
                    moveTo(size.width * 0.08f, size.height * 0.32f)
                    quadraticTo(size.width * 0.50f, size.height * 0.76f, size.width * 0.92f, size.height * 0.32f)
                }
                drawPath(band, color = Color(0xFF28222B), style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round))
                drawPath(band, color = Color(0xFFE7F0F5), style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round))
                val gem = Path().apply {
                    moveTo(size.width * 0.50f, size.height * 0.20f)
                    lineTo(size.width * 0.61f, size.height * 0.58f)
                    lineTo(size.width * 0.50f, size.height * 0.96f)
                    lineTo(size.width * 0.39f, size.height * 0.58f)
                    close()
                }
                drawCircle(
                    color = Color(0x555CEAD8),
                    radius = size.height * 0.45f,
                    center = Offset(size.width * 0.50f, size.height * 0.58f),
                )
                drawPath(gem, color = Color(0xFF5CEAD8))
                drawPath(gem, color = Color(0xFF28222B), style = Stroke(width = 0.9.dp.toPx()))
            }
        }

        // 6. Road Bike anime em primeiro plano (PNG transparente com raios limpos!)
        Image(
            painter = painterResource(id = bikeRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .offset { IntOffset(bikeX.roundToInt(), bikeY.roundToInt()) }
                .size(
                    width = with(density) { bikeW.toDp() },
                    height = with(density) { bikeH.toDp() },
                ),
        )

        // 7. Partículas frontais da Aura
        if (auraType != AuraVisualType.NONE) {
            PaperDollAuraOverlay(
                auraType = auraType,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun PaperDollAuraOverlay(
    auraType: AuraVisualType,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        when (auraType) {
            AuraVisualType.NONE -> Unit
            AuraVisualType.FRIEREN_PETALS -> {
                val spots = listOf(
                    Triple(0.10f, 0.20f, -24f),
                    Triple(0.22f, 0.13f, 20f),
                    Triple(0.46f, 0.18f, 32f),
                    Triple(0.84f, 0.26f, -18f),
                    Triple(0.14f, 0.56f, 28f),
                    Triple(0.90f, 0.52f, -30f),
                    Triple(0.60f, 0.34f, 14f),
                    Triple(0.37f, 0.28f, -14f),
                )
                spots.forEachIndexed { idx, (fx, fy, angle) ->
                    val cx = size.width * fx
                    val cy = size.height * fy
                    val color = if (idx % 2 == 0) Color(0xCC9AD0FF) else Color(0xE8F8FCFF)
                    rotate(degrees = angle, pivot = Offset(cx, cy)) {
                        drawOval(
                            color = color,
                            topLeft = Offset(cx - 5.5.dp.toPx(), cy - 2.4.dp.toPx()),
                            size = Size(11.dp.toPx(), 4.8.dp.toPx()),
                        )
                    }
                }
            }

            AuraVisualType.FORGE_EMBERS -> {
                val embers = listOf(
                    Triple(0.11f, 0.68f, 2.8f),
                    Triple(0.23f, 0.48f, 2.2f),
                    Triple(0.44f, 0.56f, 2.4f),
                    Triple(0.80f, 0.42f, 2.6f),
                    Triple(0.91f, 0.68f, 2.2f),
                    Triple(0.54f, 0.24f, 1.8f),
                    Triple(0.17f, 0.29f, 2.0f),
                )
                embers.forEach { (fx, fy, r) ->
                    val c = Offset(size.width * fx, size.height * fy)
                    drawCircle(Color(0x55FF8826), radius = (r * 2.4f).dp.toPx(), center = c)
                    drawCircle(Color(0xF0FFE599), radius = r.dp.toPx(), center = c)
                }
            }

            AuraVisualType.CELESTIAL_MANA -> {
                val wisps = listOf(
                    Pair(0.12f, 0.28f),
                    Pair(0.25f, 0.17f),
                    Pair(0.58f, 0.22f),
                    Pair(0.86f, 0.36f),
                    Pair(0.15f, 0.64f),
                    Pair(0.68f, 0.46f),
                )
                wisps.forEach { (fx, fy) ->
                    val c = Offset(size.width * fx, size.height * fy)
                    drawCircle(Color(0x4562D8FF), radius = 8.5.dp.toPx(), center = c)
                    drawCircle(Color(0xE8D8F8FF), radius = 2.8.dp.toPx(), center = c)
                }
            }

            AuraVisualType.STARDUST_GOLD -> {
                val stars = listOf(
                    Triple(0.12f, 0.19f, 6.0f),
                    Triple(0.26f, 0.12f, 4.6f),
                    Triple(0.53f, 0.18f, 6.5f),
                    Triple(0.87f, 0.31f, 5.2f),
                    Triple(0.72f, 0.46f, 4.4f),
                    Triple(0.17f, 0.60f, 5.0f),
                )
                stars.forEach { (fx, fy, radDp) ->
                    val c = Offset(size.width * fx, size.height * fy)
                    val r = radDp.dp.toPx()
                    drawCircle(Color(0x40FFD966), radius = r * 1.4f, center = c)
                    for (i in 0 until 4) {
                        val rad = i * 45.0 * PI / 180.0
                        val dx = (cos(rad) * r).toFloat()
                        val dy = (sin(rad) * r).toFloat()
                        drawLine(
                            color = Color(0xF5FFF5C0),
                            start = Offset(c.x - dx, c.y - dy),
                            end = Offset(c.x + dx, c.y + dy),
                            strokeWidth = 1.2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Cache em memória para tingir apenas o tecido neutro da camisa aero do ciclista
 * conforme o Uniforme/Manto equipado, preservando 100% da pele, rosto, cabelo, bretelle e traços anime.
 */
private object AvatarJerseyTintCache {
    private const val MAX_ENTRIES = 16
    private val cache: MutableMap<String, ImageBitmap> = Collections.synchronizedMap(
        object : LinkedHashMap<String, ImageBitmap>(MAX_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
                size > MAX_ENTRIES
        },
    )

    private data class JerseyTintSpec(
        val r: Float,
        val g: Float,
        val b: Float,
        val strength: Float,
    )

    private fun tintSpecFor(jerseyCode: String): JerseyTintSpec? = when (jerseyCode) {
        "jersey_viajante_turquesa" -> JerseyTintSpec(0.30f, 0.65f, 0.72f, 0.60f)
        "jersey_forja_carmesim" -> JerseyTintSpec(0.78f, 0.22f, 0.28f, 0.65f)
        "jersey_floresta_esmeralda" -> JerseyTintSpec(0.18f, 0.56f, 0.40f, 0.64f)
        "jersey_ouro_real" -> JerseyTintSpec(0.95f, 0.87f, 0.66f, 0.36f)
        "jersey_noite_astral" -> JerseyTintSpec(0.24f, 0.34f, 0.68f, 0.68f)
        else -> null
    }

    fun getOrCreate(
        context: Context,
        race: Race,
        gender: CharacterGender,
        jerseyCode: String,
        metrics: PaperDollCharacterMetrics,
    ): ImageBitmap {
        val key = "${race.storageKey}_${gender.storageKey}_$jerseyCode"
        cache[key]?.let { return it }

        val options = BitmapFactory.Options().apply {
            inMutable = true
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeResource(
            context.resources,
            race.paperDollBaseRes(gender),
            options,
        )
        val tint = tintSpecFor(jerseyCode)
        val finalBitmap = if (tint != null && decoded != null) {
            applyJerseyTint(decoded, tint, metrics)
        } else {
            decoded
        }
        val imageBitmap = finalBitmap.asImageBitmap()
        cache[key] = imageBitmap
        return imageBitmap
    }

    private fun applyJerseyTint(
        bitmap: Bitmap,
        tint: JerseyTintSpec,
        metrics: PaperDollCharacterMetrics,
    ): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val yStart = (h * metrics.jerseyYStartFrac).roundToInt().coerceIn(0, h - 1)
        val yEnd = (h * metrics.jerseyYEndFrac).roundToInt().coerceIn(yStart, h - 1)

        for (y in yStart..yEnd) {
            val row = y * w
            for (x in 0 until w) {
                val idx = row + x
                val px = pixels[idx]
                val a = (px ushr 24) and 0xFF
                if (a < 30) continue
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF

                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val sat = maxC - minC

                val isWarmSkin = (r > g + 16 && g > b + 6 && r > 165)
                val isOrcSkin = metrics.isOrcGreenSkin && (g > r + 6 && g > b + 14)
                val isGoldTrim = (r > 145 && g > 115 && b < 115 && (r - b) > 36)
                val isHairBand = (y < (h * (metrics.jerseyYStartFrac + 0.05f)) && (x < w * 0.22f || x > w * 0.78f))

                if (!isWarmSkin && !isOrcSkin && !isGoldTrim && !isHairBand && sat < 34 && maxC > 98) {
                    val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                    val nr = (r * (1f - tint.strength) + lum * tint.r * 255f * tint.strength).roundToInt().coerceIn(0, 255)
                    val ng = (g * (1f - tint.strength) + lum * tint.g * 255f * tint.strength).roundToInt().coerceIn(0, 255)
                    val nb = (b * (1f - tint.strength) + lum * tint.b * 255f * tint.strength).roundToInt().coerceIn(0, 255)
                    pixels[idx] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
                }
            }
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
        return bitmap
    }
}
