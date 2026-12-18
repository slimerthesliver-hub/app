package com.one.app.data.repository

import com.one.app.data.local.CharacterProgressionEntity
import com.one.app.data.local.ProgressionDao
import com.one.app.data.local.UserAchievementEntity
import com.one.app.data.local.UserQuestEntity
import com.one.app.domain.progression.AchievementProgress
import com.one.app.domain.progression.CharacterProgression
import com.one.app.domain.progression.ProgressionRepository
import com.one.app.domain.progression.QuestProgress
import com.one.app.domain.progression.RemoteProgressionSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomProgressionRepository(
    private val progressionDao: ProgressionDao,
) : ProgressionRepository {

    override fun observeProgression(): Flow<CharacterProgression> =
        progressionDao.observeProgression().map { it?.toDomain() ?: CharacterProgression() }

    override suspend fun getProgression(): CharacterProgression =
        progressionDao.getProgression()?.toDomain() ?: CharacterProgression()

    override fun observeQuests(): Flow<List<QuestProgress>> =
        progressionDao.observeQuests().map { list -> list.map { it.toDomain() } }

    override fun observeAchievements(): Flow<List<AchievementProgress>> =
        progressionDao.observeAchievements().map { list -> list.map { it.toDomain() } }

    override suspend fun saveProgressionSnapshot(snapshot: RemoteProgressionSnapshot) {
        progressionDao.replaceSnapshot(
            progression = snapshot.progression.toEntity(),
            quests = snapshot.quests.map { it.toEntity() },
            achievements = snapshot.achievements.map { it.toEntity() },
        )
    }

    override suspend fun saveProgression(progression: CharacterProgression) {
        progressionDao.upsertProgression(progression.toEntity())
    }

    override suspend fun clearProgression() {
        progressionDao.clearAll()
    }

    private fun CharacterProgressionEntity.toDomain() = CharacterProgression(
        totalXp = totalXp,
        level = level,
        updatedAtMillis = updatedAtMillis,
    )

    private fun CharacterProgression.toEntity() = CharacterProgressionEntity(
        id = CharacterProgressionEntity.SINGLE_ROW_ID,
        totalXp = totalXp,
        level = level,
        updatedAtMillis = updatedAtMillis,
    )

    private fun UserQuestEntity.toDomain() = QuestProgress(
        code = code,
        title = title,
        description = description,
        weekStartIso = weekStartIso,
        progressValue = progressValue,
        targetValue = targetValue,
        rewardXp = rewardXp,
        unitLabel = unitLabel,
        isCompleted = isCompleted,
        sortOrder = sortOrder,
    )

    private fun QuestProgress.toEntity() = UserQuestEntity(
        id = "$code:$weekStartIso",
        code = code,
        title = title,
        description = description,
        weekStartIso = weekStartIso,
        progressValue = progressValue,
        targetValue = targetValue,
        rewardXp = rewardXp,
        unitLabel = unitLabel,
        isCompleted = isCompleted,
        sortOrder = sortOrder,
    )

    private fun UserAchievementEntity.toDomain() = AchievementProgress(
        code = code,
        title = title,
        description = description,
        rewardXp = rewardXp,
        isUnlocked = isUnlocked,
        unlockedAtMillis = unlockedAtMillis,
        sortOrder = sortOrder,
    )

    private fun AchievementProgress.toEntity() = UserAchievementEntity(
        code = code,
        title = title,
        description = description,
        rewardXp = rewardXp,
        isUnlocked = isUnlocked,
        unlockedAtMillis = unlockedAtMillis,
        sortOrder = sortOrder,
    )
}
