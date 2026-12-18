package com.one.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Operações de leitura, escrita e sincronização do personagem único no Room.
 */
@Dao
interface CharacterDao {
    @Query("SELECT * FROM characters WHERE id = ${CharacterEntity.SINGLE_CHARACTER_ID} LIMIT 1")
    fun observeCharacter(): Flow<CharacterEntity?>

    @Query("SELECT * FROM characters WHERE id = ${CharacterEntity.SINGLE_CHARACTER_ID} LIMIT 1")
    suspend fun getCharacter(): CharacterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(character: CharacterEntity)

    @Query(
        """
        UPDATE characters
        SET userId = :userId, syncStatusKey = 'pending', updatedAtMillis = :updatedAtMillis
        WHERE id = ${CharacterEntity.SINGLE_CHARACTER_ID} AND (userId IS NULL OR userId = '')
        """,
    )
    suspend fun bindUnassignedToUser(userId: String, updatedAtMillis: Long)

    @Query(
        """
        UPDATE characters
        SET syncStatusKey = :syncStatusKey, updatedAtMillis = :updatedAtMillis
        WHERE id = ${CharacterEntity.SINGLE_CHARACTER_ID}
        """,
    )
    suspend fun updateSyncStatus(syncStatusKey: String, updatedAtMillis: Long)

    @Query("DELETE FROM characters")
    suspend fun deleteAll()
}
