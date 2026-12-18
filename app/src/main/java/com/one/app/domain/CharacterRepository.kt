package com.one.app.domain

import com.one.app.domain.sync.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Registro persistido do personagem contendo metadados de sincronização e vínculo com conta.
 */
data class LocalCharacterRecord(
    val character: Character,
    val clientId: String,
    val userId: String? = null,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
    val updatedAtMillis: Long = 0L,
)

/**
 * Contrato de persistência local do personagem único do aplicativo.
 */
interface CharacterRepository {
    fun observeCharacter(): Flow<Character?>
    suspend fun getCharacter(): Character?
    suspend fun saveCharacter(character: Character)

    fun observeCharacterRecord(): Flow<LocalCharacterRecord?> =
        observeCharacter().map { character ->
            character?.let { LocalCharacterRecord(character = it, clientId = "") }
        }

    suspend fun getCharacterRecord(): LocalCharacterRecord? =
        getCharacter()?.let { LocalCharacterRecord(character = it, clientId = "") }

    suspend fun upsertCharacterRecord(record: LocalCharacterRecord) {
        saveCharacter(record.character)
    }

    suspend fun bindCharacterToUser(userId: String, nowMillis: Long) = Unit

    suspend fun updateCharacterSyncStatus(status: SyncStatus, updatedAtMillis: Long) = Unit

    suspend fun clearCharacter() = Unit
}
