package com.one.app.domain.activity

/**
 * Coordenada GPS válida persistida durante uma sessão de atividade.
 * [segmentIndex] é incrementado a cada retomada após pausa/interrupção para
 * impedir que a distância some deslocamentos ocorridos fora da gravação.
 */
data class TrackPoint(
    val id: Long = 0L,
    val sessionId: Long,
    val segmentIndex: Int,
    val latitude: Double,
    val longitude: Double,
    val timestampMillis: Long,
    val accuracyMeters: Float,
    val speedMetersPerSecond: Float? = null,
)
