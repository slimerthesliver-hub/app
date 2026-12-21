package com.one.app.domain.kingdom

import com.one.app.domain.activity.ActivityType

/**
 * Contrato de acesso aos Reinos competitivos (criação de rota, ranking Top 15 e tributo semanal).
 */
interface KingdomRepository {
    suspend fun fetchOverview(activityType: ActivityType? = null): KingdomResult<KingdomOverview>
    suspend fun fetchDetail(kingdomId: String): KingdomResult<KingdomDetail>
    suspend fun createKingdom(
        sourceActivityClientId: String,
        name: String,
        description: String,
    ): KingdomResult<KingdomDetail>

    suspend fun deleteKingdom(kingdomId: String): KingdomResult<Unit>
}
