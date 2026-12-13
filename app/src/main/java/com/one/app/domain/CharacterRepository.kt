package com.one.app.domain

import kotlinx.coroutines.flow.Flow

/**
 * Contrato de persistência local do personagem único do aplicativo.
 */
interface CharacterRepository {
    fun observeCharacter(): Flow<Character?>
    suspend fun getCharacter(): Character?
    suspend fun saveCharacter(character: Character)
}
