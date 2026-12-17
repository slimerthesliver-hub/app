package com.one.app.domain.activity

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Regras puras de filtragem de pontos GPS, cálculo de distância por segmento e status de sinal.
 */
object ActivityMetricsCalculator {
    const val MAX_ACCEPTABLE_ACCURACY_METERS = 30f
    const val MIN_MOVEMENT_METERS = 1.0
    const val SIGNAL_LOST_TIMEOUT_MILLIS = 15_000L
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun distanceMeters(
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double,
    ): Double {
        val dLat = Math.toRadians(endLat - startLat)
        val dLon = Math.toRadians(endLon - startLon)
        val originLatRad = Math.toRadians(startLat)
        val destinationLatRad = Math.toRadians(endLat)

        val a = sin(dLat / 2).pow(2) +
            cos(originLatRad) * cos(destinationLatRad) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_METERS * c
    }

    fun isAcceptablePoint(
        candidate: TrackPoint,
        previousPoint: TrackPoint?,
        activityType: ActivityType,
    ): Boolean {
        if (candidate.accuracyMeters < 0f || candidate.accuracyMeters > MAX_ACCEPTABLE_ACCURACY_METERS) {
            return false
        }
        if (previousPoint == null || previousPoint.segmentIndex != candidate.segmentIndex) {
            return true
        }
        val deltaMillis = candidate.timestampMillis - previousPoint.timestampMillis
        if (deltaMillis <= 0L) {
            return false
        }
        val deltaMeters = distanceMeters(
            startLat = previousPoint.latitude,
            startLon = previousPoint.longitude,
            endLat = candidate.latitude,
            endLon = candidate.longitude,
        )
        if (deltaMeters < MIN_MOVEMENT_METERS) {
            return false
        }
        val impliedSpeedMps = deltaMeters / (deltaMillis / 1000.0)
        return impliedSpeedMps <= activityType.maxPlausibleSpeedMps
    }

    fun segmentDeltaMeters(
        previousPoint: TrackPoint?,
        acceptedPoint: TrackPoint,
    ): Double {
        if (previousPoint == null || previousPoint.segmentIndex != acceptedPoint.segmentIndex) {
            return 0.0
        }
        return distanceMeters(
            startLat = previousPoint.latitude,
            startLon = previousPoint.longitude,
            endLat = acceptedPoint.latitude,
            endLon = acceptedPoint.longitude,
        )
    }

    fun calculateTotalDistanceMeters(
        points: List<TrackPoint>,
        activityType: ActivityType,
    ): Double {
        var totalDistance = 0.0
        var lastAccepted: TrackPoint? = null

        for (point in points.sortedBy { it.timestampMillis }) {
            if (!isAcceptablePoint(point, lastAccepted, activityType)) {
                continue
            }
            totalDistance += segmentDeltaMeters(lastAccepted, point)
            lastAccepted = point
        }
        return totalDistance
    }

    fun classifySignal(
        lastValidPointTimestampMillis: Long?,
        latestAccuracyMeters: Float?,
        isProviderEnabled: Boolean,
        nowMillis: Long,
    ): GpsSignalStatus {
        if (!isProviderEnabled) {
            return GpsSignalStatus.PROVIDER_DISABLED
        }
        if (lastValidPointTimestampMillis == null) {
            return if (latestAccuracyMeters != null && latestAccuracyMeters > MAX_ACCEPTABLE_ACCURACY_METERS) {
                GpsSignalStatus.WEAK
            } else {
                GpsSignalStatus.ACQUIRING
            }
        }
        if (nowMillis - lastValidPointTimestampMillis > SIGNAL_LOST_TIMEOUT_MILLIS) {
            return GpsSignalStatus.LOST
        }
        if (latestAccuracyMeters != null && latestAccuracyMeters > MAX_ACCEPTABLE_ACCURACY_METERS) {
            return GpsSignalStatus.WEAK
        }
        return GpsSignalStatus.AVAILABLE
    }
}
