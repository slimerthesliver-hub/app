package com.one.backend

import com.one.backend.avatar.AvatarCosmeticCatalog
import com.one.backend.data.BackendStore
import com.one.backend.data.BadRequestException
import com.one.backend.data.ConflictException
import com.one.backend.data.NotFoundException
import com.one.backend.data.StoredRefreshToken
import com.one.backend.data.StoredUser
import com.one.backend.kingdom.KingdomRules
import com.one.backend.model.AchievementProgressDto
import com.one.backend.model.ActivitySyncRequest
import com.one.backend.model.ActivityWithPointsResponse
import com.one.backend.model.AvatarLoadoutDto
import com.one.backend.model.AvatarOverviewResponse
import com.one.backend.model.CharacterProgressionDto
import com.one.backend.model.CharacterResponse
import com.one.backend.model.CharacterUpsertRequest
import com.one.backend.model.CreateKingdomRequest
import com.one.backend.model.KingdomDetailResponse
import com.one.backend.model.KingdomLeaderboardEntryDto
import com.one.backend.model.KingdomOverviewResponse
import com.one.backend.model.KingdomRoutePointDto
import com.one.backend.model.KingdomSummaryDto
import com.one.backend.model.KingdomTributeDto
import com.one.backend.model.ProcessProgressionResponse
import com.one.backend.model.ProgressionSnapshotResponse
import com.one.backend.model.QuestProgressDto
import com.one.backend.model.UpdateAvatarLoadoutRequest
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

    private data class StoredKingdom(
        val id: String,
        val creatorUserId: String,
        val sourceActivityId: String,
        val name: String,
        val description: String,
        val activityType: String,
        val distanceMeters: Double,
        val checkpoints: List<KingdomRoutePointDto>,
        var masterUserId: String?,
        var masterBestTimeMillis: Long?,
        val createdAtMillis: Long,
    )

    private data class StoredKingdomAttempt(
        val kingdomId: String,
        val userId: String,
        val bestActivityId: String,
        val bestTimeMillis: Long,
        val averageSpeedMps: Double,
        val achievedAtMillis: Long,
    )

    private data class StoredKingdomTribute(
        val userId: String,
        val kingdomId: String,
        val kingdomName: String,
        val weekStart: LocalDate,
        val xpAwarded: Int,
        val cosmeticRewardCode: String? = null,
        val awardedAtMillis: Long,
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
    private val kingdomsById = LinkedHashMap<String, StoredKingdom>()
    private val kingdomAttempts = LinkedHashMap<Pair<String, String>, StoredKingdomAttempt>()
    private val kingdomTributes = mutableListOf<StoredKingdomTribute>()
    private val avatarLoadoutByUser = LinkedHashMap<String, AvatarLoadoutDto>()
    private val unlockedCosmeticsByUser = LinkedHashMap<String, MutableSet<String>>()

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
        kingdomsById.entries.removeIf { it.value.creatorUserId == userId }
        kingdomAttempts.entries.removeIf { it.key.second == userId || it.key.first !in kingdomsById }
        kingdomTributes.removeAll { it.userId == userId || it.kingdomId !in kingdomsById }
        avatarLoadoutByUser.remove(userId)
        unlockedCosmeticsByUser.remove(userId)
        kingdomsById.values.forEach { refreshMaster(it) }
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
        if (request.points.size >= KingdomRules.MIN_KINGDOM_POINTS) {
            evaluateActivityAgainstKingdoms(userId, activityId, request.activityType, request.points)
        }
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
        settleWeeklyKingdomTributes(userId, tzOffsetMinutes)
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

    override fun createKingdom(userId: String, request: CreateKingdomRequest): KingdomDetailResponse {
        val trimmedName = request.name.trim()
        if (trimmedName.length < KingdomRules.NAME_MIN_LENGTH ||
            trimmedName.length > KingdomRules.NAME_MAX_LENGTH ||
            trimmedName.contains('\n') ||
            trimmedName.contains('\r')
        ) {
            throw BadRequestException("invalid_kingdom_name", "Nome de reino inválido.")
        }
        val trimmedDesc = request.description.trim()
        if (trimmedDesc.length > KingdomRules.DESCRIPTION_MAX_LENGTH) {
            throw BadRequestException("invalid_kingdom_description", "Descrição longa demais.")
        }
        if (kingdomsById.values.count { it.creatorUserId == userId } >= KingdomRules.MAX_KINGDOMS_PER_USER) {
            throw ConflictException("kingdom_limit_reached", "Limite de reinos criados atingido.")
        }
        val activity = activitiesByUserAndClient[userId to request.sourceActivityClientId]
            ?: throw NotFoundException("activity_not_found", "Atividade sincronizada não encontrada.")
        if (activity.totalDistanceMeters < KingdomRules.MIN_KINGDOM_DISTANCE_METERS) {
            throw BadRequestException("kingdom_route_too_short", "Rota curta demais para um reino.")
        }
        if (activity.points.size < KingdomRules.MIN_KINGDOM_POINTS) {
            throw BadRequestException("kingdom_insufficient_points", "Pontos GPS insuficientes.")
        }
        if (kingdomsById.values.any { it.creatorUserId == userId && it.sourceActivityId == activity.id }) {
            throw ConflictException("kingdom_already_exists", "Esta atividade já originou um reino.")
        }
        val endedAt = activity.endedAtMillis ?: activity.startedAtMillis
        val foundingTimeMs = activity.activeDurationMillis
            .takeIf { it >= KingdomRules.MIN_MATCH_DURATION_MS }
            ?: (endedAt - activity.startedAtMillis)
        if (foundingTimeMs < KingdomRules.MIN_MATCH_DURATION_MS) {
            throw BadRequestException("kingdom_duration_too_short", "Duração insuficiente.")
        }
        val avgSpeedMps = activity.totalDistanceMeters / (foundingTimeMs / 1_000.0)
        if (!KingdomRules.isPlausibleSpeed(activity.activityType, avgSpeedMps)) {
            throw BadRequestException("kingdom_implausible_speed", "Velocidade incompatível.")
        }

        val kingdomId = UUID.randomUUID().toString()
        val kingdom = StoredKingdom(
            id = kingdomId,
            creatorUserId = userId,
            sourceActivityId = activity.id,
            name = trimmedName,
            description = trimmedDesc,
            activityType = activity.activityType,
            distanceMeters = activity.totalDistanceMeters,
            checkpoints = KingdomRules.sampleCheckpoints(activity.points),
            masterUserId = userId,
            masterBestTimeMillis = foundingTimeMs,
            createdAtMillis = clockMillis(),
        )
        kingdomsById[kingdomId] = kingdom
        kingdomAttempts[kingdomId to userId] = StoredKingdomAttempt(
            kingdomId = kingdomId,
            userId = userId,
            bestActivityId = activity.id,
            bestTimeMillis = foundingTimeMs,
            averageSpeedMps = avgSpeedMps,
            achievedAtMillis = endedAt,
        )
        return getKingdomDetail(userId, kingdomId)
    }

    override fun getKingdomOverview(
        userId: String,
        activityType: String?,
        tzOffsetMinutes: Int,
    ): KingdomOverviewResponse {
        val normalizedType = activityType?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (normalizedType != null && normalizedType !in setOf("running", "cycling")) {
            throw BadRequestException("invalid_activity_type", "Modalidade inválida.")
        }
        val newlyAwarded = settleWeeklyKingdomTributes(userId, tzOffsetMinutes)
        val filtered = kingdomsById.values
            .filter { normalizedType == null || it.activityType == normalizedType }
            .sortedWith(compareByDescending<StoredKingdom> { it.masterUserId == userId }.thenByDescending { it.createdAtMillis })
            .map { toSummary(it, userId) }

        val dominatedCount = kingdomsById.values.count { it.masterUserId == userId }
        val tributes = kingdomTributes
            .filter { it.userId == userId }
            .sortedWith(compareByDescending<StoredKingdomTribute> { it.weekStart }.thenByDescending { it.awardedAtMillis })
            .take(20)
            .map {
                KingdomTributeDto(
                    kingdomId = it.kingdomId,
                    kingdomName = it.kingdomName,
                    weekStartIso = it.weekStart.toString(),
                    xpAwarded = it.xpAwarded,
                    cosmeticRewardCode = it.cosmeticRewardCode,
                    awardedAtMillis = it.awardedAtMillis,
                )
            }

        return KingdomOverviewResponse(
            kingdoms = filtered,
            weeklyDominionXpPerKingdom = KingdomRules.WEEKLY_DOMINION_XP_PER_KINGDOM,
            weeklyDominionMaxKingdoms = KingdomRules.WEEKLY_DOMINION_MAX_KINGDOMS,
            dominatedKingdomCount = dominatedCount,
            newlyAwardedTributeXp = newlyAwarded,
            weeklyTributes = tributes,
        )
    }

    override fun getKingdomDetail(userId: String, kingdomId: String): KingdomDetailResponse {
        val kingdom = kingdomsById[kingdomId]
            ?: throw NotFoundException("kingdom_not_found", "Reino não encontrado.")
        val orderedAttempts = kingdomAttempts.values
            .filter { it.kingdomId == kingdomId }
            .sortedWith(compareBy<StoredKingdomAttempt> { it.bestTimeMillis }.thenBy { it.achievedAtMillis })
            .take(KingdomRules.LEADERBOARD_LIMIT)

        val leaderboard = orderedAttempts.mapIndexed { idx, attempt ->
            val character = charactersByUser[attempt.userId]
            KingdomLeaderboardEntryDto(
                rank = idx + 1,
                characterName = character?.name ?: "Viajante",
                raceKey = character?.raceKey ?: "humano",
                genderKey = character?.genderKey ?: "masculino",
                bestTimeMillis = attempt.bestTimeMillis,
                averageSpeedMps = attempt.averageSpeedMps,
                achievedAtMillis = attempt.achievedAtMillis,
                isCurrentUser = attempt.userId == userId,
                isMaster = idx == 0,
            )
        }
        return KingdomDetailResponse(
            kingdom = toSummary(kingdom, userId),
            routePoints = kingdom.checkpoints,
            leaderboard = leaderboard,
        )
    }

    override fun deleteKingdom(userId: String, kingdomId: String) {
        val kingdom = kingdomsById[kingdomId]
            ?: throw NotFoundException("kingdom_not_found", "Reino não encontrado.")
        if (kingdom.creatorUserId != userId) {
            throw BadRequestException("not_kingdom_creator", "Apenas o criador pode excluir este reino.")
        }
        kingdomsById.remove(kingdomId)
        kingdomAttempts.entries.removeIf { it.key.first == kingdomId }
        kingdomTributes.removeAll { it.kingdomId == kingdomId }
    }

    override fun getAvatarOverview(userId: String): AvatarOverviewResponse {
        val loadout = avatarLoadoutByUser[userId] ?: AvatarCosmeticCatalog.defaultLoadout()
        val unlocked = unlockedCosmeticsByUser[userId].orEmpty()
        return AvatarOverviewResponse(
            freeTestMode = AvatarCosmeticCatalog.FREE_TEST_MODE,
            loadout = loadout,
            catalog = AvatarCosmeticCatalog.toCatalogDtos(unlocked),
        )
    }

    override fun updateAvatarLoadout(userId: String, request: UpdateAvatarLoadoutRequest): AvatarOverviewResponse {
        if (!AvatarCosmeticCatalog.isValidForSlot(request.roadBikeCode.trim(), AvatarCosmeticCatalog.SLOT_ROAD_BIKE)) {
            throw BadRequestException("invalid_road_bike", "Road bike cosmética inválida.")
        }
        if (!AvatarCosmeticCatalog.isValidForSlot(request.helmetCode.trim(), AvatarCosmeticCatalog.SLOT_HELMET)) {
            throw BadRequestException("invalid_helmet", "Capacete cosmético inválido.")
        }
        if (!AvatarCosmeticCatalog.isValidForSlot(request.jerseyCode.trim(), AvatarCosmeticCatalog.SLOT_JERSEY)) {
            throw BadRequestException("invalid_jersey", "Uniforme cosmético inválido.")
        }
        if (!AvatarCosmeticCatalog.isValidForSlot(request.auraCode.trim(), AvatarCosmeticCatalog.SLOT_AURA)) {
            throw BadRequestException("invalid_aura", "Aura cosmética inválida.")
        }
        if (!AvatarCosmeticCatalog.isValidForSlot(request.frameCode.trim(), AvatarCosmeticCatalog.SLOT_FRAME)) {
            throw BadRequestException("invalid_frame", "Moldura cosmética inválida.")
        }
        if (!AvatarCosmeticCatalog.isValidForSlot(request.titleCode.trim(), AvatarCosmeticCatalog.SLOT_TITLE)) {
            throw BadRequestException("invalid_title", "Título cosmético inválido.")
        }
        avatarLoadoutByUser[userId] = AvatarLoadoutDto(
            roadBikeCode = request.roadBikeCode.trim(),
            helmetCode = request.helmetCode.trim(),
            jerseyCode = request.jerseyCode.trim(),
            auraCode = request.auraCode.trim(),
            frameCode = request.frameCode.trim(),
            titleCode = request.titleCode.trim(),
            updatedAtMillis = clockMillis(),
        )
        return getAvatarOverview(userId)
    }

    private fun toSummary(kingdom: StoredKingdom, userId: String): KingdomSummaryDto {
        val ordered = kingdomAttempts.values
            .filter { it.kingdomId == kingdom.id }
            .sortedWith(compareBy<StoredKingdomAttempt> { it.bestTimeMillis }.thenBy { it.achievedAtMillis })
        val masterChar = kingdom.masterUserId?.let { charactersByUser[it] }
        val userIdx = ordered.indexOfFirst { it.userId == userId }
        val userAttempt = ordered.getOrNull(userIdx)
        return KingdomSummaryDto(
            id = kingdom.id,
            name = kingdom.name,
            description = kingdom.description,
            activityType = kingdom.activityType,
            distanceMeters = kingdom.distanceMeters,
            isCreator = kingdom.creatorUserId == userId,
            masterCharacterName = masterChar?.name,
            masterRaceKey = masterChar?.raceKey,
            masterGenderKey = masterChar?.genderKey,
            masterBestTimeMillis = kingdom.masterBestTimeMillis,
            isCurrentUserMaster = kingdom.masterUserId == userId,
            currentUserBestTimeMillis = userAttempt?.bestTimeMillis,
            currentUserRank = if (userIdx >= 0) userIdx + 1 else null,
            participantCount = ordered.size,
            createdAtMillis = kingdom.createdAtMillis,
        )
    }

    private fun evaluateActivityAgainstKingdoms(
        userId: String,
        activityId: String,
        activityType: String,
        points: List<com.one.backend.model.TrackPointPayload>,
    ) {
        for (kingdom in kingdomsById.values) {
            if (kingdom.activityType != activityType) continue
            val match = KingdomRules.matchActivityAgainstKingdom(
                activityType = activityType,
                kingdomDistanceMeters = kingdom.distanceMeters,
                checkpoints = kingdom.checkpoints,
                activityPoints = points,
            ) ?: continue

            val key = kingdom.id to userId
            val existing = kingdomAttempts[key]
            if (existing == null || match.elapsedTimeMillis < existing.bestTimeMillis) {
                kingdomAttempts[key] = StoredKingdomAttempt(
                    kingdomId = kingdom.id,
                    userId = userId,
                    bestActivityId = activityId,
                    bestTimeMillis = match.elapsedTimeMillis,
                    averageSpeedMps = match.averageSpeedMps,
                    achievedAtMillis = clockMillis(),
                )
            }
            refreshMaster(kingdom)
        }
    }

    private fun refreshMaster(kingdom: StoredKingdom) {
        val top = kingdomAttempts.values
            .filter { it.kingdomId == kingdom.id }
            .sortedWith(compareBy<StoredKingdomAttempt> { it.bestTimeMillis }.thenBy { it.achievedAtMillis })
            .firstOrNull()
        kingdom.masterUserId = top?.userId
        kingdom.masterBestTimeMillis = top?.bestTimeMillis
    }

    private fun settleWeeklyKingdomTributes(userId: String, tzOffsetMinutes: Int): Int {
        val localDay = ProgressionRules.localDayFor(clockMillis(), tzOffsetMinutes)
        val weekStart = ProgressionRules.weekStartFor(localDay)
        val alreadyCount = kingdomTributes.count { it.userId == userId && it.weekStart == weekStart }
        val remaining = (KingdomRules.WEEKLY_DOMINION_MAX_KINGDOMS - alreadyCount).coerceAtLeast(0)
        if (remaining == 0) return 0

        val eligible = kingdomsById.values
            .filter { k ->
                k.masterUserId == userId &&
                    kingdomTributes.none { it.userId == userId && it.kingdomId == k.id && it.weekStart == weekStart }
            }
            .sortedBy { it.createdAtMillis }
            .take(remaining)

        var addedXp = 0
        for (k in eligible) {
            kingdomTributes += StoredKingdomTribute(
                userId = userId,
                kingdomId = k.id,
                kingdomName = k.name,
                weekStart = weekStart,
                xpAwarded = KingdomRules.WEEKLY_DOMINION_XP_PER_KINGDOM,
                cosmeticRewardCode = null,
                awardedAtMillis = clockMillis(),
            )
            ledgerEntries += LedgerEntry(
                userId = userId,
                sourceType = "kingdom_dominion",
                sourceId = "${k.id}:$weekStart",
                xpAmount = KingdomRules.WEEKLY_DOMINION_XP_PER_KINGDOM,
                reasonCode = "KINGDOM_DOMINION",
                localDay = localDay,
            )
            addedXp += KingdomRules.WEEKLY_DOMINION_XP_PER_KINGDOM
        }
        if (addedXp > 0) {
            val current = progressionByUser[userId] ?: CharacterProgressionDto(0, 1, 0L)
            val newTotal = current.totalXp + addedXp
            progressionByUser[userId] = CharacterProgressionDto(
                totalXp = newTotal,
                level = ProgressionRules.computeLevelForXp(newTotal),
                updatedAtMillis = clockMillis(),
            )
        }
        return addedXp
    }
}
