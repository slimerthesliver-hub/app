package com.one.app.domain.sync

import com.one.app.domain.LocalCharacterRecord
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.TrackPoint
import com.one.app.domain.progression.ActivityProgressionOutcome
import com.one.app.domain.progression.RemoteProgressionSnapshot

enum class SyncErrorKind {
    TRANSIENT,
    UNAUTHORIZED,
    PERMANENT,
}

class RemoteSyncException(
    val kind: SyncErrorKind,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

data class RemoteCharacterDto(
    val clientId: String,
    val userId: String,
    val name: String,
    val raceKey: String,
    val updatedAtMillis: Long,
    val genderKey: String = "masculino",
)

data class RemoteActivityBundle(
    val session: ActivitySession,
    val points: List<TrackPoint>,
)

/**
 * Contrato remoto para envio e recebimento idempotente no Supabase (PostgreSQL/PostGIS).
 */
interface RemoteSyncDataSource {
    suspend fun upsertCharacter(accessToken: String, record: LocalCharacterRecord): RemoteCharacterDto
    suspend fun fetchCharacter(accessToken: String): RemoteCharacterDto?
    suspend fun pushActivityWithPoints(
        accessToken: String,
        session: ActivitySession,
        points: List<TrackPoint>,
    ): String

    suspend fun fetchActivitiesWithPoints(accessToken: String): List<RemoteActivityBundle>

    suspend fun processActivityProgression(
        accessToken: String,
        clientId: String,
        timezoneOffsetMinutes: Int,
    ): ActivityProgressionOutcome? = null

    suspend fun fetchProgressionSnapshot(accessToken: String): RemoteProgressionSnapshot? = null
}
