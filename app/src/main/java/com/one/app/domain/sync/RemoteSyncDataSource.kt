package com.one.app.domain.sync

import com.one.app.domain.LocalCharacterRecord
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.TrackPoint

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
}
