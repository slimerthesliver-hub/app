package com.one.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.one.app.domain.CharacterGender
import com.one.app.domain.sync.SyncStatus

/**
 * Entidade Room para armazenar o personagem único do usuário e seus metadados de sincronização.
 */
@Entity(tableName = "characters")
data class CharacterEntity(
    @PrimaryKey
    val id: Int = SINGLE_CHARACTER_ID,
    val name: String,
    val raceKey: String,
    val createdAtEpochMillis: Long,
    @ColumnInfo(defaultValue = "''")
    val clientId: String = "",
    val userId: String? = null,
    @ColumnInfo(defaultValue = "'pending'")
    val syncStatusKey: String = SyncStatus.PENDING.storageKey,
    @ColumnInfo(defaultValue = "0")
    val updatedAtMillis: Long = 0L,
    @ColumnInfo(defaultValue = "'masculino'")
    val genderKey: String = CharacterGender.MASCULINO.storageKey,
) {
    companion object {
        const val SINGLE_CHARACTER_ID = 1
    }
}
