package com.one.backend.kingdom

import com.one.backend.model.KingdomRoutePointDto
import com.one.backend.model.TrackPointPayload
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class KingdomMatchResult(
    val elapsedTimeMillis: Long,
    val averageSpeedMps: Double,
)

/**
 * Regras puras do servidor para criação de Reinos, validação espacial de rota,
 * ranking Top 15 e tributo semanal de domínio (+40 XP/reino, até 5 reinos/semana).
 */
object KingdomRules {
    const val MIN_KINGDOM_DISTANCE_METERS = 300.0
    const val MIN_KINGDOM_POINTS = 5
    const val MAX_KINGDOMS_PER_USER = 5
    const val MAX_CHECKPOINTS = 60
    const val LEADERBOARD_LIMIT = 15
    const val WEEKLY_DOMINION_XP_PER_KINGDOM = 40
    const val WEEKLY_DOMINION_MAX_KINGDOMS = 5
    const val MATCH_TOLERANCE_METERS = 50.0
    const val MIN_CHECKPOINT_MATCH_RATIO = 0.80
    const val MIN_MATCH_DURATION_MS = 15_000L
    const val NAME_MIN_LENGTH = 3
    const val NAME_MAX_LENGTH = 40
    const val DESCRIPTION_MAX_LENGTH = 160

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun haversineMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val radLat1 = Math.toRadians(lat1)
        val radLat2 = Math.toRadians(lat2)
        val a = sin(dLat / 2.0).pow(2) +
            cos(radLat1) * cos(radLat2) * sin(dLon / 2.0).pow(2)
        val c = 2.0 * asin(min(1.0, sqrt(a)))
        return EARTH_RADIUS_METERS * c
    }

    /**
     * Reduz a trilha GPS para até [MAX_CHECKPOINTS] pontos ordenados preservando sempre início e fim.
     */
    fun sampleCheckpoints(points: List<TrackPointPayload>): List<KingdomRoutePointDto> {
        if (points.isEmpty()) return emptyList()
        val sorted = points.sortedBy { it.pointIndex }
        if (sorted.size <= MAX_CHECKPOINTS) {
            return sorted.mapIndexed { idx, pt ->
                KingdomRoutePointDto(
                    pointIndex = idx,
                    latitude = pt.latitude,
                    longitude = pt.longitude,
                )
            }
        }

        val lastIdx = sorted.lastIndex
        val result = ArrayList<KingdomRoutePointDto>(MAX_CHECKPOINTS)
        for (i in 0 until MAX_CHECKPOINTS) {
            val sourceIdx = ((i.toDouble() * lastIdx) / (MAX_CHECKPOINTS - 1)).toInt().coerceIn(0, lastIdx)
            val pt = sorted[sourceIdx]
            result += KingdomRoutePointDto(
                pointIndex = i,
                latitude = pt.latitude,
                longitude = pt.longitude,
            )
        }
        return result
    }

    fun isPlausibleSpeed(activityType: String, averageSpeedMps: Double): Boolean = when (activityType) {
        "running" -> averageSpeedMps in 0.5..9.0
        "cycling" -> averageSpeedMps in 0.8..22.0
        else -> false
    }

    /**
     * Verifica se uma atividade percorreu a rota do reino em ordem (início -> >=80% checkpoints -> fim)
     * dentro do corredor de 50 metros, respeitando velocidade plausível anti-trapaça.
     */
    fun matchActivityAgainstKingdom(
        activityType: String,
        kingdomDistanceMeters: Double,
        checkpoints: List<KingdomRoutePointDto>,
        activityPoints: List<TrackPointPayload>,
    ): KingdomMatchResult? {
        if (checkpoints.size < MIN_KINGDOM_POINTS || activityPoints.size < MIN_KINGDOM_POINTS) {
            return null
        }

        val orderedCheckpoints = checkpoints.sortedBy { it.pointIndex }
        val orderedPoints = activityPoints.sortedBy { it.timestampMillis }
        val startCp = orderedCheckpoints.first()
        val endCp = orderedCheckpoints.last()

        // Filtro rápido por bounding box com margem (~0.001 grau ≈ 111 m)
        val marginDeg = 0.001
        val minActLat = orderedPoints.minOf { it.latitude } - marginDeg
        val maxActLat = orderedPoints.maxOf { it.latitude } + marginDeg
        val minActLng = orderedPoints.minOf { it.longitude } - marginDeg
        val maxActLng = orderedPoints.maxOf { it.longitude } + marginDeg
        if (startCp.latitude !in minActLat..maxActLat ||
            startCp.longitude !in minActLng..maxActLng ||
            endCp.latitude !in minActLat..maxActLat ||
            endCp.longitude !in minActLng..maxActLng
        ) {
            return null
        }

        var bestMatch: KingdomMatchResult? = null

        for (startIdx in orderedPoints.indices) {
            val candidateStart = orderedPoints[startIdx]
            if (haversineMeters(candidateStart.latitude, candidateStart.longitude, startCp.latitude, startCp.longitude) > MATCH_TOLERANCE_METERS) {
                continue
            }

            var cpCursor = 1
            var matchedCheckpoints = 1
            var matchedEndTime: Long? = null

            for (ptIdx in (startIdx + 1) until orderedPoints.size) {
                val pt = orderedPoints[ptIdx]
                // Avança checkpoints em ordem que o ponto atual alcança
                while (cpCursor < orderedCheckpoints.size) {
                    val cp = orderedCheckpoints[cpCursor]
                    val dist = haversineMeters(pt.latitude, pt.longitude, cp.latitude, cp.longitude)
                    if (dist <= MATCH_TOLERANCE_METERS) {
                        matchedCheckpoints++
                        cpCursor++
                        if (cpCursor == orderedCheckpoints.size) {
                            matchedEndTime = pt.timestampMillis
                        }
                    } else {
                        // Verifica se pulou 1 checkpoint intermediário mas atingiu o próximo
                        val nextCp = orderedCheckpoints.getOrNull(cpCursor + 1)
                        if (nextCp != null &&
                            haversineMeters(pt.latitude, pt.longitude, nextCp.latitude, nextCp.longitude) <= MATCH_TOLERANCE_METERS
                        ) {
                            matchedCheckpoints++
                            cpCursor += 2
                            if (cpCursor == orderedCheckpoints.size) {
                                matchedEndTime = pt.timestampMillis
                            }
                        } else {
                            break
                        }
                    }
                }
                if (matchedEndTime != null) break
            }

            // Se faltou apenas confirmar o ponto final após atingir >= 80%
            if (matchedEndTime == null && cpCursor >= orderedCheckpoints.size - 1) {
                for (ptIdx in (startIdx + 1) until orderedPoints.size) {
                    val pt = orderedPoints[ptIdx]
                    if (haversineMeters(pt.latitude, pt.longitude, endCp.latitude, endCp.longitude) <= MATCH_TOLERANCE_METERS) {
                        matchedEndTime = pt.timestampMillis
                        matchedCheckpoints = max(matchedCheckpoints, orderedCheckpoints.size)
                        break
                    }
                }
            }

            val endTime = matchedEndTime ?: continue
            val matchRatio = matchedCheckpoints.toDouble() / orderedCheckpoints.size.toDouble()
            if (matchRatio < MIN_CHECKPOINT_MATCH_RATIO) continue

            val elapsedMs = endTime - candidateStart.timestampMillis
            if (elapsedMs < MIN_MATCH_DURATION_MS) continue

            val avgSpeedMps = kingdomDistanceMeters / (elapsedMs / 1_000.0)
            if (!isPlausibleSpeed(activityType, avgSpeedMps)) continue

            val candidate = KingdomMatchResult(
                elapsedTimeMillis = elapsedMs,
                averageSpeedMps = avgSpeedMps,
            )
            if (bestMatch == null || candidate.elapsedTimeMillis < bestMatch.elapsedTimeMillis) {
                bestMatch = candidate
            }
        }

        return bestMatch
    }
}
