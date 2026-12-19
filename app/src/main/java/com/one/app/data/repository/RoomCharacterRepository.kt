package com.one.app.data.repository

import com.one.app.data.local.CharacterDao
import com.one.app.data.local.CharacterEntity
import com.one.app.domain.Character
import com.one.app.domain.CharacterGender
import com.one.app.domain.CharacterRepository
import com.one.app.domain.LocalCharacterRecord
import com.one.app.domain.Race
import com.one.app.domain.sync.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Implementação de [CharacterRepository] apoiada no Room com suporte a metadados de sincronização.
 */
class RoomCharacterRepository(
    private val characterDao: CharacterDao,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val uuidGenerator: () -> String = { UUID.randomUUID().toString() },
) : CharacterRepository {

    override fun observeCharacter(): Flow<Character?> =
        characterDao.observeCharacter().map { entity -> entity?.toDomain() }

    override suspend fun getCharacter(): Character? =
        characterDao.getCharacter()?.toDomain()

    override suspend fun saveCharacter(character: Character) {
        val now = clockMillis()
        val existing = characterDao.getCharacter()
        val clientId = existing?.clientId?.takeIf { it.isNotBlank() } ?: uuidGenerator()
        characterDao.upsert(
            CharacterEntity(
                id = CharacterEntity.SINGLE_CHARACTER_ID,
                name = character.name,
                raceKey = character.race.storageKey,
                createdAtEpochMillis = existing?.createdAtEpochMillis ?: now,
                clientId = clientId,
                userId = existing?.userId,
                syncStatusKey = SyncStatus.PENDING.storageKey,
                updatedAtMillis = now,
                genderKey = character.gender.storageKey,
            ),
        )
    }

    override fun observeCharacterRecord(): Flow<LocalCharacterRecord?> =
        characterDao.observeCharacter().map { entity -> entity?.toRecord() }

    override suspend fun getCharacterRecord(): LocalCharacterRecord? =
        characterDao.getCharacter()?.toRecord()

    override suspend fun upsertCharacterRecord(record: LocalCharacterRecord) {
        val now = if (record.updatedAtMillis > 0L) record.updatedAtMillis else clockMillis()
        val existing = characterDao.getCharacter()
        characterDao.upsert(
            CharacterEntity(
                id = CharacterEntity.SINGLE_CHARACTER_ID,
                name = record.character.name,
                raceKey = record.character.race.storageKey,
                createdAtEpochMillis = existing?.createdAtEpochMillis ?: now,
                clientId = record.clientId.ifBlank { uuidGenerator() },
                userId = record.userId,
                syncStatusKey = record.syncStatus.storageKey,
                updatedAtMillis = now,
                genderKey = record.character.gender.storageKey,
            ),
        )
    }

    override suspend fun bindCharacterToUser(userId: String, nowMillis: Long) {
        characterDao.bindUnassignedToUser(userId = userId, updatedAtMillis = nowMillis)
    }

    override suspend fun updateCharacterSyncStatus(status: SyncStatus, updatedAtMillis: Long) {
        characterDao.updateSyncStatus(syncStatusKey = status.storageKey, updatedAtMillis = updatedAtMillis)
    }

    override suspend fun clearCharacter() {
        characterDao.deleteAll()
    }

    private fun CharacterEntity.toDomain(): Character =
        Character(
            name = name,
            race = Race.fromStorageKey(raceKey),
            gender = CharacterGender.fromStorageKey(genderKey),
        )

    private fun CharacterEntity.toRecord(): LocalCharacterRecord =
        LocalCharacterRecord(
            character = toDomain(),
            clientId = clientId,
            userId = userId,
            syncStatus = SyncStatus.fromStorageKey(syncStatusKey),
            updatedAtMillis = updatedAtMillis,
        )
}
