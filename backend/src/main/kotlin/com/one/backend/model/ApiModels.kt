package com.one.backend.model

import kotlinx.serialization.Serializable

@Serializable
data class ErrorResponse(
    val error: String,
    val message: String,
)

@Serializable
data class AuthCredentialsRequest(
    val email: String,
    val password: String,
)

@Serializable
data class RefreshTokenRequest(
    val refreshToken: String,
)

@Serializable
data class LogoutRequest(
    val refreshToken: String? = null,
)

@Serializable
data class AuthSessionResponse(
    val userId: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSeconds: Long,
)

@Serializable
data class CharacterUpsertRequest(
    val clientId: String,
    val name: String,
    val raceKey: String,
    val updatedAtMillis: Long,
    val genderKey: String = "masculino",
)

@Serializable
data class CharacterResponse(
    val clientId: String,
    val userId: String,
    val name: String,
    val raceKey: String,
    val updatedAtMillis: Long,
    val genderKey: String = "masculino",
)

@Serializable
data class TrackPointPayload(
    val pointIndex: Int,
    val segmentIndex: Int,
    val latitude: Double,
    val longitude: Double,
    val timestampMillis: Long,
    val accuracyMeters: Float,
    val speedMetersPerSecond: Float? = null,
)

@Serializable
data class ActivitySyncRequest(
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
data class ActivitySyncResponse(
    val activityId: String,
)

@Serializable
data class ActivityWithPointsResponse(
    val id: String,
    val clientId: String,
    val userId: String,
    val activityType: String,
    val status: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long?,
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
)

@Serializable
data class ProcessProgressionRequest(
    val tzOffsetMinutes: Int = 0,
)

@Serializable
data class ProcessProgressionResponse(
    val alreadyProcessed: Boolean,
    val activityXp: Int,
    val bonusXp: Int,
    val reasonCode: String,
    val previousLevel: Int,
    val newLevel: Int,
    val totalXp: Int,
    val leveledUp: Boolean,
    val completedQuests: List<String> = emptyList(),
    val unlockedAchievements: List<String> = emptyList(),
)

@Serializable
data class CharacterProgressionDto(
    val totalXp: Int,
    val level: Int,
    val updatedAtMillis: Long,
)

@Serializable
data class QuestProgressDto(
    val code: String,
    val title: String,
    val description: String,
    val weekStartIso: String,
    val progressValue: Int,
    val targetValue: Int,
    val rewardXp: Int,
    val unitLabel: String,
    val isCompleted: Boolean,
    val sortOrder: Int,
)

@Serializable
data class AchievementProgressDto(
    val code: String,
    val title: String,
    val description: String,
    val rewardXp: Int,
    val isUnlocked: Boolean,
    val unlockedAtMillis: Long? = null,
    val sortOrder: Int,
)

@Serializable
data class ProgressionSnapshotResponse(
    val progression: CharacterProgressionDto,
    val quests: List<QuestProgressDto>,
    val achievements: List<AchievementProgressDto>,
)

@Serializable
data class CreateKingdomRequest(
    val sourceActivityClientId: String,
    val name: String,
    val description: String = "",
)

@Serializable
data class KingdomRoutePointDto(
    val pointIndex: Int,
    val latitude: Double,
    val longitude: Double,
)

@Serializable
data class KingdomSummaryDto(
    val id: String,
    val name: String,
    val description: String,
    val activityType: String,
    val distanceMeters: Double,
    val isCreator: Boolean,
    val masterCharacterName: String?,
    val masterRaceKey: String?,
    val masterGenderKey: String?,
    val masterBestTimeMillis: Long?,
    val isCurrentUserMaster: Boolean,
    val currentUserBestTimeMillis: Long?,
    val currentUserRank: Int?,
    val participantCount: Int,
    val createdAtMillis: Long,
)

@Serializable
data class KingdomLeaderboardEntryDto(
    val rank: Int,
    val characterName: String,
    val raceKey: String,
    val genderKey: String,
    val bestTimeMillis: Long,
    val averageSpeedMps: Double,
    val achievedAtMillis: Long,
    val isCurrentUser: Boolean,
    val isMaster: Boolean,
)

@Serializable
data class KingdomDetailResponse(
    val kingdom: KingdomSummaryDto,
    val routePoints: List<KingdomRoutePointDto>,
    val leaderboard: List<KingdomLeaderboardEntryDto>,
)

@Serializable
data class KingdomTributeDto(
    val kingdomId: String,
    val kingdomName: String,
    val weekStartIso: String,
    val xpAwarded: Int,
    val cosmeticRewardCode: String? = null,
    val awardedAtMillis: Long,
)

@Serializable
data class KingdomOverviewResponse(
    val kingdoms: List<KingdomSummaryDto>,
    val weeklyDominionXpPerKingdom: Int,
    val weeklyDominionMaxKingdoms: Int,
    val dominatedKingdomCount: Int,
    val newlyAwardedTributeXp: Int,
    val weeklyTributes: List<KingdomTributeDto>,
)

@Serializable
data class AvatarLoadoutDto(
    val roadBikeCode: String,
    val helmetCode: String,
    val jerseyCode: String,
    val auraCode: String,
    val frameCode: String,
    val titleCode: String,
    val updatedAtMillis: Long = 0L,
)

@Serializable
data class UpdateAvatarLoadoutRequest(
    val roadBikeCode: String,
    val helmetCode: String,
    val jerseyCode: String,
    val auraCode: String,
    val frameCode: String,
    val titleCode: String,
)

@Serializable
data class AvatarCosmeticItemDto(
    val code: String,
    val slot: String,
    val name: String,
    val description: String,
    val rarity: String,
    val unlockSource: String,
    val isUnlocked: Boolean,
    val sortOrder: Int,
)

@Serializable
data class AvatarOverviewResponse(
    val freeTestMode: Boolean,
    val loadout: AvatarLoadoutDto,
    val catalog: List<AvatarCosmeticItemDto>,
)
