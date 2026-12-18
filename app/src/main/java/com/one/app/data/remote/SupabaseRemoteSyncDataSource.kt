package com.one.app.data.remote

import com.one.app.domain.LocalCharacterRecord
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivitySummaryCalculator
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.TrackPoint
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
                "client_id,user_id,activity_type,status,started_at,ended_at,active_duration_ms," +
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
            rows.mapNotNull { row -> row.toBundle() }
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
        fun toBundle(): RemoteActivityBundle? {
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
            )
            return RemoteActivityBundle(session = session, points = sortedPoints)
        }
    }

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

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
