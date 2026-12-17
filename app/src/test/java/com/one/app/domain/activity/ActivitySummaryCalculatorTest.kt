package com.one.app.domain.activity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Testes unitários de cálculo de métricas e construção de rota usando
 * dados sintéticos explicitamente identificados como exemplos ilustrativos.
 */
class ActivitySummaryCalculatorTest {

    @Test
    fun `running illustrative example computes distance speeds pace and filters noise`() {
        // Exemplo ilustrativo de corrida com 2 segmentos separados por pausa + 1 ponto impreciso descartado
        val examplePoints = listOf(
            TrackPoint(1L, 1L, segmentIndex = 0, latitude = 0.0, longitude = 0.0, timestampMillis = 0L, accuracyMeters = 5f, speedMetersPerSecond = 2.5f),
            // ~55.6 m em 20s (~2.78 m/s)
            TrackPoint(2L, 1L, segmentIndex = 0, latitude = 0.0005, longitude = 0.0, timestampMillis = 20_000L, accuracyMeters = 5f, speedMetersPerSecond = 3.2f),
            // Ponto com baixa precisão (> 30m) e pico de velocidade — deve ser ignorado
            TrackPoint(3L, 1L, segmentIndex = 0, latitude = 0.005, longitude = 0.0, timestampMillis = 25_000L, accuracyMeters = 50f, speedMetersPerSecond = 11.0f),
            // Novo segmento após pausa (deslocamento durante pausa não deve entrar na distância)
            TrackPoint(4L, 1L, segmentIndex = 1, latitude = 0.02, longitude = 0.0, timestampMillis = 90_000L, accuracyMeters = 6f, speedMetersPerSecond = null),
            // ~55.6 m em 15s (~3.71 m/s) — velocidade derivada no mesmo segmento
            TrackPoint(5L, 1L, segmentIndex = 1, latitude = 0.0205, longitude = 0.0, timestampMillis = 105_000L, accuracyMeters = 6f, speedMetersPerSecond = null),
        )
        val exampleActiveDurationMillis = 35_000L // 20s + 15s ativos

        val result = ActivitySummaryCalculator.computeMetrics(
            activityType = ActivityType.RUNNING,
            activeDurationMillis = exampleActiveDurationMillis,
            points = examplePoints,
        )

        assertEquals(4, result.validPointCount)
        assertEquals(111.19, result.totalDistanceMeters, 0.5)
        assertNotNull(result.averageSpeedMps)
        assertEquals(result.totalDistanceMeters / 35.0, result.averageSpeedMps!!, 0.01)
        assertNotNull(result.maxSpeedMps)
        // Velocidade máxima deve vir do segmento 2 (~3.71 m/s), não do ponto impreciso (11.0 m/s)
        assertEquals(3.71, result.maxSpeedMps!!, 0.1)
        assertNotNull(result.averagePaceSecondsPerKm)
        assertEquals(35.0 / (result.totalDistanceMeters / 1_000.0), result.averagePaceSecondsPerKm!!, 0.5)
    }

    @Test
    fun `cycling illustrative example computes speeds without generating running pace`() {
        val exampleCyclingPoints = listOf(
            TrackPoint(1L, 2L, segmentIndex = 0, latitude = 0.0, longitude = 0.0, timestampMillis = 0L, accuracyMeters = 5f, speedMetersPerSecond = 6.0f),
            // ~111.2 m em 10s (~11.1 m/s)
            TrackPoint(2L, 2L, segmentIndex = 0, latitude = 0.001, longitude = 0.0, timestampMillis = 10_000L, accuracyMeters = 5f, speedMetersPerSecond = 11.0f),
        )

        val result = ActivitySummaryCalculator.computeMetrics(
            activityType = ActivityType.CYCLING,
            activeDurationMillis = 10_000L,
            points = exampleCyclingPoints,
        )

        assertEquals(2, result.validPointCount)
        assertNotNull(result.averageSpeedMps)
        assertEquals(11.0, result.maxSpeedMps!!, 0.01)
        assertNull(result.averagePaceSecondsPerKm)
    }

    @Test
    fun `missing or short GPS data returns safe null speed and pace without NaN`() {
        val emptyResult = ActivitySummaryCalculator.computeMetrics(
            activityType = ActivityType.RUNNING,
            activeDurationMillis = 0L,
            points = emptyList(),
        )
        assertEquals(0, emptyResult.validPointCount)
        assertEquals(0.0, emptyResult.totalDistanceMeters, 0.0)
        assertNull(emptyResult.averageSpeedMps)
        assertNull(emptyResult.maxSpeedMps)
        assertNull(emptyResult.averagePaceSecondsPerKm)

        // Exemplo ilustrativo de corrida muito curta (< 50 m): distância e velocidade existem, pace fica indisponível
        val shortRunPoints = listOf(
            TrackPoint(1L, 3L, segmentIndex = 0, latitude = 0.0, longitude = 0.0, timestampMillis = 0L, accuracyMeters = 5f),
            TrackPoint(2L, 3L, segmentIndex = 0, latitude = 0.0001, longitude = 0.0, timestampMillis = 5_000L, accuracyMeters = 5f),
        )
        val shortResult = ActivitySummaryCalculator.computeMetrics(
            activityType = ActivityType.RUNNING,
            activeDurationMillis = 5_000L,
            points = shortRunPoints,
        )
        assertTrue(shortResult.totalDistanceMeters < ActivitySummaryCalculator.MIN_PACE_DISTANCE_METERS)
        assertNotNull(shortResult.averageSpeedMps)
        assertNull(shortResult.averagePaceSecondsPerKm)
    }

    @Test
    fun `buildRoute separates segments computes bounds and handles empty and single point`() {
        val emptyRoute = ActivitySummaryCalculator.buildRoute(ActivityType.RUNNING, emptyList())
        assertTrue(emptyRoute.isEmpty)
        assertFalse(emptyRoute.hasPolyline)

        val singlePoint = listOf(
            TrackPoint(1L, 1L, segmentIndex = 0, latitude = -23.55, longitude = -46.63, timestampMillis = 1_000L, accuracyMeters = 5f),
        )
        val singleRoute = ActivitySummaryCalculator.buildRoute(ActivityType.RUNNING, singlePoint)
        assertTrue(singleRoute.isSinglePoint)
        assertFalse(singleRoute.hasPolyline)
        assertEquals(RouteCoordinate(-23.55, -46.63), singleRoute.startPoint)

        val multiSegmentPoints = listOf(
            TrackPoint(1L, 1L, segmentIndex = 0, latitude = 0.0, longitude = 0.0, timestampMillis = 1_000L, accuracyMeters = 5f),
            TrackPoint(2L, 1L, segmentIndex = 0, latitude = 0.0001, longitude = 0.0001, timestampMillis = 5_000L, accuracyMeters = 5f),
            TrackPoint(3L, 1L, segmentIndex = 1, latitude = 0.001, longitude = 0.001, timestampMillis = 30_000L, accuracyMeters = 5f),
            TrackPoint(4L, 1L, segmentIndex = 1, latitude = 0.0011, longitude = 0.0011, timestampMillis = 34_000L, accuracyMeters = 5f),
        )
        val multiRoute = ActivitySummaryCalculator.buildRoute(ActivityType.RUNNING, multiSegmentPoints)
        assertEquals(2, multiRoute.segments.size)
        assertTrue(multiRoute.hasPolyline)
        assertEquals(4, multiRoute.totalPointCount)
        assertEquals(RouteBounds(0.0, 0.0011, 0.0, 0.0011), multiRoute.bounds)
    }
}
