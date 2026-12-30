package com.one.app.ui.avatar

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.one.app.R
import com.one.app.domain.CharacterGender
import com.one.app.domain.Race
import com.one.app.domain.avatar.CosmeticRarity

@DrawableRes
fun Race.paperDollBaseRes(gender: CharacterGender): Int = when (this) {
    Race.ANAO -> when (gender) {
        CharacterGender.MASCULINO -> R.drawable.pd_char_anao_masculino
        CharacterGender.FEMININO -> R.drawable.pd_char_anao_feminino
    }

    Race.ELFO -> when (gender) {
        CharacterGender.MASCULINO -> R.drawable.pd_char_elfo_masculino
        CharacterGender.FEMININO -> R.drawable.pd_char_elfo_feminino
    }

    Race.ORC -> when (gender) {
        CharacterGender.MASCULINO -> R.drawable.pd_char_orc_masculino
        CharacterGender.FEMININO -> R.drawable.pd_char_orc_feminino
    }

    Race.HUMANO -> when (gender) {
        CharacterGender.MASCULINO -> R.drawable.pd_char_humano_masculino
        CharacterGender.FEMININO -> R.drawable.pd_char_humano_feminino
    }
}

@DrawableRes
fun roadBikePaperDollRes(roadBikeCode: String): Int = when (roadBikeCode) {
    "bike_obsidiana_forja" -> R.drawable.pd_bike_obsidiana_forja
    "bike_esmeralda_vento" -> R.drawable.pd_bike_esmeralda_vento
    "bike_carmesim_tormenta" -> R.drawable.pd_bike_carmesim_tormenta
    else -> R.drawable.pd_bike_alvorada_marfim
}

@DrawableRes
fun cloakPaperDollRes(jerseyCode: String): Int = when (jerseyCode) {
    "jersey_forja_carmesim" -> R.drawable.pd_cloak_carmesim
    "jersey_floresta_esmeralda" -> R.drawable.pd_cloak_esmeralda
    "jersey_ouro_real" -> R.drawable.pd_cloak_ouro_real
    "jersey_noite_astral" -> R.drawable.pd_cloak_astral
    else -> R.drawable.pd_cloak_turquesa
}

@DrawableRes
fun helmetPaperDollResOrNull(helmetCode: String): Int? = when (helmetCode) {
    "helmet_aero_marfim" -> R.drawable.pd_helmet_aero_marfim
    "helmet_elmo_obsidiana" -> R.drawable.pd_helmet_elmo_obsidiana
    "helmet_coroa_tormenta" -> R.drawable.pd_helmet_coroa_tormenta
    "helmet_astral_celeste" -> R.drawable.pd_helmet_astral_celeste
    "helmet_diadema_elfica" -> null // Renderizada como tiara élfica sobre o cabelo solto
    else -> R.drawable.pd_helmet_aero_marfim
}

@DrawableRes
fun roadBikeDrawableRes(roadBikeCode: String): Int = when (roadBikeCode) {
    "bike_obsidiana_forja" -> R.drawable.bike_obsidiana_forja
    "bike_esmeralda_vento" -> R.drawable.bike_esmeralda_vento
    "bike_carmesim_tormenta" -> R.drawable.bike_carmesim_tormenta
    else -> R.drawable.bike_alvorada_marfim
}

data class JerseyVisualStyle(
    val primaryColor: Color,
    val accentColor: Color,
    val trimColor: Color,
)

fun jerseyVisualStyle(jerseyCode: String): JerseyVisualStyle = when (jerseyCode) {
    "jersey_forja_carmesim" -> JerseyVisualStyle(
        primaryColor = Color(0xFF7D242E),
        accentColor = Color(0xFFE0B45A),
        trimColor = Color(0xFFF6EDE0),
    )

    "jersey_floresta_esmeralda" -> JerseyVisualStyle(
        primaryColor = Color(0xFF1F5D47),
        accentColor = Color(0xFFCDE5D7),
        trimColor = Color(0xFFE6C87A),
    )

    "jersey_ouro_real" -> JerseyVisualStyle(
        primaryColor = Color(0xFF8C6B28),
        accentColor = Color(0xFFF6DE9B),
        trimColor = Color(0xFFFFF8E8),
    )

    "jersey_noite_astral" -> JerseyVisualStyle(
        primaryColor = Color(0xFF1E2D59),
        accentColor = Color(0xFF9AC2FF),
        trimColor = Color(0xFFEBD392),
    )

    else -> JerseyVisualStyle(
        primaryColor = Color(0xFF235D6B),
        accentColor = Color(0xFFE5C479),
        trimColor = Color(0xFFF4F1E8),
    )
}

data class FrameVisualStyle(
    val borderColor: Color,
    val innerAccentColor: Color,
    val cornerColor: Color,
    val doubleStroke: Boolean,
)

fun frameVisualStyle(frameCode: String): FrameVisualStyle = when (frameCode) {
    "frame_filigrana_elfica" -> FrameVisualStyle(
        borderColor = Color(0xFF89B7B0),
        innerAccentColor = Color(0xFFE6F3F0),
        cornerColor = Color(0xFFD5B56E),
        doubleStroke = true,
    )

    "frame_ouro_real" -> FrameVisualStyle(
        borderColor = Color(0xFFD5A645),
        innerAccentColor = Color(0xFFFFEAB0),
        cornerColor = Color(0xFFFFDF85),
        doubleStroke = true,
    )

    "frame_runica_obsidiana" -> FrameVisualStyle(
        borderColor = Color(0xFF2A262B),
        innerAccentColor = Color(0xFFD9A648),
        cornerColor = Color(0xFFECC16B),
        doubleStroke = true,
    )

    "frame_soberano_reino" -> FrameVisualStyle(
        borderColor = Color(0xFF8D1F2D),
        innerAccentColor = Color(0xFFF5CA69),
        cornerColor = Color(0xFFFFDF8E),
        doubleStroke = true,
    )

    else -> FrameVisualStyle(
        borderColor = Color(0xFF9E8D74),
        innerAccentColor = Color(0xFFD9CBB3),
        cornerColor = Color(0xFFC4B091),
        doubleStroke = false,
    )
}

enum class HelmetShapeStyle {
    AERO_HELMET,
    RUNIC_HELM,
    ELVEN_CIRCLET,
    WINGED_CROWN,
    ASTRAL_HELMET,
}

data class HelmetVisualStyle(
    val primaryColor: Color,
    val accentColor: Color,
    val shape: HelmetShapeStyle,
)

fun helmetVisualStyle(helmetCode: String): HelmetVisualStyle = when (helmetCode) {
    "helmet_elmo_obsidiana" -> HelmetVisualStyle(
        primaryColor = Color(0xFF2B2A30),
        accentColor = Color(0xFFD9A74A),
        shape = HelmetShapeStyle.RUNIC_HELM,
    )

    "helmet_diadema_elfica" -> HelmetVisualStyle(
        primaryColor = Color(0xFFDCE7EC),
        accentColor = Color(0xFF63B8A6),
        shape = HelmetShapeStyle.ELVEN_CIRCLET,
    )

    "helmet_coroa_tormenta" -> HelmetVisualStyle(
        primaryColor = Color(0xFF9A2331),
        accentColor = Color(0xFFF1C666),
        shape = HelmetShapeStyle.WINGED_CROWN,
    )

    "helmet_astral_celeste" -> HelmetVisualStyle(
        primaryColor = Color(0xFF233873),
        accentColor = Color(0xFFAED0FF),
        shape = HelmetShapeStyle.ASTRAL_HELMET,
    )

    else -> HelmetVisualStyle(
        primaryColor = Color(0xFFF3EFE4),
        accentColor = Color(0xFFD4AD5A),
        shape = HelmetShapeStyle.AERO_HELMET,
    )
}

enum class AuraVisualType {
    NONE,
    FRIEREN_PETALS,
    FORGE_EMBERS,
    CELESTIAL_MANA,
    STARDUST_GOLD,
}

fun auraVisualType(auraCode: String): AuraVisualType = when (auraCode) {
    "aura_petalas_frieren" -> AuraVisualType.FRIEREN_PETALS
    "aura_fagulhas_forja" -> AuraVisualType.FORGE_EMBERS
    "aura_mana_celeste" -> AuraVisualType.CELESTIAL_MANA
    "aura_poeira_estelar" -> AuraVisualType.STARDUST_GOLD
    else -> AuraVisualType.NONE
}

fun rarityBadgeColor(rarity: CosmeticRarity): Color = when (rarity) {
    CosmeticRarity.STARTER -> Color(0xFF64748B)
    CosmeticRarity.RARE -> Color(0xFF2563EB)
    CosmeticRarity.EPIC -> Color(0xFF7C3AED)
    CosmeticRarity.LEGENDARY -> Color(0xFFB45309)
}
