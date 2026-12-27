package com.one.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "avatar_loadout_local")
data class AvatarLoadoutEntity(
    @PrimaryKey
    val id: Int = SINGLETON_ID,
    val roadBikeCode: String,
    val helmetCode: String,
    val jerseyCode: String,
    val auraCode: String,
    val frameCode: String,
    val titleCode: String,
    val updatedAtMillis: Long,
    val pendingSync: Boolean = false,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
