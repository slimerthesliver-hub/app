package com.one.app.data.remote

import com.one.app.domain.CharacterGender
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.auth.AuthRepository
import com.one.app.domain.kingdom.KingdomDetail
import com.one.app.domain.kingdom.KingdomLeaderboardEntry
import com.one.app.domain.kingdom.KingdomOverview
import com.one.app.domain.kingdom.KingdomRepository
import com.one.app.domain.kingdom.KingdomResult
import com.one.app.domain.kingdom.KingdomRoutePoint
import com.one.app.domain.kingdom.KingdomSummary
import com.one.app.domain.kingdom.KingdomTribute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.TimeZone

/**
 * Cliente HTTP autenticado para os endpoints `/api/v1/kingdoms` do backend Ktor + PostgreSQL.
 */
class BackendKingdomRepository(
    private val config: BackendConfig,
    private val httpClient: OkHttpClient,
    private val authRepository: AuthRepository,
) : KingdomRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override suspend fun fetchOverview(activityType: ActivityType?): KingdomResult<KingdomOverview> {
        val tzOffsetMinutes = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000
        val typeQuery = activityType?.let { "&activityType=${it.storageKey}" }.orEmpty()
        return executeAuthenticated(
            buildRequest = { token ->
                Request.Builder()
                    .url("${config.normalizedBaseUrl}/api/v1/kingdoms?tzOffsetMinutes=$tzOffsetMinutes$typeQuery")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
            },
            parseSuccess = { body ->
                json.decodeFromString<KingdomOverviewPayload>(body).toDomain()
            },
        )
    }

    override suspend fun fetchDetail(kingdomId: String): KingdomResult<KingdomDetail> =
        executeAuthenticated(
            buildRequest = { token ->
                Request.Builder()
                    .url("${config.normalizedBaseUrl}/api/v1/kingdoms/$kingdomId")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
            },
            parseSuccess = { body ->
                json.decodeFromString<KingdomDetailPayload>(body).toDomain()
            },
        )

    override suspend fun createKingdom(
        sourceActivityClientId: String,
        name: String,
        description: String,
    ): KingdomResult<KingdomDetail> {
        val payload = json.encodeToString(
            CreateKingdomPayload(
                sourceActivityClientId = sourceActivityClientId,
                name = name.trim(),
                description = description.trim(),
            ),
        )
        return executeAuthenticated(
            buildRequest = { token ->
                Request.Builder()
                    .url("${config.normalizedBaseUrl}/api/v1/kingdoms")
                    .header("Authorization", "Bearer $token")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
            },
            parseSuccess = { body ->
                json.decodeFromString<KingdomDetailPayload>(body).toDomain()
            },
        )
    }

    override suspend fun deleteKingdom(kingdomId: String): KingdomResult<Unit> =
        executeAuthenticated(
            buildRequest = { token ->
                Request.Builder()
                    .url("${config.normalizedBaseUrl}/api/v1/kingdoms/$kingdomId")
                    .header("Authorization", "Bearer $token")
                    .delete()
                    .build()
            },
            parseSuccess = { Unit },
        )

    private suspend fun <T> executeAuthenticated(
        buildRequest: (String) -> Request,
        parseSuccess: (String) -> T,
    ): KingdomResult<T> {
        if (!config.isConfigured) {
            return KingdomResult.Error("Endereço do servidor não configurado neste build.")
        }
        val token = authRepository.getValidAccessToken(forceRefresh = false)
            ?: return KingdomResult.NotAuthenticated

        val firstAttempt = executeOnce(buildRequest(token), parseSuccess)
        if (firstAttempt != KingdomResult.NotAuthenticated) {
            return firstAttempt
        }

        val refreshedToken = authRepository.getValidAccessToken(forceRefresh = true)
            ?: return KingdomResult.NotAuthenticated
        return executeOnce(buildRequest(refreshedToken), parseSuccess)
    }

    private suspend fun <T> executeOnce(
        request: Request,
        parseSuccess: (String) -> T,
    ): KingdomResult<T> = withContext(Dispatchers.IO) {
        try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    return@withContext runCatching { KingdomResult.Success(parseSuccess(body)) }
                        .getOrElse { KingdomResult.Error("Resposta inesperada do servidor de Reinos.") }
                }
                val err = runCatching { json.decodeFromString<ErrorPayload>(body) }.getOrNull()
                when (response.code) {
                    401, 403 -> KingdomResult.NotAuthenticated
                    408, 429, in 500..599 -> KingdomResult.NetworkError
                    else -> KingdomResult.Error(err?.message ?: "Não foi possível concluir a operação (${response.code}).")
                }
            }
        } catch (_: IOException) {
            KingdomResult.NetworkError
        }
    }

    @Serializable
    private data class CreateKingdomPayload(
        val sourceActivityClientId: String,
        val name: String,
        val description: String = "",
    )

    @Serializable
    private data class ErrorPayload(
        val error: String? = null,
        val message: String? = null,
    )

    @Serializable
    private data class KingdomRoutePointPayload(
        val pointIndex: Int,
        val latitude: Double,
        val longitude: Double,
    )

    @Serializable
    private data class KingdomSummaryPayload(
        val id: String,
        val name: String,
        val description: String = "",
        val activityType: String,
        val distanceMeters: Double,
        val isCreator: Boolean = false,
        val masterCharacterName: String? = null,
        val masterRaceKey: String? = null,
        val masterGenderKey: String? = null,
        val masterBestTimeMillis: Long? = null,
        val isCurrentUserMaster: Boolean = false,
        val currentUserBestTimeMillis: Long? = null,
        val currentUserRank: Int? = null,
        val participantCount: Int = 0,
        val createdAtMillis: Long = 0L,
    ) {
        fun toDomain(): KingdomSummary = KingdomSummary(
            id = id,
            name = name,
            description = description,
            activityType = runCatching { ActivityType.fromStorageKey(activityType) }.getOrDefault(ActivityType.RUNNING),
            distanceMeters = distanceMeters,
            isCreator = isCreator,
            masterCharacterName = masterCharacterName,
            masterRace = masterRaceKey?.let { runCatching { Race.fromStorageKey(it) }.getOrNull() },
            masterGender = CharacterGender.fromStorageKey(masterGenderKey),
            masterBestTimeMillis = masterBestTimeMillis,
            isCurrentUserMaster = isCurrentUserMaster,
            currentUserBestTimeMillis = currentUserBestTimeMillis,
            currentUserRank = currentUserRank,
            participantCount = participantCount,
            createdAtMillis = createdAtMillis,
        )
    }

    @Serializable
    private data class KingdomLeaderboardEntryPayload(
        val rank: Int,
        val characterName: String,
        val raceKey: String,
        val genderKey: String = "masculino",
        val bestTimeMillis: Long,
        val averageSpeedMps: Double = 0.0,
        val achievedAtMillis: Long = 0L,
        val isCurrentUser: Boolean = false,
        val isMaster: Boolean = false,
    ) {
        fun toDomain(): KingdomLeaderboardEntry = KingdomLeaderboardEntry(
            rank = rank,
            characterName = characterName,
            race = runCatching { Race.fromStorageKey(raceKey) }.getOrDefault(Race.HUMANO),
            gender = CharacterGender.fromStorageKey(genderKey),
            bestTimeMillis = bestTimeMillis,
            averageSpeedMps = averageSpeedMps,
            achievedAtMillis = achievedAtMillis,
            isCurrentUser = isCurrentUser,
            isMaster = isMaster,
        )
    }

    @Serializable
    private data class KingdomDetailPayload(
        val kingdom: KingdomSummaryPayload,
        val routePoints: List<KingdomRoutePointPayload> = emptyList(),
        val leaderboard: List<KingdomLeaderboardEntryPayload> = emptyList(),
    ) {
        fun toDomain(): KingdomDetail = KingdomDetail(
            kingdom = kingdom.toDomain(),
            routePoints = routePoints.map { KingdomRoutePoint(it.pointIndex, it.latitude, it.longitude) },
            leaderboard = leaderboard.map { it.toDomain() },
        )
    }

    @Serializable
    private data class KingdomTributePayload(
        val kingdomId: String,
        val kingdomName: String,
        val weekStartIso: String,
        val xpAwarded: Int,
        val cosmeticRewardCode: String? = null,
        val awardedAtMillis: Long = 0L,
    ) {
        fun toDomain(): KingdomTribute = KingdomTribute(
            kingdomId = kingdomId,
            kingdomName = kingdomName,
            weekStartIso = weekStartIso,
            xpAwarded = xpAwarded,
            cosmeticRewardCode = cosmeticRewardCode,
            awardedAtMillis = awardedAtMillis,
        )
    }

    @Serializable
    private data class KingdomOverviewPayload(
        val kingdoms: List<KingdomSummaryPayload> = emptyList(),
        val weeklyDominionXpPerKingdom: Int = 40,
        val weeklyDominionMaxKingdoms: Int = 5,
        val dominatedKingdomCount: Int = 0,
        val newlyAwardedTributeXp: Int = 0,
        val weeklyTributes: List<KingdomTributePayload> = emptyList(),
    ) {
        fun toDomain(): KingdomOverview = KingdomOverview(
            kingdoms = kingdoms.map { it.toDomain() },
            weeklyDominionXpPerKingdom = weeklyDominionXpPerKingdom,
            weeklyDominionMaxKingdoms = weeklyDominionMaxKingdoms,
            dominatedKingdomCount = dominatedKingdomCount,
            newlyAwardedTributeXp = newlyAwardedTributeXp,
            weeklyTributes = weeklyTributes.map { it.toDomain() },
        )
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
