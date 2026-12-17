package com.one.app.domain.activity

/**
 * Modalidades de atividade física suportadas na gravação por GPS.
 */
enum class ActivityType(
    val storageKey: String,
    val displayName: String,
    val maxPlausibleSpeedMps: Double,
    val locationUpdateIntervalMillis: Long,
    val minDistanceMeters: Float,
) {
    RUNNING(
        storageKey = "running",
        displayName = "Corrida",
        maxPlausibleSpeedMps = 13.0,
        locationUpdateIntervalMillis = 3_000L,
        minDistanceMeters = 3f,
    ),
    CYCLING(
        storageKey = "cycling",
        displayName = "Ciclismo",
        maxPlausibleSpeedMps = 28.0,
        locationUpdateIntervalMillis = 2_000L,
        minDistanceMeters = 5f,
    );

    companion object {
        fun fromStorageKey(key: String): ActivityType =
            entries.firstOrNull { it.storageKey == key }
                ?: error("Unknown activity type storage key: $key")
    }
}
