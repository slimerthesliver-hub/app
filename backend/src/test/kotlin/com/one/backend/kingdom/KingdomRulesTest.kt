package com.one.backend.kingdom

import com.one.backend.model.TrackPointPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KingdomRulesTest {

    private fun buildLinearTrack(
        startMillis: Long,
        stepMillis: Long,
        count: Int = 10,
        latOffset: Double = 0.0,
    ): List<TrackPointPayload> =
        (0 until count).map { idx ->
            TrackPointPayload(
                pointIndex = idx,
                segmentIndex = 0,
                latitude = -23.5505 + latOffset + idx * 0.0005, // ~55m por passo
                longitude = -46.6333,
                timestampMillis = startMillis + idx * stepMillis,
                accuracyMeters = 6f,
                speedMetersPerSecond = 3.0f,
            )
        }

    @Test
    fun `sampleCheckpoints preserves start and end and caps at MAX_CHECKPOINTS`() {
        val raw = buildLinearTrack(startMillis = 0L, stepMillis = 1_000L, count = 120)
        val sampled = KingdomRules.sampleCheckpoints(raw)
        assertEquals(KingdomRules.MAX_CHECKPOINTS, sampled.size)
        assertEquals(raw.first().latitude, sampled.first().latitude, 1e-6)
        assertEquals(raw.last().latitude, sampled.last().latitude, 1e-6)
    }

    @Test
    fun `matchActivityAgainstKingdom matches same route and rejects off-route or implausible speed`() {
        val foundingPoints = buildLinearTrack(startMillis = 0L, stepMillis = 20_000L, count = 10)
        val checkpoints = KingdomRules.sampleCheckpoints(foundingPoints)
        val distanceMeters = 500.0

        // Mesmo percurso mais rápido (9 passos * 15s = 135s -> 3.7 m/s, plausível para corrida)
        val challengerPoints = buildLinearTrack(startMillis = 1_000_000L, stepMillis = 15_000L, count = 10)
        val match = KingdomRules.matchActivityAgainstKingdom(
            activityType = "running",
            kingdomDistanceMeters = distanceMeters,
            checkpoints = checkpoints,
            activityPoints = challengerPoints,
        )
        assertNotNull(match)
        assertEquals(135_000L, match!!.elapsedTimeMillis)
        assertTrue(match.averageSpeedMps in 3.0..4.5)

        // Rota deslocada (~550m fora do corredor) -> não deve dar match
        val offRoute = buildLinearTrack(startMillis = 2_000_000L, stepMillis = 15_000L, count = 10, latOffset = 0.005)
        assertNull(
            KingdomRules.matchActivityAgainstKingdom(
                activityType = "running",
                kingdomDistanceMeters = distanceMeters,
                checkpoints = checkpoints,
                activityPoints = offRoute,
            ),
        )

        // Velocidade de carro em corrida (9 passos * 2s = 18s para 500m -> 27.7 m/s) -> bloqueado pelo anti-trapaça
        val carSpeed = buildLinearTrack(startMillis = 3_000_000L, stepMillis = 2_000L, count = 10)
        assertNull(
            KingdomRules.matchActivityAgainstKingdom(
                activityType = "running",
                kingdomDistanceMeters = distanceMeters,
                checkpoints = checkpoints,
                activityPoints = carSpeed,
            ),
        )
    }
}
