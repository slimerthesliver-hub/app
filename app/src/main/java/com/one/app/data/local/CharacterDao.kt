package com.one.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Operações de leitura e escrita do personagem único no Room.
 */
@Dao
interface CharacterDao {
    @Query("SELECT * FROM characters WHERE id = ${CharacterEntity.SINGLE_CHARACTER_ID} LIMIT 1")
    fun observeCharacter(): Flow<CharacterEntity?>

    @Query("SELECT * FROM characters WHERE id = ${CharacterEntity.SINGLE_CHARACTER_ID} LIMIT 1")
    suspend fun getCharacter(): CharacterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(character: CharacterEntity)
}
