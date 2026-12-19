package com.one.app.domain

/**
 * Gênero narrativo/visual do personagem (sem modificadores numéricos ou vantagens de XP).
 */
enum class CharacterGender(
    val storageKey: String,
    val displayName: String,
) {
    MASCULINO(
        storageKey = "masculino",
        displayName = "Masculino",
    ),
    FEMININO(
        storageKey = "feminino",
        displayName = "Feminino",
    );

    companion object {
        fun fromStorageKey(key: String?): CharacterGender =
            entries.firstOrNull { it.storageKey == key } ?: MASCULINO
    }
}
