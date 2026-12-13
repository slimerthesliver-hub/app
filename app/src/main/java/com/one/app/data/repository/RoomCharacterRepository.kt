package com.one.app.data.repository

import com.one.app.data.local.CharacterDao
import com.one.app.data.local.CharacterEntity
import com.one.app.domain.Character
import com.one.app.domain.CharacterRepository
import com.one.app.domain.Race
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Implementação de [CharacterRepository] apoiada no Room.
 */
class RoomCharacterRepository(
    private val characterDao: CharacterDao,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : CharacterRepository {

    override fun observeCharacter(): Flow<Character?> =
        characterDao.observeCharacter().map { entity -> entity?.toDomain() }

    override suspend fun getCharacter(): Character? =
        characterDao.getCharacter()?.toDomain()

    override suspend fun saveCharacter(character: Character) {
        characterDao.upsert(
            CharacterEntity(
                id = CharacterEntity.SINGLE_CHARACTER_ID,
                name = character.name,
                raceKey = character.race.storageKey,
                createdAtEpochMillis = clockMillis(),
            ),
        )
    }

    private fun CharacterEntity.toDomain(): Character =
        Character(
            name = name,
            race = Race.fromStorageKey(raceKey),
        )
}
