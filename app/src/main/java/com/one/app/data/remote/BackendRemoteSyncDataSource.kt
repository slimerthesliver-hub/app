package com.one.app.data.remote

import com.one.app.domain.LocalCharacterRecord
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivitySummaryCalculator
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.TrackPoint
import com.one.app.domain.progression.AchievementProgress
import com.one.app.domain.progression.ActivityProgressionOutcome
import com.one.app.domain.progression.ActivityXpStatus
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
 * Cliente HTTP para sincronização idempotente e progressão validada
 * contra o backend próprio (`:backend` Ktor + PostgreSQL).
 */
class BackendRemoteSyncDataSource(
    private val config: BackendConfig,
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
        val payload = json.encodeToString(
            CharacterUpsertPayload(
                clientId = record.clientId,
                name = record.character.name,
                raceKey = record.character.race.storageKey,
                genderKey = record.character.gender.storageKey,
                updatedAtMillis = record.updatedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis(),
            ),
        )
        val request = Request.Builder()
            .url("${config.normalizedBaseUrl}/api/v1/character")
            .header("Authorization", "Bearer $accessToken")
            .put(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val body = executeForBody(request)
        val parsed = json.decodeFromString<CharacterResponsePayload>(body)
        parsed.toDto()
    }

    override suspend fun fetchCharacter(accessToken: String): RemoteCharacterDto? =
        withContext(Dispatchers.IO) {
            ensureConfigured()
            val request = Request.Builder()
                .url("${config.normalizedBaseUrl}/api/v1/character")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            executeForNullableBody(request)?.let { body ->
                json.decodeFromString<CharacterResponsePayload>(body).toDto()
            }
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

        val payload = ActivitySyncPayload(
            clientId = session.clientId,
            activityType = session.type.storageKey,
            startedAtMillis = session.startedAtMillis,
            endedAtMillis = session.endedAtMillis ?: session.startedAtMillis,
            activeDurationMillis = session.activeDurationMillis,
            totalDistanceMeters = session.totalDistanceMeters,
            averageSpeedMps = session.averageSpeedMps,
            maxSpeedMps = session.maxSpeedMps,
            averagePaceSecondsPerKm = session.averagePaceSecondsPerKm,
            validPointCount = validPoints.size,
            routeWkt = routeWkt,
            points = validPoints.mapIndexed { index, pt ->
                TrackPointPayload(
                    pointIndex = index,
                    segmentIndex = pt.segmentIndex,
                    latitude = pt.latitude,
                    longitude = pt.longitude,
                    timestampMillis = pt.timestampMillis,
                    accuracyMeters = pt.accuracyMeters,
                    speedMetersPerSecond = pt.speedMetersPerSecond,
                )
            },
        )

        val request = Request.Builder()
            .url("${config.normalizedBaseUrl}/api/v1/activities/sync")
            .header("Authorization", "Bearer $accessToken")
            .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val body = executeForBody(request)
        json.decodeFromString<ActivitySyncResponsePayload>(body).activityId
    }

    override suspend fun fetchActivitiesWithPoints(accessToken: String): List<RemoteActivityBundle> =
        withContext(Dispatchers.IO) {
            ensureConfigured()
            val request = Request.Builder()
                .url("${config.normalizedBaseUrl}/api/v1/activities")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val body = executeForBody(request)
            val rows = json.decodeFromString<List<ActivityWithPointsPayload>>(body)
            rows.mapNotNull { it.toBundle() }
        }

    override suspend fun processActivityProgression(
        accessToken: String,
        clientId: String,
        timezoneOffsetMinutes: Int,
    ): ActivityProgressionOutcome = withContext(Dispatchers.IO) {
        ensureConfigured()
        val payload = ProcessProgressionPayload(tzOffsetMinutes = timezoneOffsetMinutes)
        val request = Request.Builder()
            .url("${config.normalizedBaseUrl}/api/v1/activities/$clientId/progression")
            .header("Authorization", "Bearer $accessToken")
            .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val body = executeForBody(request)
        val parsed = json.decodeFromString<ProcessProgressionResponsePayload>(body)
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
            val tzOffsetMinutes = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000
            val request = Request.Builder()
                .url("${config.normalizedBaseUrl}/api/v1/progression?tzOffsetMinutes=$tzOffsetMinutes")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val body = executeForBody(request)
            val parsed = json.decodeFromString<ProgressionSnapshotPayload>(body)
            RemoteProgressionSnapshot(
                progression = CharacterProgression(
                    totalXp = parsed.progression.totalXp,
                    level = parsed.progression.level,
                    updatedAtMillis = parsed.progression.updatedAtMillis,
                ),
                quests = parsed.quests.map { q ->
                    QuestProgress(
                        code = q.code,
                        title = q.title,
                        description = q.description,
                        weekStartIso = q.weekStartIso,
                        progressValue = q.progressValue,
                        targetValue = q.targetValue,
                        rewardXp = q.rewardXp,
                        unitLabel = q.unitLabel,
                        isCompleted = q.isCompleted,
                        sortOrder = q.sortOrder,
                    )
                },
                achievements = parsed.achievements.map { a ->
                    AchievementProgress(
                        code = a.code,
                        title = a.title,
                        description = a.description,
                        rewardXp = a.rewardXp,
                        isUnlocked = a.isUnlocked,
                        unlockedAtMillis = a.unlockedAtMillis,
                        sortOrder = a.sortOrder,
                    )
                },
            )
        }

    private fun executeForBody(request: Request): String =
        executeForNullableBody(request)
            ?: throw RemoteSyncException(SyncErrorKind.TRANSIENT, "Empty response body from backend")

    private fun executeForNullableBody(request: Request): String? {
        try {
            httpClient.newCall(request).execute().use { response ->
                if (response.code == 204) return null
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) return body

                val kind = when (response.code) {
                    401, 403 -> SyncErrorKind.UNAUTHORIZED
                    408, 429, in 500..599 -> SyncErrorKind.TRANSIENT
                    else -> SyncErrorKind.PERMANENT
                }
                throw RemoteSyncException(
                    kind = kind,
                    message = "HTTP ${response.code} during backend sync",
                )
            }
        } catch (e: RemoteSyncException) {
            throw e
        } catch (e: IOException) {
            throw RemoteSyncException(
                kind = SyncErrorKind.TRANSIENT,
                message = "Network error during backend sync",
                cause = e,
            )
        }
    }

    private fun ensureConfigured() {
        if (!config.isConfigured) {
            throw RemoteSyncException(SyncErrorKind.PERMANENT, "Backend baseUrl is not configured")
        }
    }

    @Serializable
    private data class CharacterUpsertPayload(
        val clientId: String,
        val name: String,
        val raceKey: String,
        val genderKey: String = "masculino",
        val updatedAtMillis: Long,
    )

    @Serializable
    private data class CharacterResponsePayload(
        val clientId: String,
        val userId: String,
        val name: String,
        val raceKey: String,
        val genderKey: String = "masculino",
        val updatedAtMillis: Long,
    ) {
        fun toDto() = RemoteCharacterDto(
            clientId = clientId,
            userId = userId,
            name = name,
            raceKey = raceKey,
            updatedAtMillis = updatedAtMillis,
            genderKey = genderKey,
        )
    }

    @Serializable
    private data class TrackPointPayload(
        val pointIndex: Int,
        val segmentIndex: Int,
        val latitude: Double,
        val longitude: Double,
        val timestampMillis: Long,
        val accuracyMeters: Float,
        val speedMetersPerSecond: Float? = null,
    )

    @Serializable
    private data class ActivitySyncPayload(
        val clientId: String,
        val activityType: String,
        val startedAtMillis: Long,
        val endedAtMillis: Long,
        val activeDurationMillis: Long,
        val totalDistanceMeters: Double,
        val averageSpeedMps: Double? = null,
        val maxSpeedMps: Double? = null,
        val averagePaceSecondsPerKm: Double? = null,
        val validPointCount: Int = 0,
        val routeWkt: String? = null,
        val points: List<TrackPointPayload> = emptyList(),
    )

    @Serializable
    private data class ActivitySyncResponsePayload(
        val activityId: String,
    )

    @Serializable
    private data class ActivityWithPointsPayload(
        val id: String = "",
        val clientId: String,
        val userId: String,
        val activityType: String,
        val status: String,
        val startedAtMillis: Long,
        val endedAtMillis: Long? = null,
        val activeDurationMillis: Long,
        val totalDistanceMeters: Double,
        val averageSpeedMps: Double? = null,
        val maxSpeedMps: Double? = null,
        val averagePaceSecondsPerKm: Double? = null,
        val validPointCount: Int = 0,
        val updatedAtMillis: Long,
        val xpAwarded: Int? = null,
        val xpReasonCode: String? = null,
        val points: List<TrackPointPayload> = emptyList(),
    ) {
        fun toBundle(): RemoteActivityBundle? {
            val parsedType = runCatching { ActivityType.fromStorageKey(activityType) }.getOrNull() ?: return null
            val parsedStatus = runCatching { ActivityStatus.fromStorageKey(status) }.getOrNull() ?: return null

            val sortedPoints = points
                .sortedBy { it.pointIndex }
                .map { pt ->
                    TrackPoint(
                        sessionId = 0L,
                        segmentIndex = pt.segmentIndex,
                        latitude = pt.latitude,
                        longitude = pt.longitude,
                        timestampMillis = pt.timestampMillis,
                        accuracyMeters = pt.accuracyMeters,
                        speedMetersPerSecond = pt.speedMetersPerSecond,
                    )
                }

            val maxSegment = sortedPoints.maxOfOrNull { it.segmentIndex } ?: 0
            val session = ActivitySession(
                id = 0L,
                type = parsedType,
                status = parsedStatus,
                startedAtMillis = startedAtMillis,
                endedAtMillis = endedAtMillis,
                activeDurationMillis = activeDurationMillis,
                lastResumedAtMillis = null,
                totalDistanceMeters = totalDistanceMeters,
                currentSegmentIndex = maxSegment,
                averageSpeedMps = averageSpeedMps,
                maxSpeedMps = maxSpeedMps,
                averagePaceSecondsPerKm = averagePaceSecondsPerKm,
                validPointCount = validPointCount,
                clientId = clientId,
                userId = userId,
                syncStatus = SyncStatus.SYNCED,
                updatedAtMillis = updatedAtMillis,
                xpAwarded = xpAwarded,
                xpStatus = if (xpReasonCode != null) {
                    ActivityXpStatus.fromServerReasonCode(xpReasonCode)
                } else {
                    ActivityXpStatus.PENDING_VALIDATION
                },
            )
            return RemoteActivityBundle(session = session, points = sortedPoints)
        }
    }

    @Serializable
    private data class ProcessProgressionPayload(
        val tzOffsetMinutes: Int,
    )

    @Serializable
    private data class ProcessProgressionResponsePayload(
        val alreadyProcessed: Boolean = false,
        val activityXp: Int = 0,
        val bonusXp: Int = 0,
        val reasonCode: String = "AWARDED",
        val previousLevel: Int = 1,
        val newLevel: Int = 1,
        val totalXp: Int = 0,
        val leveledUp: Boolean = false,
        val completedQuests: List<String> = emptyList(),
        val unlockedAchievements: List<String> = emptyList(),
    )

    @Serializable
    private data class CharacterProgressionPayload(
        val totalXp: Int = 0,
        val level: Int = 1,
        val updatedAtMillis: Long = 0L,
    )

    @Serializable
    private data class QuestProgressPayload(
        val code: String,
        val title: String,
        val description: String,
        val weekStartIso: String,
        val progressValue: Int = 0,
        val targetValue: Int = 1,
        val rewardXp: Int = 0,
        val unitLabel: String = "",
        val isCompleted: Boolean = false,
        val sortOrder: Int = 0,
    )

    @Serializable
    private data class AchievementProgressPayload(
        val code: String,
        val title: String,
        val description: String,
        val rewardXp: Int = 0,
        val isUnlocked: Boolean = false,
        val unlockedAtMillis: Long? = null,
        val sortOrder: Int = 0,
    )

    @Serializable
    private data class ProgressionSnapshotPayload(
        val progression: CharacterProgressionPayload,
        val quests: List<QuestProgressPayload> = emptyList(),
        val achievements: List<AchievementProgressPayload> = emptyList(),
    )

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
