package com.one.app.domain.kingdom

import com.one.app.domain.CharacterGender
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivityRoute
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.RouteBounds
import com.one.app.domain.activity.RouteCoordinate
import com.one.app.domain.activity.RouteSegment

data class KingdomRoutePoint(
    val pointIndex: Int,
    val latitude: Double,
    val longitude: Double,
)

data class KingdomSummary(
    val id: String,
    val name: String,
    val description: String,
    val activityType: ActivityType,
    val distanceMeters: Double,
    val isCreator: Boolean,
    val masterCharacterName: String?,
    val masterRace: Race?,
    val masterGender: CharacterGender,
    val masterBestTimeMillis: Long?,
    val isCurrentUserMaster: Boolean,
    val currentUserBestTimeMillis: Long?,
    val currentUserRank: Int?,
    val participantCount: Int,
    val createdAtMillis: Long,
)

data class KingdomLeaderboardEntry(
    val rank: Int,
    val characterName: String,
    val race: Race,
    val gender: CharacterGender,
    val bestTimeMillis: Long,
    val averageSpeedMps: Double,
    val achievedAtMillis: Long,
    val isCurrentUser: Boolean,
    val isMaster: Boolean,
)

data class KingdomTribute(
    val kingdomId: String,
    val kingdomName: String,
    val weekStartIso: String,
    val xpAwarded: Int,
    val cosmeticRewardCode: String? = null,
    val awardedAtMillis: Long,
)

data class KingdomOverview(
    val kingdoms: List<KingdomSummary>,
    val weeklyDominionXpPerKingdom: Int = 40,
    val weeklyDominionMaxKingdoms: Int = 5,
    val dominatedKingdomCount: Int = 0,
    val newlyAwardedTributeXp: Int = 0,
    val weeklyTributes: List<KingdomTribute> = emptyList(),
)

data class KingdomDetail(
    val kingdom: KingdomSummary,
    val routePoints: List<KingdomRoutePoint>,
    val leaderboard: List<KingdomLeaderboardEntry>,
) {
    /**
     * Converte os pontos do reino em [ActivityRoute] para reutilizar [RouteMapView] e o mapa em tela cheia.
     */
    fun toActivityRoute(): ActivityRoute {
        val ordered = routePoints.sortedBy { it.pointIndex }
            .map { RouteCoordinate(latitude = it.latitude, longitude = it.longitude) }
        if (ordered.isEmpty()) {
            return ActivityRoute(emptyList(), null, null, null, 0)
        }
        val bounds = RouteBounds(
            minLatitude = ordered.minOf { it.latitude },
            maxLatitude = ordered.maxOf { it.latitude },
            minLongitude = ordered.minOf { it.longitude },
            maxLongitude = ordered.maxOf { it.longitude },
        )
        return ActivityRoute(
            segments = listOf(RouteSegment(segmentIndex = 0, points = ordered)),
            startPoint = ordered.first(),
            endPoint = ordered.last(),
            bounds = bounds,
            totalPointCount = ordered.size,
        )
    }
}

sealed interface KingdomResult<out T> {
    data class Success<T>(val data: T) : KingdomResult<T>
    data object NotAuthenticated : KingdomResult<Nothing>
    data object NetworkError : KingdomResult<Nothing>
    data class Error(val message: String) : KingdomResult<Nothing>
}
