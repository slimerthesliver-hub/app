package com.one.app.ui.character

import androidx.annotation.DrawableRes
import com.one.app.R
import com.one.app.domain.CharacterGender
import com.one.app.domain.Race

/**
 * Mapeia cada combinação de raça e gênero para sua ilustração em segundo plano.
 */
@DrawableRes
fun Race.illustrationRes(gender: CharacterGender): Int = when (this) {
    Race.ANAO -> when (gender) {
        CharacterGender.MASCULINO -> R.drawable.race_anao_masculino
        CharacterGender.FEMININO -> R.drawable.race_anao_feminino
    }

    Race.ELFO -> when (gender) {
        CharacterGender.MASCULINO -> R.drawable.race_elfo_masculino
        CharacterGender.FEMININO -> R.drawable.race_elfo_feminino
    }

    Race.ORC -> when (gender) {
        CharacterGender.MASCULINO -> R.drawable.race_orc_masculino
        CharacterGender.FEMININO -> R.drawable.race_orc_feminino
    }

    Race.HUMANO -> when (gender) {
        CharacterGender.MASCULINO -> R.drawable.race_humano_masculino
        CharacterGender.FEMININO -> R.drawable.race_humano_feminino
    }
}
