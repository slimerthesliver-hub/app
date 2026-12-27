package com.one.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AvatarDao {
    @Query("SELECT * FROM avatar_loadout_local WHERE id = ${AvatarLoadoutEntity.SINGLETON_ID} LIMIT 1")
    fun observeLoadout(): Flow<AvatarLoadoutEntity?>

    @Query("SELECT * FROM avatar_loadout_local WHERE id = ${AvatarLoadoutEntity.SINGLETON_ID} LIMIT 1")
    suspend fun getLoadout(): AvatarLoadoutEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLoadout(entity: AvatarLoadoutEntity)

    @Query("DELETE FROM avatar_loadout_local")
    suspend fun clearLoadout()
}
