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
