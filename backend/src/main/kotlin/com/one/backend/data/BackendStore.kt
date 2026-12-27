package com.one.backend.data

import com.one.backend.model.ActivitySyncRequest
import com.one.backend.model.ActivityWithPointsResponse
import com.one.backend.model.AvatarOverviewResponse
import com.one.backend.model.CharacterResponse
import com.one.backend.model.CharacterUpsertRequest
import com.one.backend.model.CreateKingdomRequest
import com.one.backend.model.KingdomDetailResponse
import com.one.backend.model.KingdomOverviewResponse
import com.one.backend.model.ProcessProgressionResponse
import com.one.backend.model.ProgressionSnapshotResponse
import com.one.backend.model.UpdateAvatarLoadoutRequest

data class StoredUser(
    val id: String,
    val email: String,
    val passwordHash: String,
)

data class StoredRefreshToken(
    val tokenHash: String,
    val userId: String,
    val email: String,
    val expiresAtEpochSeconds: Long,
    val revoked: Boolean,
)

sealed class StoreException(val httpStatus: Int, val code: String, message: String) : Exception(message)
class ConflictException(code: String, message: String) : StoreException(409, code, message)
class NotFoundException(code: String, message: String) : StoreException(404, code, message)
class BadRequestException(code: String, message: String) : StoreException(400, code, message)

/**
 * Contrato de persistência do backend (implementado em PostgreSQL para produção
 * e em memória para testes rápidos de API).
 */
interface BackendStore {
    fun createUser(email: String, passwordHash: String): StoredUser
    fun findUserByEmail(email: String): StoredUser?
    fun saveRefreshToken(tokenHash: String, userId: String, expiresAtEpochSeconds: Long)
    fun findRefreshToken(tokenHash: String): StoredRefreshToken?
    fun revokeRefreshToken(tokenHash: String)
    fun revokeAllRefreshTokensForUser(userId: String)
    fun deleteUser(userId: String)

    fun upsertCharacter(userId: String, request: CharacterUpsertRequest): CharacterResponse
    fun getCharacter(userId: String): CharacterResponse?

    fun syncActivityWithPoints(userId: String, request: ActivitySyncRequest): String
    fun getActivitiesWithPoints(userId: String): List<ActivityWithPointsResponse>

    fun processActivityProgression(
        userId: String,
        clientId: String,
        tzOffsetMinutes: Int,
    ): ProcessProgressionResponse

    fun getProgressionSnapshot(userId: String, tzOffsetMinutes: Int = 0): ProgressionSnapshotResponse

    fun createKingdom(userId: String, request: CreateKingdomRequest): KingdomDetailResponse
    fun getKingdomOverview(
        userId: String,
        activityType: String? = null,
        tzOffsetMinutes: Int = 0,
    ): KingdomOverviewResponse

    fun getKingdomDetail(userId: String, kingdomId: String): KingdomDetailResponse
    fun deleteKingdom(userId: String, kingdomId: String)

    fun getAvatarOverview(userId: String): AvatarOverviewResponse
    fun updateAvatarLoadout(userId: String, request: UpdateAvatarLoadoutRequest): AvatarOverviewResponse
}
