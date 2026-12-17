package com.one.app.ui.activity

import java.util.Locale

/**
 * Formatações puras de duração líquida e distância exibidas nas telas de atividade e Home.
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
}
