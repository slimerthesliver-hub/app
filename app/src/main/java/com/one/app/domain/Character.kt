package com.one.app.domain

/**
 * Representa o personagem principal criado pelo jogador.
 */
data class Character(
    val name: String,
    val race: Race,
    val gender: CharacterGender = CharacterGender.MASCULINO,
)
