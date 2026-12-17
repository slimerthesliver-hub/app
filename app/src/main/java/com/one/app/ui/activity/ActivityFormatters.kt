package com.one.app.ui.activity

import java.util.Locale
import kotlin.math.roundToLong

/**
 * Formatações puras de duração líquida, distância, velocidade e pace.
 */
object ActivityFormatters {

    fun formatDuration(durationMillis: Long): String {
        val totalSeconds = (durationMillis / 1_000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatDistanceKm(distanceMeters: Double): String {
        val km = (distanceMeters.coerceAtLeast(0.0)) / 1_000.0
        return String.format(Locale.US, "%.2f km", km)
    }

    fun formatSpeedKmh(speedMps: Double?): String {
        if (speedMps == null || !speedMps.isFinite() || speedMps <= 0.0) {
            return "-- km/h"
        }
        val kmh = speedMps * 3.6
        return String.format(Locale.US, "%.1f km/h", kmh)
    }

    fun formatPaceMinPerKm(paceSecondsPerKm: Double?): String {
        if (paceSecondsPerKm == null || !paceSecondsPerKm.isFinite() || paceSecondsPerKm <= 0.0) {
            return "-- /km"
        }
        val roundedSeconds = paceSecondsPerKm.roundToLong().coerceAtLeast(1L)
        val minutes = roundedSeconds / 60L
        val seconds = roundedSeconds % 60L
        return String.format(Locale.US, "%d:%02d /km", minutes, seconds)
    }
}
