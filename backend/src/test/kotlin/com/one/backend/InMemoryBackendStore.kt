package com.one.backend

import com.one.backend.data.BackendStore
import com.one.backend.data.BadRequestException
import com.one.backend.data.ConflictException
import com.one.backend.data.NotFoundException
import com.one.backend.data.StoredRefreshToken
import com.one.backend.data.StoredUser
import com.one.backend.model.AchievementProgressDto
import com.one.backend.model.ActivitySyncRequest
import com.one.backend.model.ActivityWithPointsResponse
import com.one.backend.model.CharacterProgressionDto
import com.one.backend.model.CharacterResponse
import com.one.backend.model.CharacterUpsertRequest
import com.one.backend.model.ProcessProgressionResponse
import com.one.backend.model.ProgressionSnapshotResponse
import com.one.backend.model.QuestProgressDto
import com.one.backend.progression.ProgressionRules
import java.time.LocalDate
import java.util.UUID
import kotlin.math.floor

/**
 * Implementação em memória de [BackendStore] para testes rápidos de ponta a ponta
 * dos endpoints HTTP do Ktor e das regras de progressão.
 */
class InMemoryBackendStore(
    private val effectiveAtMillis: Long = 1_700_000_000_000L,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : BackendStore {

    private data class LedgerEntry(
        val userId: String,
        val sourceType: String,
        val sourceId: String,
        val xpAmount: Int,
        val reasonCode: String,
        val localDay: LocalDate,
    )

    private data class QuestDef(
        val code: String,
        val title: String,
        val description: String,
        val targetValue: Int,
        val rewardXp: Int,
        val unitLabel: String,
        val sortOrder: Int,
    )

    private data class UserQuestState(
        val userId: String,
        val questCode: String,
        val weekStart: LocalDate,
        var progressValue: Int,
        val targetValue: Int,
        var completedAtMillis: Long? = null,
    )

    private data class AchievementDef(
        val code: String,
        val title: String,
        val description: String,
        val rewardXp: Int,
        val sortOrder: Int,
    )

    private val questCatalog = listOf(
        QuestDef("weekly_3_sessions", "Três Passos na Estrada", "Conclua 3 atividades válidas nesta semana.", 3, 60, "atividades", 1),
        QuestDef("weekly_60_minutes", "Marcha Constante", "Acumule 60 minutos ativos nesta semana.", 60, 80, "min", 2),
        QuestDef("weekly_both_modalities", "Explorador Completo", "Complete 1 corrida e 1 pedalada válidas na semana.", 2, 70, "modalidades", 3),
    )

    private val achievementCatalog = listOf(
        AchievementDef("first_run", "Primeira Corrida", "Conclua sua primeira corrida válida.", 30, 1),
        AchievementDef("first_ride", "Primeira Pedalada", "Conclua sua primeira pedalada válida.", 30, 2),
        AchievementDef("steady_rhythm", "Ritmo Constante", "Conclua 5 atividades válidas.", 50, 3),
        AchievementDef("traveler_25km", "Viajante das Estradas", "Acumule 25 km em atividades válidas.", 75, 4),
        AchievementDef("active_3_days", "Guardião da Semana", "Treine em 3 dias diferentes na mesma semana.", 60, 5),
    )

    private val usersByEmail = LinkedHashMap<String, StoredUser>()
    private val usersById = LinkedHashMap<String, StoredUser>()
    private val refreshTokens = LinkedHashMap<String, StoredRefreshToken>()
    private val charactersByUser = LinkedHashMap<String, CharacterResponse>()
    private val activitiesByUserAndClient = LinkedHashMap<Pair<String, String>, ActivityWithPointsResponse>()
    private val progressionByUser = LinkedHashMap<String, CharacterProgressionDto>()
    private val ledgerEntries = mutableListOf<LedgerEntry>()
    private val userQuests = LinkedHashMap<Triple<String, String, LocalDate>, UserQuestState>()
    private val userAchievements = LinkedHashMap<Pair<String, String>, Long>()

    override fun createUser(email: String, passwordHash: String): StoredUser {
        val normalized = email.trim().lowercase()
        if (usersByEmail.containsKey(normalized)) {
            throw ConflictException("email_already_exists", "Já existe uma conta cadastrada com este e-mail.")
        }
        val user = StoredUser(
            id = UUID.randomUUID().toString(),
            email = normalized,
            passwordHash = passwordHash,
        )
        usersByEmail[normalized] = user
        usersById[user.id] = user
        return user
    }

    override fun findUserByEmail(email: String): StoredUser? =
        usersByEmail[email.trim().lowercase()]

    override fun saveRefreshToken(tokenHash: String, userId: String, expiresAtEpochSeconds: Long) {
        val user = usersById[userId] ?: throw NotFoundException("user_not_found", "Usuário não encontrado.")
        refreshTokens[tokenHash] = StoredRefreshToken(
            tokenHash = tokenHash,
            userId = userId,
            email = user.email,
            expiresAtEpochSeconds = expiresAtEpochSeconds,
            revoked = false,
        )
    }

    override fun findRefreshToken(tokenHash: String): StoredRefreshToken? = refreshTokens[tokenHash]

    override fun revokeRefreshToken(tokenHash: String) {
        refreshTokens[tokenHash]?.let { existing ->
            refreshTokens[tokenHash] = existing.copy(revoked = true)
        }
    }

    override fun revokeAllRefreshTokensForUser(userId: String) {
        refreshTokens.replaceAll { _, token ->
            if (token.userId == userId) token.copy(revoked = true) else token
        }
    }

    override fun deleteUser(userId: String) {
        val removed = usersById.remove(userId)
        if (removed != null) {
            usersByEmail.remove(removed.email)
        }
        refreshTokens.entries.removeIf { it.value.userId == userId }
        charactersByUser.remove(userId)
        activitiesByUserAndClient.entries.removeIf { it.key.first == userId }
        progressionByUser.remove(userId)
        ledgerEntries.removeAll { it.userId == userId }
        userQuests.entries.removeIf { it.key.first == userId }
        userAchievements.entries.removeIf { it.key.first == userId }
    }

    override fun upsertCharacter(userId: String, request: CharacterUpsertRequest): CharacterResponse {
        val trimmedName = request.name.trim()
        if (trimmedName.isEmpty() || trimmedName.length > 20) {
            throw BadRequestException("invalid_character_name", "Nome de personagem inválido.")
        }
        if (request.raceKey !in setOf("anao", "elfo", "orc", "humano")) {
            throw BadRequestException("invalid_race", "Raça inválida.")
        }
        val normalizedGender = request.genderKey.trim().lowercase().ifEmpty { "masculino" }
        if (normalizedGender !in setOf("masculino", "feminino")) {
            throw BadRequestException("invalid_gender", "Gênero inválido.")
        }
        val saved = CharacterResponse(
            clientId = request.clientId,
            userId = userId,
            name = trimmedName,
            raceKey = request.raceKey,
            updatedAtMillis = request.updatedAtMillis.takeIf { it > 0L } ?: clockMillis(),
            genderKey = normalizedGender,
        )
        charactersByUser[userId] = saved
        return saved
    }

    override fun getCharacter(userId: String): CharacterResponse? = charactersByUser[userId]

    override fun syncActivityWithPoints(userId: String, request: ActivitySyncRequest): String {
        if (request.activityType !in setOf("running", "cycling")) {
            throw BadRequestException("invalid_activity_type", "Modalidade inválida.")
        }
        val key = userId to request.clientId
        val existing = activitiesByUserAndClient[key]
        val activityId = existing?.id ?: UUID.randomUUID().toString()
        val stored = ActivityWithPointsResponse(
            id = activityId,
            clientId = request.clientId,
            userId = userId,
            activityType = request.activityType,
            status = "completed",
            startedAtMillis = request.startedAtMillis,
            endedAtMillis = request.endedAtMillis,
            activeDurationMillis = request.activeDurationMillis,
            totalDistanceMeters = request.totalDistanceMeters,
            averageSpeedMps = request.averageSpeedMps,
            maxSpeedMps = request.maxSpeedMps,
            averagePaceSecondsPerKm = request.averagePaceSecondsPerKm,
            validPointCount = request.validPointCount,
            updatedAtMillis = clockMillis(),
            xpAwarded = existing?.xpAwarded,
            xpReasonCode = existing?.xpReasonCode,
            points = request.points.sortedBy { it.pointIndex },
        )
        activitiesByUserAndClient[key] = stored
        return activityId
    }

    override fun getActivitiesWithPoints(userId: String): List<ActivityWithPointsResponse> =
        activitiesByUserAndClient.values
            .filter { it.userId == userId }
            .sortedByDescending { it.startedAtMillis }
            .map { activity ->
                val ledger = ledgerEntries.firstOrNull {
                    it.userId == userId && it.sourceType == "activity" && it.sourceId == activity.id
                }
                activity.copy(
                    xpAwarded = ledger?.xpAmount,
                    xpReasonCode = ledger?.reasonCode,
                )
            }

    override fun processActivityProgression(
        userId: String,
        clientId: String,
        tzOffsetMinutes: Int,
    ): ProcessProgressionResponse {
        val activity = activitiesByUserAndClient[userId to clientId]
            ?: throw NotFoundException("activity_not_found", "Atividade não encontrada para o usuário autenticado.")

        val currentProg = progressionByUser.getOrPut(userId) {
            CharacterProgressionDto(totalXp = 0, level = 1, updatedAtMillis = clockMillis())
        }

        val existingLedger = ledgerEntries.firstOrNull {
            it.userId == userId && it.sourceType == "activity" && it.sourceId == activity.id
        }
        if (existingLedger != null) {
            return ProcessProgressionResponse(
                alreadyProcessed = true,
                activityXp = existingLedger.xpAmount,
                bonusXp = 0,
                reasonCode = existingLedger.reasonCode,
                previousLevel = currentProg.level,
                newLevel = currentProg.level,
                totalXp = currentProg.totalXp,
                leveledUp = false,
            )
        }

        val endedAt = activity.endedAtMillis ?: activity.startedAtMillis
        val localDay = ProgressionRules.localDayFor(activity.startedAtMillis, tzOffsetMinutes)
        val weekStart = ProgressionRules.weekStartFor(localDay)
        val pointCount = maxOf(activity.points.size, activity.validPointCount)

        val eligibleActivityIds = ledgerEntries
            .filter {
                it.userId == userId &&
                    it.sourceType == "activity" &&
                    it.reasonCode in setOf("AWARDED", "AWARDED_CAPPED", "DAILY_CAP_REACHED")
            }
            .map { it.sourceId }
            .toSet()

        val hasOverlap = activitiesByUserAndClient.values.any { other ->
            other.userId == userId &&
                other.id != activity.id &&
                other.id in eligibleActivityIds &&
                other.startedAtMillis < endedAt &&
                (other.endedAtMillis ?: other.startedAtMillis) > activity.startedAtMillis
        }

        val ineligibilityReason = ProgressionRules.validateEligibility(
            activityType = activity.activityType,
            startedAtMillis = activity.startedAtMillis,
            endedAtMillis = endedAt,
            activeDurationMillis = activity.activeDurationMillis,
            totalDistanceMeters = activity.totalDistanceMeters,
            maxSpeedMps = activity.maxSpeedMps,
            pointCount = pointCount,
            hasOverlappingEligibleActivity = hasOverlap,
            effectiveAtMillis = effectiveAtMillis,
            nowMillis = clockMillis(),
        )

        if (ineligibilityReason != null) {
            ledgerEntries += LedgerEntry(
                userId = userId,
                sourceType = "activity",
                sourceId = activity.id,
                xpAmount = 0,
                reasonCode = ineligibilityReason,
                localDay = localDay,
            )
            return ProcessProgressionResponse(
                alreadyProcessed = false,
                activityXp = 0,
                bonusXp = 0,
                reasonCode = ineligibilityReason,
                previousLevel = currentProg.level,
                newLevel = currentProg.level,
                totalXp = currentProg.totalXp,
                leveledUp = false,
            )
        }

        val usedTodayXp = ledgerEntries
            .filter { it.userId == userId && it.sourceType == "activity" && it.localDay == localDay }
            .sumOf { it.xpAmount }

        val eligibleTodayCount = ledgerEntries.count {
            it.userId == userId &&
                it.sourceType == "activity" &&
                it.localDay == localDay &&
                it.reasonCode in setOf("AWARDED", "AWARDED_CAPPED", "DAILY_CAP_REACHED")
        }

        val rawXp = ProgressionRules.calculateRawActivityXp(
            activityType = activity.activityType,
            activeDurationMillis = activity.activeDurationMillis,
            totalDistanceMeters = activity.totalDistanceMeters,
            isFirstEligibleToday = eligibleTodayCount == 0,
        )
        val (awardedXp, reasonCode) = ProgressionRules.applyDailyCap(rawXp, usedTodayXp)

        ledgerEntries += LedgerEntry(
            userId = userId,
            sourceType = "activity",
            sourceId = activity.id,
            xpAmount = awardedXp,
            reasonCode = reasonCode,
            localDay = localDay,
        )

        val nowEligibleIds = ledgerEntries
            .filter {
                it.userId == userId &&
                    it.sourceType == "activity" &&
                    it.reasonCode in setOf("AWARDED", "AWARDED_CAPPED", "DAILY_CAP_REACHED")
            }
            .map { it.sourceId }
            .toSet()

        val allEligibleActivities = activitiesByUserAndClient.values.filter {
            it.userId == userId && it.id in nowEligibleIds
        }
        val weekEntries = ledgerEntries.filter {
            it.userId == userId &&
                it.sourceType == "activity" &&
                it.sourceId in nowEligibleIds &&
                !it.localDay.isBefore(weekStart) &&
                it.localDay.isBefore(weekStart.plusDays(7))
        }
        val weekActivityIds = weekEntries.map { it.sourceId }.toSet()
        val weekActivities = allEligibleActivities.filter { it.id in weekActivityIds }

        val weekSessions = weekActivities.size
        val weekMinutes = floor(weekActivities.sumOf { it.activeDurationMillis } / 60_000.0).toInt()
        val weekModalities = weekActivities.map { it.activityType }.toSet().size
        val weekDistinctDays = weekEntries.map { it.localDay }.toSet().size

        var bonusXp = 0
        val completedQuests = mutableListOf<String>()
        val unlockedAchievements = mutableListOf<String>()

        val questProgressValues = mapOf(
            "weekly_3_sessions" to weekSessions,
            "weekly_60_minutes" to weekMinutes,
            "weekly_both_modalities" to weekModalities,
        )

        for (quest in questCatalog) {
            val rawVal = questProgressValues[quest.code] ?: 0
            val clamped = minOf(rawVal, quest.targetValue)
            val key = Triple(userId, quest.code, weekStart)
            val state = userQuests.getOrPut(key) {
                UserQuestState(userId, quest.code, weekStart, 0, quest.targetValue)
            }
            state.progressValue = clamped
            if (state.completedAtMillis == null && clamped >= quest.targetValue) {
                state.completedAtMillis = clockMillis()
                bonusXp += quest.rewardXp
                completedQuests += quest.code
                ledgerEntries += LedgerEntry(
                    userId = userId,
                    sourceType = "quest",
                    sourceId = "${quest.code}:$weekStart",
                    xpAmount = quest.rewardXp,
                    reasonCode = "QUEST_COMPLETED",
                    localDay = localDay,
                )
            }
        }

        val totalValidSessions = allEligibleActivities.size
        val totalRunningSessions = allEligibleActivities.count { it.activityType == "running" }
        val totalCyclingSessions = allEligibleActivities.count { it.activityType == "cycling" }
        val totalDistanceMeters = allEligibleActivities.sumOf { it.totalDistanceMeters }

        val achievementChecks = mapOf(
            "first_run" to (totalRunningSessions >= 1),
            "first_ride" to (totalCyclingSessions >= 1),
            "steady_rhythm" to (totalValidSessions >= 5),
            "traveler_25km" to (totalDistanceMeters >= 25_000.0),
            "active_3_days" to (weekDistinctDays >= 3),
        )

        for (ach in achievementCatalog) {
            if (achievementChecks[ach.code] == true && !userAchievements.containsKey(userId to ach.code)) {
                userAchievements[userId to ach.code] = clockMillis()
                bonusXp += ach.rewardXp
                unlockedAchievements += ach.code
                ledgerEntries += LedgerEntry(
                    userId = userId,
                    sourceType = "achievement",
                    sourceId = ach.code,
                    xpAmount = ach.rewardXp,
                    reasonCode = "ACHIEVEMENT_UNLOCKED",
                    localDay = localDay,
                )
            }
        }

        val newTotalXp = currentProg.totalXp + awardedXp + bonusXp
        val newLevel = ProgressionRules.computeLevelForXp(newTotalXp)
        progressionByUser[userId] = CharacterProgressionDto(
            totalXp = newTotalXp,
            level = newLevel,
            updatedAtMillis = clockMillis(),
        )

        return ProcessProgressionResponse(
            alreadyProcessed = false,
            activityXp = awardedXp,
            bonusXp = bonusXp,
            reasonCode = reasonCode,
            previousLevel = currentProg.level,
            newLevel = newLevel,
            totalXp = newTotalXp,
            leveledUp = newLevel > currentProg.level,
            completedQuests = completedQuests,
            unlockedAchievements = unlockedAchievements,
        )
    }

    override fun getProgressionSnapshot(userId: String, tzOffsetMinutes: Int): ProgressionSnapshotResponse {
        val prog = progressionByUser[userId] ?: CharacterProgressionDto(0, 1, 0L)
        val latestWeekStart = userQuests.values
            .filter { it.userId == userId }
            .maxOfOrNull { it.weekStart }
            ?: ProgressionRules.weekStartFor(ProgressionRules.localDayFor(clockMillis(), tzOffsetMinutes))

        val quests = questCatalog.map { def ->
            val state = userQuests[Triple(userId, def.code, latestWeekStart)]
            QuestProgressDto(
                code = def.code,
                title = def.title,
                description = def.description,
                weekStartIso = latestWeekStart.toString(),
                progressValue = state?.progressValue ?: 0,
                targetValue = state?.targetValue ?: def.targetValue,
                rewardXp = def.rewardXp,
                unitLabel = def.unitLabel,
                isCompleted = state?.completedAtMillis != null,
                sortOrder = def.sortOrder,
            )
        }

        val achievements = achievementCatalog.map { def ->
            val unlockedAt = userAchievements[userId to def.code]
            AchievementProgressDto(
                code = def.code,
                title = def.title,
                description = def.description,
                rewardXp = def.rewardXp,
                isUnlocked = unlockedAt != null,
                unlockedAtMillis = unlockedAt,
                sortOrder = def.sortOrder,
            )
        }

        return ProgressionSnapshotResponse(
            progression = prog,
            quests = quests,
            achievements = achievements,
        )
    }
}
