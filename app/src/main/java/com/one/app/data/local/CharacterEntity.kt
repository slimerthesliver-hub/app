package com.one.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Entidade Room para armazenar o personagem único do usuário.
 */
@Entity(tableName = "characters")
data class CharacterEntity(
    @PrimaryKey
    val id: Int = SINGLE_CHARACTER_ID,
    val name: String,
    val raceKey: String,
    val createdAtEpochMillis: Long,
) {
    companion object {
        const val SINGLE_CHARACTER_ID = 1
    }
}
