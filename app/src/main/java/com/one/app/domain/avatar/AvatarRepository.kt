package com.one.app.domain.avatar

import kotlinx.coroutines.flow.Flow

/**
 * Repositório offline-first do avatar e cosméticos do personagem.
 */
interface AvatarRepository {
    fun observeLoadout(): Flow<AvatarLoadout>
    suspend fun getLoadout(): AvatarLoadout
    fun observeOverview(): Flow<AvatarOverview>
    suspend fun saveLoadout(loadout: AvatarLoadout): AvatarSyncResult
    suspend fun refreshFromRemote(): AvatarSyncResult
    suspend fun clearLocalAvatar()
}
