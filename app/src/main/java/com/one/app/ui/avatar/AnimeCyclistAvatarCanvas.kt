package com.one.app.ui.avatar

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.one.app.domain.Character
import com.one.app.domain.CharacterGender
import com.one.app.domain.Race
import com.one.app.domain.avatar.AvatarLoadout
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renderer 2D anime em camadas reativas (paper-doll):
 * cada item cosmético equipado (Road Bike, Capacete, Uniforme/Manto, Aura)
 * altera imediatamente o próprio desenho do personagem e da bicicleta.
 */
@Composable
fun AnimeCyclistAvatarCanvas(
    character: Character,
    loadout: AvatarLoadout,
    modifier: Modifier = Modifier,
) {
    val jerseyStyle = jerseyVisualStyle(loadout.jerseyCode)
    val helmetStyle = helmetVisualStyle(loadout.helmetCode)
    val auraType = auraVisualType(loadout.auraCode)
    val bikeStyle = roadBikeCanvasStyle(loadout.roadBikeCode)
    val raceAppearance = raceAppearanceFor(character.race, character.gender)

    Canvas(modifier = modifier) {
        val sx = size.width / STAGE_W
        val sy = size.height / STAGE_H
        withTransform({ scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) }) {
            drawFantasyCountrysideBackdrop(auraType = auraType)
            drawBackAuraGlow(auraType = auraType)
            drawRiderAndCloak(
                race = character.race,
                gender = character.gender,
                appearance = raceAppearance,
                jerseyStyle = jerseyStyle,
                jerseyCode = loadout.jerseyCode,
                helmetStyle = helmetStyle,
                helmetCode = loadout.helmetCode,
            )
            drawRoadBikeForeground(bikeStyle = bikeStyle)
            drawFrontAuraParticles(auraType = auraType)
        }
    }
}

private const val STAGE_W = 360f
private const val STAGE_H = 240f
private val INK_COLOR = Color(0xFF28222B)

private data class RaceAppearance(
    val skinBase: Color,
    val skinShadow: Color,
    val hairBase: Color,
    val hairHighlight: Color,
    val hairShadow: Color,
    val eyeColor: Color,
    val eyeLight: Color,
    val heightScale: Float,
    val shoulderScale: Float,
    val pointedEars: Boolean,
    val hasTusks: Boolean,
    val hasBeard: Boolean,
    val hairStyle: HairStyleKind,
)

private enum class HairStyleKind {
    DWARF_MALE_BRAIDS,
    DWARF_FEMALE_TWIN_BRAIDS,
    ELF_MALE_SWEPT,
    ELF_FEMALE_LONG,
    ORC_MALE_PONYTAIL,
    ORC_FEMALE_HIGH_PONYTAIL,
    HUMAN_MALE_WINDSWEPT,
    HUMAN_FEMALE_RIBBON_PONYTAIL,
}

private fun raceAppearanceFor(race: Race, gender: CharacterGender): RaceAppearance = when (race) {
    Race.ANAO -> when (gender) {
        CharacterGender.MASCULINO -> RaceAppearance(
            skinBase = Color(0xFFF3CFB6),
            skinShadow = Color(0xFFD5A68A),
            hairBase = Color(0xFFA94D2B),
            hairHighlight = Color(0xFFD6784C),
            hairShadow = Color(0xFF702E18),
            eyeColor = Color(0xFF7C4D2B),
            eyeLight = Color(0xFFD59B5A),
            heightScale = 0.89f,
            shoulderScale = 1.14f,
            pointedEars = false,
            hasTusks = false,
            hasBeard = true,
            hairStyle = HairStyleKind.DWARF_MALE_BRAIDS,
        )

        CharacterGender.FEMININO -> RaceAppearance(
            skinBase = Color(0xFFF7D7C2),
            skinShadow = Color(0xFFDAA98D),
            hairBase = Color(0xFFB75432),
            hairHighlight = Color(0xFFE18357),
            hairShadow = Color(0xFF7B311B),
            eyeColor = Color(0xFF8C522B),
            eyeLight = Color(0xFFE2A863),
            heightScale = 0.87f,
            shoulderScale = 1.00f,
            pointedEars = false,
            hasTusks = false,
            hasBeard = false,
            hairStyle = HairStyleKind.DWARF_FEMALE_TWIN_BRAIDS,
        )
    }

    Race.ELFO -> when (gender) {
        CharacterGender.MASCULINO -> RaceAppearance(
            skinBase = Color(0xFFF9E5D6),
            skinShadow = Color(0xFFDFBEAC),
            hairBase = Color(0xFFE3E7EE),
            hairHighlight = Color(0xFFFFFFFF),
            hairShadow = Color(0xFFB3BDCC),
            eyeColor = Color(0xFF2D8C7F),
            eyeLight = Color(0xFF9BE6D6),
            heightScale = 1.04f,
            shoulderScale = 0.96f,
            pointedEars = true,
            hasTusks = false,
            hasBeard = false,
            hairStyle = HairStyleKind.ELF_MALE_SWEPT,
        )

        CharacterGender.FEMININO -> RaceAppearance(
            skinBase = Color(0xFFFBE9DC),
            skinShadow = Color(0xFFE2C3B2),
            hairBase = Color(0xFFE9ECF2),
            hairHighlight = Color(0xFFFFFFFF),
            hairShadow = Color(0xFFB9C1D1),
            eyeColor = Color(0xFF2B9186),
            eyeLight = Color(0xFFA7F0DF),
            heightScale = 1.01f,
            shoulderScale = 0.88f,
            pointedEars = true,
            hasTusks = false,
            hasBeard = false,
            hairStyle = HairStyleKind.ELF_FEMALE_LONG,
        )
    }

    Race.ORC -> when (gender) {
        CharacterGender.MASCULINO -> RaceAppearance(
            skinBase = Color(0xFF9DB87C),
            skinShadow = Color(0xFF738E55),
            hairBase = Color(0xFF2E322D),
            hairHighlight = Color(0xFF565E54),
            hairShadow = Color(0xFF191C19),
            eyeColor = Color(0xFFB56B24),
            eyeLight = Color(0xFFF2C265),
            heightScale = 1.07f,
            shoulderScale = 1.18f,
            pointedEars = true,
            hasTusks = true,
            hasBeard = false,
            hairStyle = HairStyleKind.ORC_MALE_PONYTAIL,
        )

        CharacterGender.FEMININO -> RaceAppearance(
            skinBase = Color(0xFFA8C289),
            skinShadow = Color(0xFF7E9960),
            hairBase = Color(0xFF313532),
            hairHighlight = Color(0xFF666E67),
            hairShadow = Color(0xFF1B1E1C),
            eyeColor = Color(0xFFB55D2A),
            eyeLight = Color(0xFFF0B76A),
            heightScale = 1.03f,
            shoulderScale = 0.96f,
            pointedEars = true,
            hasTusks = true,
            hasBeard = false,
            hairStyle = HairStyleKind.ORC_FEMALE_HIGH_PONYTAIL,
        )
    }

    Race.HUMANO -> when (gender) {
        CharacterGender.MASCULINO -> RaceAppearance(
            skinBase = Color(0xFFF5D5BC),
            skinShadow = Color(0xFFD7AD91),
            hairBase = Color(0xFF5B4033),
            hairHighlight = Color(0xFF8C6654),
            hairShadow = Color(0xFF39251C),
            eyeColor = Color(0xFF396191),
            eyeLight = Color(0xFF9EC5F2),
            heightScale = 1.00f,
            shoulderScale = 1.02f,
            pointedEars = false,
            hasTusks = false,
            hasBeard = false,
            hairStyle = HairStyleKind.HUMAN_MALE_WINDSWEPT,
        )

        CharacterGender.FEMININO -> RaceAppearance(
            skinBase = Color(0xFFF8DCC6),
            skinShadow = Color(0xFFDDB398),
            hairBase = Color(0xFF7A533E),
            hairHighlight = Color(0xFFAD7D62),
            hairShadow = Color(0xFF4D3123),
            eyeColor = Color(0xFF4D6E9B),
            eyeLight = Color(0xFFB1D3F7),
            heightScale = 0.97f,
            shoulderScale = 0.88f,
            pointedEars = false,
            hasTusks = false,
            hasBeard = false,
            hairStyle = HairStyleKind.HUMAN_FEMALE_RIBBON_PONYTAIL,
        )
    }
}

private data class RoadBikeCanvasStyle(
    val framePrimary: Color,
    val frameHighlight: Color,
    val frameSecondary: Color,
    val accentDecal: Color,
    val barTape: Color,
    val saddleColor: Color,
    val rimColor: Color,
    val rimDepth: Float,
    val tireSidewall: Color,
    val bottleColor: Color,
    val bottleAccent: Color,
    val motif: BikeMotifKind,
)

private enum class BikeMotifKind {
    ELVEN_GOLD,
    DWARVEN_RUNES,
    EMERALD_LEAF,
    CRIMSON_WING,
}

private fun roadBikeCanvasStyle(code: String): RoadBikeCanvasStyle = when (code) {
    "bike_obsidiana_forja" -> RoadBikeCanvasStyle(
        framePrimary = Color(0xFF28262B),
        frameHighlight = Color(0xFF4C4952),
        frameSecondary = Color(0xFF1A191D),
        accentDecal = Color(0xFFE0B152),
        barTape = Color(0xFF222026),
        saddleColor = Color(0xFF242228),
        rimColor = Color(0xFF222126),
        rimDepth = 7.5f,
        tireSidewall = Color(0xFF3E3B42),
        bottleColor = Color(0xFF2E2C33),
        bottleAccent = Color(0xFFE0B152),
        motif = BikeMotifKind.DWARVEN_RUNES,
    )

    "bike_esmeralda_vento" -> RoadBikeCanvasStyle(
        framePrimary = Color(0xFF21644B),
        frameHighlight = Color(0xFF429675),
        frameSecondary = Color(0xFFD5DFDD),
        accentDecal = Color(0xFFE6F2EE),
        barTape = Color(0xFF1B523E),
        saddleColor = Color(0xFF1F5B45),
        rimColor = Color(0xFF2F3536),
        rimDepth = 6.2f,
        tireSidewall = Color(0xFF4A5254),
        bottleColor = Color(0xFF327A5F),
        bottleAccent = Color(0xFFDCEBE5),
        motif = BikeMotifKind.EMERALD_LEAF,
    )

    "bike_carmesim_tormenta" -> RoadBikeCanvasStyle(
        framePrimary = Color(0xFF9C2430),
        frameHighlight = Color(0xFFD64956),
        frameSecondary = Color(0xFFC89B54),
        accentDecal = Color(0xFFF3CA71),
        barTape = Color(0xFF6B1821),
        saddleColor = Color(0xFF7B1B26),
        rimColor = Color(0xFF282426),
        rimDepth = 8.4f,
        tireSidewall = Color(0xFF473E3C),
        bottleColor = Color(0xFF8C202B),
        bottleAccent = Color(0xFFF0C76E),
        motif = BikeMotifKind.CRIMSON_WING,
    )

    else -> RoadBikeCanvasStyle(
        framePrimary = Color(0xFFF4EFE4),
        frameHighlight = Color(0xFFFFFFFF),
        frameSecondary = Color(0xFFE3D8C2),
        accentDecal = Color(0xFFD2A449),
        barTape = Color(0xFFEAE1CE),
        saddleColor = Color(0xFFF0E8D7),
        rimColor = Color(0xFF302E33),
        rimDepth = 6.8f,
        tireSidewall = Color(0xFFC99D69),
        bottleColor = Color(0xFFF2ECE0),
        bottleAccent = Color(0xFFD2A449),
        motif = BikeMotifKind.ELVEN_GOLD,
    )
}

private fun DrawScope.drawFantasyCountrysideBackdrop(auraType: AuraVisualType) {
    val skyColors = when (auraType) {
        AuraVisualType.FORGE_EMBERS -> listOf(Color(0xFF7E667A), Color(0xFFD9956A), Color(0xFFF7D59C))
        AuraVisualType.CELESTIAL_MANA -> listOf(Color(0xFF3C6394), Color(0xFF7DB8DF), Color(0xFFD7F0FA))
        AuraVisualType.STARDUST_GOLD -> listOf(Color(0xFF282C58), Color(0xFF56578C), Color(0xFFD7B78F))
        else -> listOf(Color(0xFF6FA3D6), Color(0xFFB5D8F0), Color(0xFFF3ECDA))
    }

    drawRect(
        brush = Brush.verticalGradient(colors = skyColors, startY = 0f, endY = 165f),
        size = Size(STAGE_W, 175f),
    )

    // Nuvens suaves em aquarela
    val cloudAlpha = if (auraType == AuraVisualType.STARDUST_GOLD) 0.22f else 0.58f
    drawCircle(Color.White.copy(alpha = cloudAlpha), radius = 26f, center = Offset(62f, 40f))
    drawCircle(Color.White.copy(alpha = cloudAlpha), radius = 20f, center = Offset(86f, 44f))
    drawCircle(Color.White.copy(alpha = cloudAlpha), radius = 18f, center = Offset(40f, 46f))
    drawCircle(Color.White.copy(alpha = cloudAlpha), radius = 30f, center = Offset(285f, 34f))
    drawCircle(Color.White.copy(alpha = cloudAlpha), radius = 22f, center = Offset(315f, 40f))
    drawCircle(Color.White.copy(alpha = cloudAlpha), radius = 19f, center = Offset(258f, 40f))

    // Montanhas distantes com perspectiva atmosférica
    val farMountainColor = when (auraType) {
        AuraVisualType.FORGE_EMBERS -> Color(0xFF8C7D8D)
        AuraVisualType.STARDUST_GOLD -> Color(0xFF474E76)
        else -> Color(0xFF8FAAC2)
    }
    val farMountain = Path().apply {
        moveTo(0f, 150f)
        lineTo(48f, 92f)
        lineTo(108f, 126f)
        lineTo(182f, 84f)
        lineTo(246f, 118f)
        lineTo(312f, 78f)
        lineTo(360f, 112f)
        lineTo(360f, 165f)
        lineTo(0f, 165f)
        close()
    }
    drawPath(farMountain, color = farMountainColor.copy(alpha = 0.65f))

    // Colinas europeias verdejantes
    val hillColor = when (auraType) {
        AuraVisualType.FORGE_EMBERS -> Color(0xFF7A8759)
        AuraVisualType.STARDUST_GOLD -> Color(0xFF47605B)
        else -> Color(0xFF7EA772)
    }
    val nearHillColor = when (auraType) {
        AuraVisualType.FORGE_EMBERS -> Color(0xFF5D6C43)
        AuraVisualType.STARDUST_GOLD -> Color(0xFF344B48)
        else -> Color(0xFF618D5B)
    }
    val midHill = Path().apply {
        moveTo(0f, 152f)
        quadraticTo(95f, 116f, 195f, 140f)
        quadraticTo(285f, 118f, 360f, 134f)
        lineTo(360f, 190f)
        lineTo(0f, 190f)
        close()
    }
    drawPath(midHill, color = hillColor)

    // Silhueta delicada de castelo medieval na colina direita
    val castleColor = if (auraType == AuraVisualType.STARDUST_GOLD) Color(0xFF65647F) else Color(0xFFDCD3C2)
    val roofColor = if (auraType == AuraVisualType.STARDUST_GOLD) Color(0xFF43486E) else Color(0xFF865B54)
    drawRect(castleColor, topLeft = Offset(276f, 108f), size = Size(34f, 22f))
    drawRect(castleColor, topLeft = Offset(272f, 99f), size = Size(9f, 30f))
    drawRect(castleColor, topLeft = Offset(291f, 94f), size = Size(10f, 35f))
    drawRect(castleColor, topLeft = Offset(306f, 102f), size = Size(8f, 27f))
    listOf(272f to 99f, 291f to 94f, 306f to 102f).forEach { (tx, ty) ->
        val spire = Path().apply {
            moveTo(tx - 1f, ty)
            lineTo(tx + 4.5f, ty - 10f)
            lineTo(tx + 10f, ty)
            close()
        }
        drawPath(spire, color = roofColor)
    }

    val nearHill = Path().apply {
        moveTo(0f, 166f)
        quadraticTo(110f, 146f, 220f, 162f)
        quadraticTo(300f, 150f, 360f, 162f)
        lineTo(360f, 240f)
        lineTo(0f, 240f)
        close()
    }
    drawPath(nearHill, color = nearHillColor)

    // Mureta de pedra baixa ao longo da estrada
    drawRect(
        color = Color(0xFFC5BDAE),
        topLeft = Offset(0f, 166f),
        size = Size(STAGE_W, 9f),
    )
    drawLine(Color(0xFF8D8475), Offset(0f, 166f), Offset(STAGE_W, 166f), strokeWidth = 1.1f)
    for (x in 18..350 step 28) {
        drawLine(Color(0xFF9C9384), Offset(x.toFloat(), 166f), Offset(x.toFloat(), 175f), strokeWidth = 0.8f)
    }

    // Estrada de asfalto/pedra onde o ciclista e a road bike apoiam
    val roadGrad = Brush.verticalGradient(
        colors = listOf(Color(0xFFD5CCB9), Color(0xFFB5AC9B), Color(0xFF8B8376)),
        startY = 175f,
        endY = STAGE_H,
    )
    drawRect(brush = roadGrad, topLeft = Offset(0f, 175f), size = Size(STAGE_W, STAGE_H - 175f))

    // Sombras de contato no chão
    drawOval(
        color = Color.Black.copy(alpha = 0.24f),
        topLeft = Offset(82f, 212f),
        size = Size(92f, 12f),
    )
    drawOval(
        color = Color.Black.copy(alpha = 0.26f),
        topLeft = Offset(128f, 214f),
        size = Size(192f, 11f),
    )
}

private fun DrawScope.drawBackAuraGlow(auraType: AuraVisualType) {
    val glowColor = when (auraType) {
        AuraVisualType.FRIEREN_PETALS -> Color(0x459AD4FF)
        AuraVisualType.FORGE_EMBERS -> Color(0x4AFF9D3B)
        AuraVisualType.CELESTIAL_MANA -> Color(0x5067E8F9)
        AuraVisualType.STARDUST_GOLD -> Color(0x48FFE082)
        AuraVisualType.NONE -> return
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(glowColor, Color.Transparent),
            center = Offset(132f, 118f),
            radius = 96f,
        ),
        radius = 96f,
        center = Offset(132f, 118f),
    )
}

private fun DrawScope.drawRiderAndCloak(
    race: Race,
    gender: CharacterGender,
    appearance: RaceAppearance,
    jerseyStyle: JerseyVisualStyle,
    jerseyCode: String,
    helmetStyle: HelmetVisualStyle,
    helmetCode: String,
) {
    val footY = 216f
    val centerX = 128f

    withTransform({
        scale(
            scaleX = appearance.heightScale,
            scaleY = appearance.heightScale,
            pivot = Offset(centerX, footY),
        )
    }) {
        val shoulderW = 24f * appearance.shoulderScale
        val hipW = if (gender == CharacterGender.FEMININO) 16.5f else 15.5f * appearance.shoulderScale

        // 1. Capa / Manto esvoaçante atrás do ciclista (muda com o UNIFORME equipado!)
        val cloakBack = Path().apply {
            moveTo(centerX - shoulderW * 0.7f, 84f)
            cubicTo(centerX - 66f, 88f, centerX - 96f, 118f, centerX - 92f, 148f)
            quadraticTo(centerX - 64f, 138f, centerX - 42f, 148f)
            quadraticTo(centerX - 24f, 130f, centerX + shoulderW * 0.55f, 126f)
            lineTo(centerX + shoulderW * 0.72f, 84f)
            close()
        }
        drawPath(
            path = cloakBack,
            brush = Brush.linearGradient(
                colors = listOf(jerseyStyle.primaryColor, jerseyStyle.primaryColor.darken(0.28f)),
                start = Offset(centerX - 88f, 84f),
                end = Offset(centerX + 18f, 150f),
            ),
        )
        // Barra dourada/prateada na borda da capa
        val cloakTrim = Path().apply {
            moveTo(centerX - 90f, 145f)
            quadraticTo(centerX - 64f, 135f, centerX - 42f, 145f)
            quadraticTo(centerX - 24f, 128f, centerX + 12f, 124f)
        }
        drawPath(
            path = cloakTrim,
            color = jerseyStyle.accentColor,
            style = Stroke(width = 2.6f, cap = StrokeCap.Round),
        )
        drawPath(path = cloakBack, color = INK_COLOR, style = Stroke(width = 1.6f, join = StrokeJoin.Round))

        // 2. Cabelo traseiro (atrás do pescoço/ombros, conforme raça e gênero)
        drawHairBackLayer(centerX = centerX, appearance = appearance, jerseyStyle = jerseyStyle)

        // 3. Pernas, bretelle de ciclismo, meias e sapatilhas
        val leftLegX = centerX - 8.5f
        val rightLegX = centerX + 8.5f
        // Coxas / pernas
        listOf(leftLegX, rightLegX).forEach { lx ->
            drawRoundRect(
                color = appearance.skinBase,
                topLeft = Offset(lx - 5.2f, 158f),
                size = Size(10.4f, 40f),
                cornerRadius = CornerRadius(4f, 4f),
            )
            drawRoundRect(
                color = INK_COLOR,
                topLeft = Offset(lx - 5.2f, 158f),
                size = Size(10.4f, 40f),
                cornerRadius = CornerRadius(4f, 4f),
                style = Stroke(width = 1.4f),
            )
            // Meia de ciclismo com listra do uniforme
            drawRect(color = jerseyStyle.trimColor, topLeft = Offset(lx - 5.2f, 188f), size = Size(10.4f, 15f))
            drawRect(color = jerseyStyle.primaryColor, topLeft = Offset(lx - 5.2f, 190f), size = Size(10.4f, 3.2f))
            drawRect(color = INK_COLOR, topLeft = Offset(lx - 5.2f, 188f), size = Size(10.4f, 15f), style = Stroke(width = 1.3f))
            // Sapatilha road bike
            val shoe = Path().apply {
                moveTo(lx - 5.5f, 203f)
                lineTo(lx + 6.5f, 203f)
                quadraticTo(lx + 11f, 208f, lx + 10f, 214f)
                lineTo(lx - 6.5f, 214f)
                close()
            }
            drawPath(shoe, color = jerseyStyle.primaryColor.darken(0.35f))
            drawLine(jerseyStyle.accentColor, Offset(lx - 3f, 208f), Offset(lx + 5f, 208f), strokeWidth = 1.8f, cap = StrokeCap.Round)
            drawPath(shoe, color = INK_COLOR, style = Stroke(width = 1.4f, join = StrokeJoin.Round))
        }

        // Bretelle / bermuda de ciclismo
        val bibShorts = Path().apply {
            moveTo(centerX - hipW, 134f)
            lineTo(centerX + hipW, 134f)
            lineTo(centerX + hipW + 1.5f, 166f)
            lineTo(centerX + 2f, 166f)
            lineTo(centerX, 151f)
            lineTo(centerX - 2f, 166f)
            lineTo(centerX - hipW - 1.5f, 166f)
            close()
        }
        drawPath(bibShorts, color = jerseyStyle.primaryColor.darken(0.45f))
        // Faixa lateral / barra da perna com cor do uniforme
        drawLine(jerseyStyle.accentColor, Offset(centerX - hipW - 1f, 163.5f), Offset(centerX - 2.5f, 163.5f), strokeWidth = 2.2f)
        drawLine(jerseyStyle.accentColor, Offset(centerX + 2.5f, 163.5f), Offset(centerX + hipW + 1f, 163.5f), strokeWidth = 2.2f)
        drawPath(bibShorts, color = INK_COLOR, style = Stroke(width = 1.5f, join = StrokeJoin.Round))

        // 4. Braço esquerdo (apoiado na cintura) e braço direito (estendido para o guidão da bike)
        // Braço esquerdo (lado de trás/cintura)
        val leftArm = Path().apply {
            moveTo(centerX - shoulderW + 2f, 88f)
            lineTo(centerX - shoulderW - 10f, 114f)
            lineTo(centerX - hipW + 2f, 134f)
            lineTo(centerX - hipW + 9f, 130f)
            lineTo(centerX - shoulderW - 1f, 113f)
            lineTo(centerX - shoulderW + 11f, 95f)
            close()
        }
        drawPath(leftArm, color = appearance.skinBase)
        drawPath(leftArm, color = INK_COLOR, style = Stroke(width = 1.4f, join = StrokeJoin.Round))
        // Luva esquerda
        drawCircle(jerseyStyle.primaryColor.darken(0.25f), radius = 4.6f, center = Offset(centerX - hipW + 4f, 132f))
        drawCircle(INK_COLOR, radius = 4.6f, center = Offset(centerX - hipW + 4f, 132f), style = Stroke(width = 1.2f))

        // Braço direito estendido apoiando a mão no selim da Road Bike
        val saddleTargetX = centerX + (192f - centerX) / appearance.heightScale
        val saddleTargetY = footY - (footY - 117f) / appearance.heightScale
        val rightArm = Path().apply {
            moveTo(centerX + shoulderW - 4f, 87f)
            lineTo(centerX + shoulderW + 18f, 102f)
            lineTo(saddleTargetX, saddleTargetY - 2f)
            lineTo(saddleTargetX - 2f, saddleTargetY + 5f)
            lineTo(centerX + shoulderW + 14f, 111f)
            lineTo(centerX + shoulderW - 9f, 99f)
            close()
        }
        drawPath(rightArm, color = appearance.skinBase)
        drawPath(rightArm, color = INK_COLOR, style = Stroke(width = 1.4f, join = StrokeJoin.Round))
        // Luva direita apoiada no selim
        drawCircle(jerseyStyle.primaryColor.darken(0.2f), radius = 4.8f, center = Offset(saddleTargetX, saddleTargetY + 1f))
        drawCircle(jerseyStyle.accentColor, radius = 1.8f, center = Offset(saddleTargetX, saddleTargetY + 1f))
        drawCircle(INK_COLOR, radius = 4.8f, center = Offset(saddleTargetX, saddleTargetY + 1f), style = Stroke(width = 1.2f))

        // 5. Torso com Uniforme Aero de Ciclismo (MUDA COMPLETAMENTE COM O SLOT JERSEY!)
        val waistW = if (gender == CharacterGender.FEMININO) 12.5f else 15.0f * appearance.shoulderScale
        val torso = Path().apply {
            moveTo(centerX - shoulderW + 2f, 84f)
            quadraticTo(centerX, 79f, centerX + shoulderW - 2f, 84f)
            lineTo(centerX + shoulderW + 6f, 103f) // manga direita
            lineTo(centerX + shoulderW - 2f, 108f)
            lineTo(centerX + waistW, 114f)
            lineTo(centerX + hipW, 136f)
            lineTo(centerX - hipW, 136f)
            lineTo(centerX - waistW, 114f)
            lineTo(centerX - shoulderW + 2f, 108f)
            lineTo(centerX - shoulderW - 6f, 103f) // manga esquerda
            close()
        }
        drawPath(
            path = torso,
            brush = Brush.verticalGradient(
                colors = listOf(jerseyStyle.trimColor, jerseyStyle.primaryColor),
                startY = 82f,
                endY = 136f,
            ),
        )

        // Detalhes estilísticos exclusivos por Uniforme/Manto
        drawJerseyPattern(
            centerX = centerX,
            waistW = waistW,
            jerseyCode = jerseyCode,
            jerseyStyle = jerseyStyle,
        )

        // Zíper fino central e gola aero
        drawLine(INK_COLOR.copy(alpha = 0.45f), Offset(centerX, 84f), Offset(centerX, 134f), strokeWidth = 1.0f)
        drawPath(torso, color = INK_COLOR, style = Stroke(width = 1.6f, join = StrokeJoin.Round))

        // Gola do manto e broche medieval no peito
        val collar = Path().apply {
            moveTo(centerX - shoulderW * 0.72f, 83f)
            quadraticTo(centerX, 95f, centerX + shoulderW * 0.72f, 83f)
            lineTo(centerX + shoulderW * 0.56f, 77f)
            quadraticTo(centerX, 85f, centerX - shoulderW * 0.56f, 77f)
            close()
        }
        drawPath(collar, color = jerseyStyle.primaryColor)
        drawPath(collar, color = INK_COLOR, style = Stroke(width = 1.4f, join = StrokeJoin.Round))
        // Broche dourado/prateado da capa
        drawCircle(jerseyStyle.accentColor, radius = 3.6f, center = Offset(centerX, 86.5f))
        drawCircle(INK_COLOR, radius = 3.6f, center = Offset(centerX, 86.5f), style = Stroke(width = 1.1f))

        // 6. Pescoço + Cabeça Anime Estilo Frieren
        drawRoundRect(
            color = appearance.skinShadow,
            topLeft = Offset(centerX - 5.2f, 68f),
            size = Size(10.4f, 14f),
            cornerRadius = CornerRadius(4f, 4f),
        )
        drawRoundRect(
            color = appearance.skinBase,
            topLeft = Offset(centerX - 4.4f, 68f),
            size = Size(8.8f, 11f),
            cornerRadius = CornerRadius(3f, 3f),
        )

        // Orelhas (pontudas para Elfo e Orc)
        drawCharacterEars(centerX = centerX, appearance = appearance)

        // Rosto anime (formato delicado estilo Frieren)
        val face = Path().apply {
            moveTo(centerX - 15.5f, 48f)
            quadraticTo(centerX - 16f, 65f, centerX - 9f, 71.5f)
            quadraticTo(centerX, 76.5f, centerX + 9f, 71.5f)
            quadraticTo(centerX + 16f, 65f, centerX + 15.5f, 48f)
            quadraticTo(centerX + 15f, 34f, centerX, 34f)
            quadraticTo(centerX - 15f, 34f, centerX - 15.5f, 48f)
            close()
        }
        drawPath(face, color = appearance.skinBase)
        drawPath(face, color = INK_COLOR, style = Stroke(width = 1.45f, join = StrokeJoin.Round))

        // Olhos estilo Frieren (íris em degradê, cílios superiores, duplo brilho)
        drawFrierenEyesAndFace(centerX = centerX, gender = gender, appearance = appearance)

        // Barba trançada do Anão masculino
        if (appearance.hasBeard) {
            drawDwarfBeard(centerX = centerX, appearance = appearance)
        }

        // Franja / cabelo frontal
        drawHairFrontLayer(centerX = centerX, appearance = appearance, helmetCode = helmetCode)

        // 7. Capacete / Elmo / Diadema NA CABEÇA DO PERSONAGEM (MUDA COM O SLOT HELMET!)
        drawEquippedHeadgear(
            centerX = centerX,
            helmetStyle = helmetStyle,
            helmetCode = helmetCode,
        )
    }
}

private fun DrawScope.drawJerseyPattern(
    centerX: Float,
    waistW: Float,
    jerseyCode: String,
    jerseyStyle: JerseyVisualStyle,
) {
    when (jerseyCode) {
        "jersey_forja_carmesim" -> {
            // Faixa peitoral marfim + losango rúnico dourado
            drawRect(
                color = jerseyStyle.trimColor,
                topLeft = Offset(centerX - waistW - 1f, 94f),
                size = Size((waistW + 1f) * 2f, 16f),
            )
            val diamond = Path().apply {
                moveTo(centerX, 96f)
                lineTo(centerX + 7f, 102f)
                lineTo(centerX, 108f)
                lineTo(centerX - 7f, 102f)
                close()
            }
            drawPath(diamond, color = jerseyStyle.accentColor, style = Stroke(width = 1.8f))
            drawLine(jerseyStyle.accentColor, Offset(centerX - waistW, 94f), Offset(centerX + waistW, 94f), strokeWidth = 1.6f)
            drawLine(jerseyStyle.accentColor, Offset(centerX - waistW, 110f), Offset(centerX + waistW, 110f), strokeWidth = 1.6f)
        }

        "jersey_floresta_esmeralda" -> {
            // Painel em V esmeralda + folhas prateadas
            val chevron = Path().apply {
                moveTo(centerX - waistW - 3f, 93f)
                lineTo(centerX, 112f)
                lineTo(centerX + waistW + 3f, 93f)
                lineTo(centerX + waistW + 1f, 100f)
                lineTo(centerX, 119f)
                lineTo(centerX - waistW - 1f, 100f)
                close()
            }
            drawPath(chevron, color = jerseyStyle.accentColor.copy(alpha = 0.85f))
            drawLine(jerseyStyle.trimColor, Offset(centerX - 8f, 96f), Offset(centerX - 2f, 102f), strokeWidth = 1.5f)
            drawLine(jerseyStyle.trimColor, Offset(centerX + 8f, 96f), Offset(centerX + 2f, 102f), strokeWidth = 1.5f)
        }

        "jersey_ouro_real" -> {
            // Peitoral branco-marfim cerimonial com bordado dourado real
            drawRect(
                color = jerseyStyle.trimColor,
                topLeft = Offset(centerX - waistW + 1f, 88f),
                size = Size((waistW - 1f) * 2f, 44f),
            )
            drawRect(
                color = jerseyStyle.accentColor,
                topLeft = Offset(centerX - 4f, 88f),
                size = Size(8f, 44f),
            )
            drawCircle(jerseyStyle.primaryColor, radius = 4.5f, center = Offset(centerX, 104f))
            drawCircle(jerseyStyle.accentColor, radius = 2.4f, center = Offset(centerX, 104f))
        }

        "jersey_noite_astral" -> {
            // Gradiente safira com estrelas celestes no peito
            drawRect(
                color = jerseyStyle.primaryColor,
                topLeft = Offset(centerX - waistW - 1f, 88f),
                size = Size((waistW + 1f) * 2f, 44f),
            )
            drawLine(jerseyStyle.accentColor, Offset(centerX - waistW, 101f), Offset(centerX + waistW, 101f), strokeWidth = 1.4f)
            listOf(Offset(centerX - 6f, 96f), Offset(centerX + 6f, 96f), Offset(centerX, 108f)).forEach { pt ->
                drawCircle(jerseyStyle.trimColor, radius = 1.8f, center = pt)
            }
        }

        else -> {
            // Manto Turquesa do Viajante: peitoral marfim + arabesco dourado
            drawRect(
                color = jerseyStyle.trimColor,
                topLeft = Offset(centerX - waistW + 1f, 88f),
                size = Size((waistW - 1f) * 2f, 26f),
            )
            drawLine(jerseyStyle.accentColor, Offset(centerX - waistW, 114f), Offset(centerX + waistW, 114f), strokeWidth = 2.2f)
            drawLine(jerseyStyle.accentColor, Offset(centerX - 9f, 97f), Offset(centerX + 9f, 97f), strokeWidth = 1.4f)
        }
    }
}

private fun DrawScope.drawCharacterEars(centerX: Float, appearance: RaceAppearance) {
    if (appearance.pointedEars) {
        val leftEar = Path().apply {
            moveTo(centerX - 15f, 52f)
            lineTo(centerX - 26f, 47f)
            lineTo(centerX - 14.5f, 59f)
            close()
        }
        val rightEar = Path().apply {
            moveTo(centerX + 15f, 52f)
            lineTo(centerX + 26f, 47f)
            lineTo(centerX + 14.5f, 59f)
            close()
        }
        drawPath(leftEar, color = appearance.skinBase)
        drawPath(rightEar, color = appearance.skinBase)
        drawPath(leftEar, color = INK_COLOR, style = Stroke(width = 1.3f, join = StrokeJoin.Round))
        drawPath(rightEar, color = INK_COLOR, style = Stroke(width = 1.3f, join = StrokeJoin.Round))
    } else {
        drawOval(appearance.skinBase, Offset(centerX - 18f, 52f), Size(5f, 8f))
        drawOval(appearance.skinBase, Offset(centerX + 13f, 52f), Size(5f, 8f))
        drawOval(INK_COLOR, Offset(centerX - 18f, 52f), Size(5f, 8f), style = Stroke(width = 1.2f))
        drawOval(INK_COLOR, Offset(centerX + 13f, 52f), Size(5f, 8f), style = Stroke(width = 1.2f))
    }
}

private fun DrawScope.drawFrierenEyesAndFace(
    centerX: Float,
    gender: CharacterGender,
    appearance: RaceAppearance,
) {
    val eyeY = 55.5f
    val eyeOffsets = listOf(centerX - 6.6f, centerX + 6.6f)
    val eyeH = if (gender == CharacterGender.FEMININO) 6.4f else 5.4f

    eyeOffsets.forEach { ex ->
        // Esclera
        drawOval(
            color = Color.White,
            topLeft = Offset(ex - 3.9f, eyeY - eyeH * 0.5f),
            size = Size(7.8f, eyeH),
        )
        // Íris com gradiente estilo anime
        drawOval(
            brush = Brush.verticalGradient(
                colors = listOf(appearance.eyeColor, appearance.eyeLight),
                startY = eyeY - eyeH * 0.45f,
                endY = eyeY + eyeH * 0.45f,
            ),
            topLeft = Offset(ex - 2.6f, eyeY - eyeH * 0.44f),
            size = Size(5.2f, eyeH * 0.88f),
        )
        // Pupila e duplo reflexo luminoso
        drawCircle(INK_COLOR, radius = 1.4f, center = Offset(ex, eyeY))
        drawCircle(Color.White, radius = 1.15f, center = Offset(ex - 1.1f, eyeY - 1.3f))
        drawCircle(Color.White.copy(alpha = 0.85f), radius = 0.65f, center = Offset(ex + 1.1f, eyeY + 1.2f))

        // Cílios superiores expressivos
        val lash = Path().apply {
            moveTo(ex - 4.3f, eyeY - eyeH * 0.25f)
            quadraticTo(ex, eyeY - eyeH * 0.68f, ex + 4.3f, eyeY - eyeH * 0.25f)
        }
        drawPath(lash, color = INK_COLOR, style = Stroke(width = if (gender == CharacterGender.FEMININO) 1.8f else 1.5f, cap = StrokeCap.Round))

        // Sobrancelha fina
        drawLine(
            color = appearance.hairShadow,
            start = Offset(ex - 3.6f, eyeY - eyeH * 0.95f),
            end = Offset(ex + 3.6f, eyeY - eyeH * 1.0f),
            strokeWidth = 1.1f,
            cap = StrokeCap.Round,
        )
    }

    // Rubor suave nas bochechas
    drawOval(Color(0x38E57A7A), Offset(centerX - 12f, 60.5f), Size(5.5f, 2.8f))
    drawOval(Color(0x38E57A7A), Offset(centerX + 6.5f, 60.5f), Size(5.5f, 2.8f))

    // Nariz minimalista anime + sorriso calmo
    drawLine(appearance.skinShadow, Offset(centerX, 60.5f), Offset(centerX - 0.8f, 63.0f), strokeWidth = 1.1f, cap = StrokeCap.Round)
    val smile = Path().apply {
        moveTo(centerX - 3.2f, 67.4f)
        quadraticTo(centerX, 69.2f, centerX + 3.4f, 67.2f)
    }
    drawPath(smile, color = INK_COLOR.copy(alpha = 0.85f), style = Stroke(width = 1.2f, cap = StrokeCap.Round))

    // Presas discretas de Orc nobre
    if (appearance.hasTusks) {
        val leftTusk = Path().apply {
            moveTo(centerX - 3.6f, 68.0f)
            lineTo(centerX - 2.6f, 65.2f)
            lineTo(centerX - 1.6f, 68.0f)
            close()
        }
        val rightTusk = Path().apply {
            moveTo(centerX + 1.6f, 68.0f)
            lineTo(centerX + 2.6f, 65.2f)
            lineTo(centerX + 3.6f, 68.0f)
            close()
        }
        drawPath(leftTusk, color = Color(0xFFFFFBF2))
        drawPath(rightTusk, color = Color(0xFFFFFBF2))
        drawPath(leftTusk, color = INK_COLOR, style = Stroke(width = 0.8f))
        drawPath(rightTusk, color = INK_COLOR, style = Stroke(width = 0.8f))
    }
}

private fun DrawScope.drawDwarfBeard(centerX: Float, appearance: RaceAppearance) {
    val beard = Path().apply {
        moveTo(centerX - 13.5f, 64f)
        quadraticTo(centerX - 12f, 84f, centerX - 6f, 92f)
        lineTo(centerX, 98f)
        lineTo(centerX + 6f, 92f)
        quadraticTo(centerX + 12f, 84f, centerX + 13.5f, 64f)
        quadraticTo(centerX, 74f, centerX - 13.5f, 64f)
        close()
    }
    drawPath(beard, color = appearance.hairBase)
    drawLine(Color(0xFFE0B253), Offset(centerX - 5f, 88f), Offset(centerX + 5f, 88f), strokeWidth = 2.2f)
    drawPath(beard, color = INK_COLOR, style = Stroke(width = 1.3f, join = StrokeJoin.Round))
}

private fun DrawScope.drawHairBackLayer(
    centerX: Float,
    appearance: RaceAppearance,
    jerseyStyle: JerseyVisualStyle,
) {
    when (appearance.hairStyle) {
        HairStyleKind.ELF_FEMALE_LONG -> {
            val hair = Path().apply {
                moveTo(centerX - 18f, 44f)
                cubicTo(centerX - 30f, 74f, centerX - 34f, 108f, centerX - 24f, 130f)
                quadraticTo(centerX, 122f, centerX + 22f, 126f)
                cubicTo(centerX + 28f, 96f, centerX + 24f, 66f, centerX + 17f, 44f)
                close()
            }
            drawPath(hair, color = appearance.hairShadow)
            drawPath(hair, color = INK_COLOR, style = Stroke(width = 1.4f))
        }

        HairStyleKind.DWARF_FEMALE_TWIN_BRAIDS -> {
            listOf(centerX - 18f to -1f, centerX + 18f to 1f).forEach { (bx, dir) ->
                for (i in 0 until 4) {
                    val cy = 66f + i * 9.5f
                    drawOval(appearance.hairBase, Offset(bx + dir * i * 1.4f - 4.5f, cy), Size(9f, 11f))
                    drawOval(INK_COLOR, Offset(bx + dir * i * 1.4f - 4.5f, cy), Size(9f, 11f), style = Stroke(width = 1.2f))
                }
                drawLine(Color(0xFFE0B253), Offset(bx + dir * 4f - 4f, 104f), Offset(bx + dir * 4f + 4f, 104f), strokeWidth = 2.2f)
            }
        }

        HairStyleKind.ORC_MALE_PONYTAIL,
        HairStyleKind.ORC_FEMALE_HIGH_PONYTAIL,
        HairStyleKind.HUMAN_FEMALE_RIBBON_PONYTAIL,
        -> {
            val pony = Path().apply {
                moveTo(centerX - 12f, 42f)
                cubicTo(centerX - 34f, 44f, centerX - 44f, 66f, centerX - 38f, 90f)
                quadraticTo(centerX - 24f, 76f, centerX - 14f, 62f)
                close()
            }
            drawPath(pony, color = appearance.hairBase)
            drawPath(pony, color = INK_COLOR, style = Stroke(width = 1.4f))
            if (appearance.hairStyle == HairStyleKind.HUMAN_FEMALE_RIBBON_PONYTAIL) {
                drawCircle(jerseyStyle.accentColor, radius = 3.5f, center = Offset(centerX - 16f, 44f))
            }
        }

        else -> {
            // Volume traseiro curto/médio
            drawOval(appearance.hairShadow, Offset(centerX - 19f, 34f), Size(38f, 34f))
        }
    }
}

private fun DrawScope.drawHairFrontLayer(
    centerX: Float,
    appearance: RaceAppearance,
    helmetCode: String,
) {
    val showsFullCrown = helmetCode == "helmet_diadema_elfica"
    if (showsFullCrown) {
        val crownHair = Path().apply {
            moveTo(centerX - 17f, 49f)
            cubicTo(centerX - 18f, 29f, centerX + 18f, 29f, centerX + 17f, 49f)
            close()
        }
        drawPath(crownHair, color = appearance.hairBase)
        drawPath(crownHair, color = INK_COLOR, style = Stroke(width = 1.4f))
    }

    // Franja estilo anime (mechas recortadas sobre a testa)
    val bangs = Path().apply {
        moveTo(centerX - 16.5f, 45f)
        lineTo(centerX - 13f, 54f)
        lineTo(centerX - 9f, 45f)
        lineTo(centerX - 4f, 53f)
        lineTo(centerX + 1f, 44f)
        lineTo(centerX + 6f, 53.5f)
        lineTo(centerX + 10.5f, 45.5f)
        lineTo(centerX + 15f, 54f)
        lineTo(centerX + 16.5f, 44f)
        quadraticTo(centerX, 34f, centerX - 16.5f, 45f)
        close()
    }
    drawPath(bangs, color = appearance.hairBase)
    // Brilho delicado estilo anime na franja
    drawArc(
        color = appearance.hairHighlight.copy(alpha = 0.65f),
        startAngle = 205f,
        sweepAngle = 130f,
        useCenter = false,
        topLeft = Offset(centerX - 11f, 39f),
        size = Size(22f, 8f),
        style = Stroke(width = 1.6f, cap = StrokeCap.Round),
    )
    drawPath(bangs, color = INK_COLOR, style = Stroke(width = 1.25f, join = StrokeJoin.Round))
}

private fun DrawScope.drawEquippedHeadgear(
    centerX: Float,
    helmetStyle: HelmetVisualStyle,
    helmetCode: String,
) {
    when (helmetCode) {
        "helmet_diadema_elfica" -> {
            // Diadema élfica prateada + pedra turquesa na testa
            val band = Path().apply {
                moveTo(centerX - 15.5f, 42.5f)
                quadraticTo(centerX, 46.5f, centerX + 15.5f, 42.5f)
            }
            drawPath(band, color = helmetStyle.primaryColor, style = Stroke(width = 2.8f, cap = StrokeCap.Round))
            drawPath(band, color = INK_COLOR, style = Stroke(width = 0.9f))
            val gem = Path().apply {
                moveTo(centerX, 39f)
                lineTo(centerX + 3.6f, 44f)
                lineTo(centerX, 49f)
                lineTo(centerX - 3.6f, 44f)
                close()
            }
            drawPath(gem, color = helmetStyle.accentColor)
            drawPath(gem, color = INK_COLOR, style = Stroke(width = 1.0f))
        }

        else -> {
            // Casco aero road bike sobre a cabeça
            val shell = Path().apply {
                moveTo(centerX - 18.5f, 44.5f)
                cubicTo(centerX - 19f, 23f, centerX + 20f, 23f, centerX + 20.5f, 43.5f)
                quadraticTo(centerX + 2f, 47.5f, centerX - 18.5f, 44.5f)
                close()
            }
            drawPath(
                path = shell,
                brush = Brush.verticalGradient(
                    colors = listOf(helmetStyle.primaryColor, helmetStyle.primaryColor.darken(0.18f)),
                    startY = 24f,
                    endY = 47f,
                ),
            )
            // Faixa de acento e entradas de ar aerodinâmicas
            drawLine(
                color = helmetStyle.accentColor,
                start = Offset(centerX - 15f, 41.5f),
                end = Offset(centerX + 17f, 41.0f),
                strokeWidth = 2.4f,
                cap = StrokeCap.Round,
            )
            // Aberturas de ventilação
            drawRoundRect(
                color = INK_COLOR.copy(alpha = 0.65f),
                topLeft = Offset(centerX - 11f, 33f),
                size = Size(8f, 3.5f),
                cornerRadius = CornerRadius(2f, 2f),
            )
            drawRoundRect(
                color = INK_COLOR.copy(alpha = 0.65f),
                topLeft = Offset(centerX + 2f, 33f),
                size = Size(9f, 3.5f),
                cornerRadius = CornerRadius(2f, 2f),
            )
            drawPath(shell, color = INK_COLOR, style = Stroke(width = 1.6f, join = StrokeJoin.Round))

            // Detalhes exclusivos de cada capacete
            when (helmetCode) {
                "helmet_coroa_tormenta" -> {
                    // Asas douradas laterais
                    val leftWing = Path().apply {
                        moveTo(centerX - 16f, 39f)
                        lineTo(centerX - 27f, 27f)
                        lineTo(centerX - 20f, 38f)
                        lineTo(centerX - 25f, 42f)
                        close()
                    }
                    val rightWing = Path().apply {
                        moveTo(centerX + 16f, 39f)
                        lineTo(centerX + 27f, 27f)
                        lineTo(centerX + 20f, 38f)
                        lineTo(centerX + 25f, 42f)
                        close()
                    }
                    drawPath(leftWing, color = helmetStyle.accentColor)
                    drawPath(rightWing, color = helmetStyle.accentColor)
                    drawPath(leftWing, color = INK_COLOR, style = Stroke(width = 1.1f))
                    drawPath(rightWing, color = INK_COLOR, style = Stroke(width = 1.1f))
                }

                "helmet_astral_celeste" -> {
                    // Viseira aero translúcida azul-celeste + estrelas
                    val visor = Path().apply {
                        moveTo(centerX - 14f, 44f)
                        quadraticTo(centerX, 49f, centerX + 15f, 44f)
                        lineTo(centerX + 13f, 51f)
                        quadraticTo(centerX, 53.5f, centerX - 12f, 51f)
                        close()
                    }
                    drawPath(visor, color = Color(0x887BD3FF))
                    drawPath(visor, color = helmetStyle.accentColor, style = Stroke(width = 1.0f))
                    drawCircle(Color(0xFFFFF4C2), radius = 1.6f, center = Offset(centerX, 30f))
                }

                "helmet_elmo_obsidiana" -> {
                    // Linha geométrica rúnica dourada no topo
                    drawLine(helmetStyle.accentColor, Offset(centerX - 6f, 29f), Offset(centerX + 6f, 29f), strokeWidth = 1.8f, cap = StrokeCap.Round)
                }
            }

            // Alça fina do capacete no queixo
            drawLine(INK_COLOR.copy(alpha = 0.65f), Offset(centerX - 13f, 45f), Offset(centerX - 9f, 67f), strokeWidth = 1.0f)
            drawLine(INK_COLOR.copy(alpha = 0.65f), Offset(centerX + 13f, 45f), Offset(centerX + 9f, 67f), strokeWidth = 1.0f)
        }
    }
}

private fun DrawScope.drawRoadBikeForeground(bikeStyle: RoadBikeCanvasStyle) {
    val rearHub = Offset(164f, 185f)
    val frontHub = Offset(286f, 185f)
    val wheelRadius = 32f
    val bb = Offset(214f, 187f)
    val seatCluster = Offset(197f, 134f)
    val headTop = Offset(268f, 131f)
    val headBottom = Offset(272f, 146f)

    // 1. Rodas aero (traseira e dianteira)
    listOf(rearHub, frontHub).forEach { hub ->
        // Pneu externo + sidewall (tan-wall ou preto)
        drawCircle(Color(0xFF1F1E22), radius = wheelRadius + 2.2f, center = hub, style = Stroke(width = 3.6f))
        drawCircle(bikeStyle.tireSidewall, radius = wheelRadius - 0.2f, center = hub, style = Stroke(width = 1.8f))
        // Aro perfil alto de carbono
        drawCircle(bikeStyle.rimColor, radius = wheelRadius - bikeStyle.rimDepth * 0.52f, center = hub, style = Stroke(width = bikeStyle.rimDepth))
        // Grafismos sutis no aro
        for (deg in listOf(20f, 140f, 260f)) {
            drawArc(
                color = bikeStyle.accentDecal.copy(alpha = 0.85f),
                startAngle = deg,
                sweepAngle = 28f,
                useCenter = false,
                topLeft = Offset(hub.x - (wheelRadius - bikeStyle.rimDepth * 0.52f), hub.y - (wheelRadius - bikeStyle.rimDepth * 0.52f)),
                size = Size((wheelRadius - bikeStyle.rimDepth * 0.52f) * 2f, (wheelRadius - bikeStyle.rimDepth * 0.52f) * 2f),
                style = Stroke(width = 1.6f, cap = StrokeCap.Round),
            )
        }
        // Raios finos
        for (i in 0 until 12) {
            val rad = (i * 30.0) * PI / 180.0
            val innerR = wheelRadius - bikeStyle.rimDepth
            drawLine(
                color = Color(0xFF55535C),
                start = hub,
                end = Offset(hub.x + (cos(rad) * innerR).toFloat(), hub.y + (sin(rad) * innerR).toFloat()),
                strokeWidth = 0.7f,
            )
        }
        // Rotor de freio a disco + cubo
        drawCircle(Color(0xFFC8CDD4), radius = 8.2f, center = hub, style = Stroke(width = 1.8f))
        drawCircle(Color(0xFF42464D), radius = 3.8f, center = hub)
    }

    // 2. Cassete traseiro, corrente e câmbio
    drawCircle(Color(0xFF9EA5AE), radius = 9.5f, center = rearHub)
    drawCircle(Color(0xFF6B727A), radius = 5.5f, center = rearHub)
    drawLine(Color(0xFF4B4E54), Offset(rearHub.x, rearHub.y - 8f), Offset(bb.x, bb.y - 10f), strokeWidth = 1.4f)
    drawLine(Color(0xFF4B4E54), Offset(rearHub.x + 2f, rearHub.y + 9f), Offset(bb.x, bb.y + 10f), strokeWidth = 1.4f)

    // 3. Caramanholas (garrafas aero no triângulo central)
    rotate(degrees = -16f, pivot = Offset(211f, 166f)) {
        drawRoundRect(bikeStyle.bottleColor, Offset(206f, 154f), Size(9f, 20f), CornerRadius(3f, 3f))
        drawRect(bikeStyle.bottleAccent, Offset(206f, 161f), Size(9f, 3.2f))
        drawRoundRect(INK_COLOR, Offset(206f, 154f), Size(9f, 20f), CornerRadius(3f, 3f), style = Stroke(width = 1.1f))
    }
    rotate(degrees = 40f, pivot = Offset(234f, 166f)) {
        drawRoundRect(bikeStyle.bottleColor, Offset(229f, 154f), Size(9f, 20f), CornerRadius(3f, 3f))
        drawRect(bikeStyle.bottleAccent, Offset(229f, 161f), Size(9f, 3.2f))
        drawRoundRect(INK_COLOR, Offset(229f, 154f), Size(9f, 20f), CornerRadius(3f, 3f), style = Stroke(width = 1.1f))
    }

    // 4. Quadro Aero de Carbono (cor, pintura e grafismos da Road Bike equipada!)
    // Chainstay + Dropped seatstay
    drawTube(rearHub, bb, width = 3.4f, color = bikeStyle.frameSecondary)
    drawTube(rearHub, Offset(seatCluster.x - 1f, seatCluster.y + 9f), width = 3.2f, color = bikeStyle.frameSecondary)
    // Seat tube + Top tube + Down tube + Head tube
    drawTube(bb, seatCluster, width = 5.4f, color = bikeStyle.framePrimary)
    drawTube(seatCluster, headTop, width = 5.0f, color = bikeStyle.framePrimary)
    drawTube(bb, headBottom, width = 6.8f, color = bikeStyle.framePrimary)
    drawTube(headTop, headBottom, width = 6.2f, color = bikeStyle.framePrimary)
    // Garfo aero
    drawTube(headBottom, frontHub, width = 5.2f, color = bikeStyle.frameSecondary)

    // Grafismo temático sobre o down tube e top tube
    drawLine(
        color = bikeStyle.accentDecal,
        start = Offset(bb.x + 8f, bb.y - 8f),
        end = Offset(headBottom.x - 7f, headBottom.y + 5f),
        strokeWidth = if (bikeStyle.motif == BikeMotifKind.DWARVEN_RUNES) 2.6f else 2.0f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = bikeStyle.frameHighlight.copy(alpha = 0.7f),
        start = Offset(seatCluster.x + 4f, seatCluster.y - 1f),
        end = Offset(headTop.x - 4f, headTop.y - 1f),
        strokeWidth = 1.2f,
    )

    // 5. Canote + Selim aero
    drawTube(seatCluster, Offset(191f, 117f), width = 3.6f, color = Color(0xFF2B2A30))
    val saddle = Path().apply {
        moveTo(178f, 115f)
        quadraticTo(192f, 118.5f, 206f, 116f)
        lineTo(203f, 119.5f)
        lineTo(180f, 119.5f)
        close()
    }
    drawPath(saddle, color = bikeStyle.saddleColor)
    drawPath(saddle, color = INK_COLOR, style = Stroke(width = 1.2f, join = StrokeJoin.Round))

    // 6. Mesa + Guidão Drop Bar + Fita + Manetes STI
    drawTube(headTop, Offset(266f, 123f), width = 4.0f, color = Color(0xFF2B2A30))
    drawTube(Offset(266f, 123f), Offset(283f, 123f), width = 4.0f, color = Color(0xFF2B2A30))
    val dropBar = Path().apply {
        moveTo(281f, 123f)
        cubicTo(298f, 123f, 299f, 143f, 281f, 144f)
        lineTo(274f, 143f)
    }
    drawPath(dropBar, color = INK_COLOR, style = Stroke(width = 5.4f, cap = StrokeCap.Round))
    drawPath(dropBar, color = bikeStyle.barTape, style = Stroke(width = 3.4f, cap = StrokeCap.Round))
    // Manete STI
    drawLine(Color(0xFF242328), Offset(288f, 122f), Offset(292f, 114f), strokeWidth = 3.2f, cap = StrokeCap.Round)
    drawLine(Color(0xFFB7BCC4), Offset(292f, 124f), Offset(296f, 136f), strokeWidth = 1.6f, cap = StrokeCap.Round)

    // 7. Pedivela e coroa metálica
    drawCircle(Color(0xFF32343B), radius = 11.2f, center = bb)
    drawCircle(bikeStyle.accentDecal.copy(alpha = 0.7f), radius = 8.4f, center = bb, style = Stroke(width = 1.4f))
    drawCircle(Color(0xFF5D616A), radius = 4.2f, center = bb)
    drawLine(Color(0xFF25272C), bb, Offset(bb.x + 15f, bb.y + 8f), strokeWidth = 3.4f, cap = StrokeCap.Round)
}

private fun DrawScope.drawTube(
    start: Offset,
    end: Offset,
    width: Float,
    color: Color,
) {
    drawLine(INK_COLOR, start, end, strokeWidth = width + 2.2f, cap = StrokeCap.Round)
    drawLine(color, start, end, strokeWidth = width, cap = StrokeCap.Round)
}

private fun DrawScope.drawFrontAuraParticles(auraType: AuraVisualType) {
    when (auraType) {
        AuraVisualType.NONE -> Unit
        AuraVisualType.FRIEREN_PETALS -> {
            val petals = listOf(
                Triple(36f, 52f, -25f),
                Triple(86f, 34f, 22f),
                Triple(212f, 44f, 35f),
                Triple(312f, 76f, -18f),
                Triple(56f, 142f, 30f),
                Triple(298f, 148f, -28f),
                Triple(246f, 94f, 14f),
                Triple(164f, 68f, -12f),
            )
            petals.forEachIndexed { idx, (px, py, deg) ->
                val color = if (idx % 2 == 0) Color(0xDD9AD0FF) else Color(0xEEF9FCFF)
                rotate(degrees = deg, pivot = Offset(px, py)) {
                    drawOval(color = color, topLeft = Offset(px - 6f, py - 2.6f), size = Size(12f, 5.2f))
                }
            }
        }

        AuraVisualType.FORGE_EMBERS -> {
            val embers = listOf(
                Triple(42f, 168f, 3.0f),
                Triple(82f, 134f, 2.2f),
                Triple(196f, 152f, 2.6f),
                Triple(278f, 118f, 2.8f),
                Triple(326f, 162f, 2.4f),
                Triple(238f, 62f, 1.9f),
                Triple(62f, 74f, 2.1f),
            )
            embers.forEach { (ex, ey, r) ->
                drawCircle(Color(0x55FF8826), radius = r * 2.5f, center = Offset(ex, ey))
                drawCircle(Color(0xF0FFE599), radius = r, center = Offset(ex, ey))
            }
        }

        AuraVisualType.CELESTIAL_MANA -> {
            val wisps = listOf(
                Offset(46f, 74f),
                Offset(102f, 48f),
                Offset(232f, 56f),
                Offset(316f, 108f),
                Offset(64f, 164f),
                Offset(264f, 138f),
            )
            wisps.forEach { c ->
                drawCircle(Color(0x4562D8FF), radius = 10f, center = c)
                drawCircle(Color(0xE8D8F8FF), radius = 3.2f, center = c)
            }
        }

        AuraVisualType.STARDUST_GOLD -> {
            val stars = listOf(
                Triple(48f, 48f, 6.5f),
                Triple(96f, 108f, 4.8f),
                Triple(222f, 44f, 7.2f),
                Triple(312f, 92f, 5.6f),
                Triple(262f, 146f, 4.6f),
                Triple(72f, 168f, 5.2f),
            )
            stars.forEach { (sx, sy, r) ->
                drawCircle(Color(0x45FFD966), radius = r * 1.5f, center = Offset(sx, sy))
                for (i in 0 until 4) {
                    val rad = i * 45.0 * PI / 180.0
                    val dx = (cos(rad) * r).toFloat()
                    val dy = (sin(rad) * r).toFloat()
                    drawLine(
                        color = Color(0xF5FFF5C0),
                        start = Offset(sx - dx, sy - dy),
                        end = Offset(sx + dx, sy + dy),
                        strokeWidth = 1.3f,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

private fun Color.darken(factor: Float): Color {
    val keep = (1f - factor).coerceIn(0f, 1f)
    return Color(
        red = red * keep,
        green = green * keep,
        blue = blue * keep,
        alpha = alpha,
    )
}
