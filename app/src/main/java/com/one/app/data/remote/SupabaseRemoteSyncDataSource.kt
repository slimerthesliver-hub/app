package com.one.app.data.remote

import com.one.app.domain.LocalCharacterRecord
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivitySummaryCalculator
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.TrackPoint
import com.one.app.domain.progression.AchievementProgress
import com.one.app.domain.progression.ActivityProgressionOutcome
import com.one.app.domain.progression.CharacterProgression
import com.one.app.domain.progression.QuestProgress
import com.one.app.domain.progression.RemoteProgressionSnapshot
import com.one.app.domain.sync.PostGisRouteFormatter
import com.one.app.domain.sync.RemoteActivityBundle
import com.one.app.domain.sync.RemoteCharacterDto
import com.one.app.domain.sync.RemoteSyncDataSource
import com.one.app.domain.sync.RemoteSyncException
import com.one.app.domain.sync.SyncErrorKind
import com.one.app.domain.sync.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Cliente HTTP PostgREST/RPC para sincronização idempotente com Supabase (PostgreSQL + PostGIS).
 */
class SupabaseRemoteSyncDataSource(
    private val config: SupabaseConfig,
    private val httpClient: OkHttpClient,
) : RemoteSyncDataSource {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override suspend fun upsertCharacter(
        accessToken: String,
        record: LocalCharacterRecord,
    ): RemoteCharacterDto = withContext(Dispatchers.IO) {
        ensureConfigured()
        val userId = record.userId
            ?: throw RemoteSyncException(SyncErrorKind.PERMANENT, "Character userId is required for sync")

        val payload = json.encodeToString(
            CharacterUpsertRequest(
                userId = userId,
                clientId = record.clientId,
                name = record.character.name,
                raceKey = record.character.race.storageKey,
                updatedAt = IsoTimestampCodec.formatEpochMillis(
                    record.updatedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis(),
                ),
            ),
        )
        val request = Request.Builder()
            .url("${config.normalizedBaseUrl}/rest/v1/characters?on_conflict=user_id")
            .header("apikey", config.publishableKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Prefer", "resolution=merge-duplicates,return=representation")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val body = executeForBody(request)
        val list = json.decodeFromString<List<CharacterRowResponse>>(body)
        val first = list.firstOrNull()
            ?: throw RemoteSyncException(SyncErrorKind.TRANSIENT, "Empty character response from Supabase")
        first.toDto()
    }

    override suspend fun fetchCharacter(accessToken: String): RemoteCharacterDto? =
        withContext(Dispatchers.IO) {
            ensureConfigured()
            val request = Request.Builder()
                .url("${config.normalizedBaseUrl}/rest/v1/characters?select=client_id,user_id,name,race_key,updated_at&limit=1")
                .header("apikey", config.publishableKey)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val body = executeForBody(request)
            val list = json.decodeFromString<List<CharacterRowResponse>>(body)
            list.firstOrNull()?.toDto()
        }

    override suspend fun pushActivityWithPoints(
        accessToken: String,
        session: ActivitySession,
        points: List<TrackPoint>,
    ): String = withContext(Dispatchers.IO) {
        ensureConfigured()
        val route = ActivitySummaryCalculator.buildRoute(session.type, points)
        val routeWkt = PostGisRouteFormatter.toMultiLineStringWkt(route)
        val validPoints = ActivitySummaryCalculator.filterValidPoints(points, session.type)

        val rpcPayload = SyncActivityRpcRequest(
            clientId = session.clientId,
            activityType = session.type.storageKey,
            startedAt = IsoTimestampCodec.formatEpochMillis(session.startedAtMillis),
            endedAt = IsoTimestampCodec.formatEpochMillis(session.endedAtMillis ?: session.startedAtMillis),
            activeDurationMs = session.activeDurationMillis,
            totalDistanceM = session.totalDistanceMeters,
            averageSpeedMps = session.averageSpeedMps,
            maxSpeedMps = session.maxSpeedMps,
            averagePaceSecPerKm = session.averagePaceSecondsPerKm,
            validPointCount = validPoints.size,
            routeWkt = routeWkt,
            points = validPoints.mapIndexed { index, pt ->
                RpcTrackPointItem(
                    pointIndex = index,
                    segmentIndex = pt.segmentIndex,
                    latitude = pt.latitude,
                    longitude = pt.longitude,
                    recordedAt = IsoTimestampCodec.formatEpochMillis(pt.timestampMillis),
                    accuracyM = pt.accuracyMeters,
                    speedMps = pt.speedMetersPerSecond,
                )
            },
        )

        val request = Request.Builder()
            .url("${config.normalizedBaseUrl}/rest/v1/rpc/sync_activity_with_points")
            .header("apikey", config.publishableKey)
            .header("Authorization", "Bearer $accessToken")
            .post(json.encodeToString(rpcPayload).toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val body = executeForBody(request)
        body.trim().trim('"')
    }

    override suspend fun fetchActivitiesWithPoints(accessToken: String): List<RemoteActivityBundle> =
        withContext(Dispatchers.IO) {
            ensureConfigured()
            val selectQuery =
                "id,client_id,user_id,activity_type,status,started_at,ended_at,active_duration_ms," +
                    "total_distance_m,average_speed_mps,max_speed_mps,average_pace_sec_per_km," +
                    "valid_point_count,updated_at," +
                    "activity_track_points(point_index,segment_index,latitude,longitude,recorded_at,accuracy_m,speed_mps)"
            val request = Request.Builder()
                .url("${config.normalizedBaseUrl}/rest/v1/activities?select=$selectQuery&order=started_at.desc")
                .header("apikey", config.publishableKey)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val body = executeForBody(request)
            val rows = json.decodeFromString<List<ActivityWithPointsResponse>>(body)

            val ledgerByActivityId = runCatching {
                val ledgerBody = executeForBody(
                    Request.Builder()
                        .url("${config.normalizedBaseUrl}/rest/v1/xp_ledger?source_type=eq.activity&select=source_id,xp_amount,reason_code")
                        .header("apikey", config.publishableKey)
                        .header("Authorization", "Bearer $accessToken")
                        .get()
                        .build(),
                )
                json.decodeFromString<List<ActivityXpLedgerRow>>(ledgerBody)
                    .associateBy { it.sourceId }
            }.getOrDefault(emptyMap())

            rows.mapNotNull { row -> row.toBundle(ledgerByActivityId[row.id]) }
        }

    override suspend fun processActivityProgression(
        accessToken: String,
        clientId: String,
        timezoneOffsetMinutes: Int,
    ): ActivityProgressionOutcome = withContext(Dispatchers.IO) {
        ensureConfigured()
        val payload = ProcessProgressionRpcRequest(
            clientId = clientId,
            tzOffsetMinutes = timezoneOffsetMinutes,
        )
        val request = Request.Builder()
            .url("${config.normalizedBaseUrl}/rest/v1/rpc/process_activity_progression")
            .header("apikey", config.publishableKey)
            .header("Authorization", "Bearer $accessToken")
            .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val body = executeForBody(request)
        val parsed = json.decodeFromString<ProcessProgressionRpcResponse>(body)
        ActivityProgressionOutcome(
            activityXp = parsed.activityXp,
            bonusXp = parsed.bonusXp,
            reasonCode = parsed.reasonCode,
            previousLevel = parsed.previousLevel,
            newLevel = parsed.newLevel,
            totalXp = parsed.totalXp,
            leveledUp = parsed.leveledUp,
            completedQuestCodes = parsed.completedQuests,
            unlockedAchievementCodes = parsed.unlockedAchievements,
        )
    }

    override suspend fun fetchProgressionSnapshot(accessToken: String): RemoteProgressionSnapshot =
        withContext(Dispatchers.IO) {
            ensureConfigured()
            val progBody = executeForBody(
                Request.Builder()
                    .url("${config.normalizedBaseUrl}/rest/v1/character_progression?select=total_xp,level,updated_at&limit=1")
                    .header("apikey", config.publishableKey)
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build(),
            )
            val progRow = json.decodeFromString<List<CharacterProgressionRow>>(progBody).firstOrNull()
            val progression = if (progRow != null) {
                CharacterProgression(
                    totalXp = progRow.totalXp,
                    level = progRow.level,
                    updatedAtMillis = IsoTimestampCodec.parseToEpochMillis(progRow.updatedAt) ?: 0L,
                )
            } else {
                CharacterProgression()
            }

            val questCatalogBody = executeForBody(
                Request.Builder()
                    .url("${config.normalizedBaseUrl}/rest/v1/quest_catalog?select=code,title,description,target_value,reward_xp,unit_label,sort_order&order=sort_order.asc")
                    .header("apikey", config.publishableKey)
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build(),
            )
            val questCatalog = json.decodeFromString<List<QuestCatalogRow>>(questCatalogBody)

            val userQuestsBody = executeForBody(
                Request.Builder()
                    .url("${config.normalizedBaseUrl}/rest/v1/user_quests?select=quest_code,week_start,progress_value,target_value,completed_at&order=week_start.desc")
                    .header("apikey", config.publishableKey)
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build(),
            )
            val userQuests = json.decodeFromString<List<UserQuestRow>>(userQuestsBody)
            val latestWeekStart = userQuests.firstOrNull()?.weekStart ?: currentLocalWeekStartIso()
            val userQuestsByCode = userQuests
                .filter { it.weekStart == latestWeekStart }
                .associateBy { it.questCode }

            val quests = questCatalog.map { cat ->
                val userRow = userQuestsByCode[cat.code]
                QuestProgress(
                    code = cat.code,
                    title = cat.title,
                    description = cat.description,
                    weekStartIso = userRow?.weekStart ?: latestWeekStart,
                    progressValue = userRow?.progressValue ?: 0,
                    targetValue = userRow?.targetValue ?: cat.targetValue,
                    rewardXp = cat.rewardXp,
                    unitLabel = cat.unitLabel,
                    isCompleted = userRow?.completedAt != null,
                    sortOrder = cat.sortOrder,
                )
            }

            val achCatalogBody = executeForBody(
                Request.Builder()
                    .url("${config.normalizedBaseUrl}/rest/v1/achievement_catalog?select=code,title,description,reward_xp,sort_order&order=sort_order.asc")
                    .header("apikey", config.publishableKey)
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build(),
            )
            val achCatalog = json.decodeFromString<List<AchievementCatalogRow>>(achCatalogBody)

            val userAchBody = executeForBody(
                Request.Builder()
                    .url("${config.normalizedBaseUrl}/rest/v1/user_achievements?select=achievement_code,unlocked_at")
                    .header("apikey", config.publishableKey)
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build(),
            )
            val userAchByCode = json.decodeFromString<List<UserAchievementRow>>(userAchBody)
                .associateBy { it.achievementCode }

            val achievements = achCatalog.map { cat ->
                val unlockedRow = userAchByCode[cat.code]
                AchievementProgress(
                    code = cat.code,
                    title = cat.title,
                    description = cat.description,
                    rewardXp = cat.rewardXp,
                    isUnlocked = unlockedRow != null,
                    unlockedAtMillis = IsoTimestampCodec.parseToEpochMillis(unlockedRow?.unlockedAt),
                    sortOrder = cat.sortOrder,
                )
            }

            RemoteProgressionSnapshot(
                progression = progression,
                quests = quests,
                achievements = achievements,
            )
        }

    private fun currentLocalWeekStartIso(): String {
        val cal = java.util.Calendar.getInstance()
        cal.firstDayOfWeek = java.util.Calendar.MONDAY
        cal.set(java.util.Calendar.DAY_OF_WEEK, java.util.Calendar.MONDAY)
        return String.format(
            java.util.Locale.US,
            "%04d-%02d-%02d",
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH),
        )
    }

    private fun executeForBody(request: Request): String {
        try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) return body

                val kind = when (response.code) {
                    401, 403 -> SyncErrorKind.UNAUTHORIZED
                    408, 429, in 500..599 -> SyncErrorKind.TRANSIENT
                    else -> SyncErrorKind.PERMANENT
                }
                throw RemoteSyncException(
                    kind = kind,
                    message = "HTTP ${response.code} during remote sync",
                )
            }
        } catch (e: RemoteSyncException) {
            throw e
        } catch (e: IOException) {
            throw RemoteSyncException(
                kind = SyncErrorKind.TRANSIENT,
                message = "Network error during remote sync",
                cause = e,
            )
        }
    }

    private fun ensureConfigured() {
        if (!config.isConfigured) {
            throw RemoteSyncException(SyncErrorKind.PERMANENT, "Supabase config is missing")
        }
    }

    @Serializable
    private data class CharacterUpsertRequest(
        @SerialName("user_id") val userId: String,
        @SerialName("client_id") val clientId: String,
        val name: String,
        @SerialName("race_key") val raceKey: String,
        @SerialName("updated_at") val updatedAt: String,
    )

    @Serializable
    private data class CharacterRowResponse(
        @SerialName("client_id") val clientId: String,
        @SerialName("user_id") val userId: String,
        val name: String,
        @SerialName("race_key") val raceKey: String,
        @SerialName("updated_at") val updatedAt: String? = null,
    ) {
        fun toDto() = RemoteCharacterDto(
            clientId = clientId,
            userId = userId,
            name = name,
            raceKey = raceKey,
            updatedAtMillis = IsoTimestampCodec.parseToEpochMillis(updatedAt) ?: 0L,
        )
    }

    @Serializable
    private data class SyncActivityRpcRequest(
        @SerialName("p_client_id") val clientId: String,
        @SerialName("p_activity_type") val activityType: String,
        @SerialName("p_started_at") val startedAt: String,
        @SerialName("p_ended_at") val endedAt: String,
        @SerialName("p_active_duration_ms") val activeDurationMs: Long,
        @SerialName("p_total_distance_m") val totalDistanceM: Double,
        @SerialName("p_average_speed_mps") val averageSpeedMps: Double?,
        @SerialName("p_max_speed_mps") val maxSpeedMps: Double?,
        @SerialName("p_average_pace_sec_per_km") val averagePaceSecPerKm: Double?,
        @SerialName("p_valid_point_count") val validPointCount: Int,
        @SerialName("p_route_wkt") val routeWkt: String?,
        @SerialName("p_points") val points: List<RpcTrackPointItem>,
    )

    @Serializable
    private data class RpcTrackPointItem(
        @SerialName("point_index") val pointIndex: Int,
        @SerialName("segment_index") val segmentIndex: Int,
        val latitude: Double,
        val longitude: Double,
        @SerialName("recorded_at") val recordedAt: String,
        @SerialName("accuracy_m") val accuracyM: Float,
        @SerialName("speed_mps") val speedMps: Float?,
    )

    @Serializable
    private data class ActivityWithPointsResponse(
        val id: String = "",
        @SerialName("client_id") val clientId: String,
        @SerialName("user_id") val userId: String,
        @SerialName("activity_type") val activityType: String,
        val status: String,
        @SerialName("started_at") val startedAt: String,
        @SerialName("ended_at") val endedAt: String? = null,
        @SerialName("active_duration_ms") val activeDurationMs: Long,
        @SerialName("total_distance_m") val totalDistanceM: Double,
        @SerialName("average_speed_mps") val averageSpeedMps: Double? = null,
        @SerialName("max_speed_mps") val maxSpeedMps: Double? = null,
        @SerialName("average_pace_sec_per_km") val averagePaceSecPerKm: Double? = null,
        @SerialName("valid_point_count") val validPointCount: Int = 0,
        @SerialName("updated_at") val updatedAt: String? = null,
        @SerialName("activity_track_points") val trackPoints: List<TrackPointRowResponse> = emptyList(),
    ) {
        fun toBundle(xpLedger: ActivityXpLedgerRow? = null): RemoteActivityBundle? {
            val parsedType = runCatching { ActivityType.fromStorageKey(activityType) }.getOrNull() ?: return null
            val parsedStatus = runCatching { ActivityStatus.fromStorageKey(status) }.getOrNull() ?: return null
            val startedMs = IsoTimestampCodec.parseToEpochMillis(startedAt) ?: return null
            val endedMs = IsoTimestampCodec.parseToEpochMillis(endedAt)
            val updatedMs = IsoTimestampCodec.parseToEpochMillis(updatedAt) ?: (endedMs ?: startedMs)

            val sortedPoints = trackPoints
                .sortedBy { it.pointIndex }
                .mapNotNull { pt ->
                    val ts = IsoTimestampCodec.parseToEpochMillis(pt.recordedAt) ?: return@mapNotNull null
                    TrackPoint(
                        sessionId = 0L,
                        segmentIndex = pt.segmentIndex,
                        latitude = pt.latitude,
                        longitude = pt.longitude,
                        timestampMillis = ts,
                        accuracyMeters = pt.accuracyM,
                        speedMetersPerSecond = pt.speedMps,
                    )
                }

            val maxSegment = sortedPoints.maxOfOrNull { it.segmentIndex } ?: 0
            val session = ActivitySession(
                id = 0L,
                type = parsedType,
                status = parsedStatus,
                startedAtMillis = startedMs,
                endedAtMillis = endedMs,
                activeDurationMillis = activeDurationMs,
                lastResumedAtMillis = null,
                totalDistanceMeters = totalDistanceM,
                currentSegmentIndex = maxSegment,
                averageSpeedMps = averageSpeedMps,
                maxSpeedMps = maxSpeedMps,
                averagePaceSecondsPerKm = averagePaceSecPerKm,
                validPointCount = validPointCount,
                clientId = clientId,
                userId = userId,
                syncStatus = SyncStatus.SYNCED,
                updatedAtMillis = updatedMs,
                xpAwarded = xpLedger?.xpAmount,
                xpStatus = if (xpLedger != null) {
                    com.one.app.domain.progression.ActivityXpStatus.fromServerReasonCode(xpLedger.reasonCode)
                } else {
                    com.one.app.domain.progression.ActivityXpStatus.PENDING_VALIDATION
                },
            )
            return RemoteActivityBundle(session = session, points = sortedPoints)
        }
    }

    @Serializable
    private data class ActivityXpLedgerRow(
        @SerialName("source_id") val sourceId: String,
        @SerialName("xp_amount") val xpAmount: Int = 0,
        @SerialName("reason_code") val reasonCode: String = "AWARDED",
    )

    @Serializable
    private data class TrackPointRowResponse(
        @SerialName("point_index") val pointIndex: Int,
        @SerialName("segment_index") val segmentIndex: Int,
        val latitude: Double,
        val longitude: Double,
        @SerialName("recorded_at") val recordedAt: String,
        @SerialName("accuracy_m") val accuracyM: Float,
        @SerialName("speed_mps") val speedMps: Float? = null,
    )

    @Serializable
    private data class ProcessProgressionRpcRequest(
        @SerialName("p_client_id") val clientId: String,
        @SerialName("p_tz_offset_minutes") val tzOffsetMinutes: Int,
    )

    @Serializable
    private data class ProcessProgressionRpcResponse(
        @SerialName("activity_xp") val activityXp: Int = 0,
        @SerialName("bonus_xp") val bonusXp: Int = 0,
        @SerialName("reason_code") val reasonCode: String = "AWARDED",
        @SerialName("previous_level") val previousLevel: Int = 1,
        @SerialName("new_level") val newLevel: Int = 1,
        @SerialName("total_xp") val totalXp: Int = 0,
        @SerialName("leveled_up") val leveledUp: Boolean = false,
        @SerialName("completed_quests") val completedQuests: List<String> = emptyList(),
        @SerialName("unlocked_achievements") val unlockedAchievements: List<String> = emptyList(),
    )

    @Serializable
    private data class CharacterProgressionRow(
        @SerialName("total_xp") val totalXp: Int = 0,
        val level: Int = 1,
        @SerialName("updated_at") val updatedAt: String? = null,
    )

    @Serializable
    private data class QuestCatalogRow(
        val code: String,
        val title: String,
        val description: String,
        @SerialName("target_value") val targetValue: Int,
        @SerialName("reward_xp") val rewardXp: Int,
        @SerialName("unit_label") val unitLabel: String,
        @SerialName("sort_order") val sortOrder: Int = 0,
    )

    @Serializable
    private data class UserQuestRow(
        @SerialName("quest_code") val questCode: String,
        @SerialName("week_start") val weekStart: String,
        @SerialName("progress_value") val progressValue: Int = 0,
        @SerialName("target_value") val targetValue: Int = 1,
        @SerialName("completed_at") val completedAt: String? = null,
    )

    @Serializable
    private data class AchievementCatalogRow(
        val code: String,
        val title: String,
        val description: String,
        @SerialName("reward_xp") val rewardXp: Int,
        @SerialName("sort_order") val sortOrder: Int = 0,
    )

    @Serializable
    private data class UserAchievementRow(
        @SerialName("achievement_code") val achievementCode: String,
        @SerialName("unlocked_at") val unlockedAt: String? = null,
    )

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
