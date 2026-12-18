package com.one.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgressionDao {
    @Query("SELECT * FROM character_progression_local WHERE id = ${CharacterProgressionEntity.SINGLE_ROW_ID} LIMIT 1")
    fun observeProgression(): Flow<CharacterProgressionEntity?>

    @Query("SELECT * FROM character_progression_local WHERE id = ${CharacterProgressionEntity.SINGLE_ROW_ID} LIMIT 1")
    suspend fun getProgression(): CharacterProgressionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgression(entity: CharacterProgressionEntity)

    @Query("SELECT * FROM user_quests_local ORDER BY sortOrder ASC, code ASC")
    fun observeQuests(): Flow<List<UserQuestEntity>>

    @Query("DELETE FROM user_quests_local")
    suspend fun clearQuests()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuests(quests: List<UserQuestEntity>)

    @Query("SELECT * FROM user_achievements_local ORDER BY sortOrder ASC, code ASC")
    fun observeAchievements(): Flow<List<UserAchievementEntity>>

    @Query("DELETE FROM user_achievements_local")
    suspend fun clearAchievements()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAchievements(achievements: List<UserAchievementEntity>)

    @Query("DELETE FROM character_progression_local")
    suspend fun clearProgression()

    @Transaction
    suspend fun replaceSnapshot(
        progression: CharacterProgressionEntity,
        quests: List<UserQuestEntity>,
        achievements: List<UserAchievementEntity>,
    ) {
        upsertProgression(progression)
        clearQuests()
        if (quests.isNotEmpty()) insertQuests(quests)
        clearAchievements()
        if (achievements.isNotEmpty()) insertAchievements(achievements)
    }

    @Transaction
    suspend fun clearAll() {
        clearProgression()
        clearQuests()
        clearAchievements()
    }
}
