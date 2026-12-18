package com.one.app.domain.progression

import kotlinx.coroutines.flow.Flow

/**
 * Cache local (Room) da progressão validada pelo backend para consulta offline.
 */
interface ProgressionRepository {
    fun observeProgression(): Flow<CharacterProgression>
    suspend fun getProgression(): CharacterProgression
    fun observeQuests(): Flow<List<QuestProgress>>
    fun observeAchievements(): Flow<List<AchievementProgress>>
    suspend fun saveProgressionSnapshot(snapshot: RemoteProgressionSnapshot)
    suspend fun saveProgression(progression: CharacterProgression)
    suspend fun clearProgression()
}
