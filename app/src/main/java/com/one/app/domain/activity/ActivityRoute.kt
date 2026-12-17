package com.one.app.domain.activity

/**
 * Coordenada geográfica simplificada para exibição no mapa.
 */
data class RouteCoordinate(
    val latitude: Double,
    val longitude: Double,
)

/**
 * Trecho contínuo de um percurso (interrompido apenas por pausas/retomadas).
 */
data class RouteSegment(
    val segmentIndex: Int,
    val points: List<RouteCoordinate>,
)

/**
 * Caixa delimitadora geográfica usada para enquadramento automático no mapa.
 */
data class RouteBounds(
    val minLatitude: Double,
    val maxLatitude: Double,
    val minLongitude: Double,
    val maxLongitude: Double,
)

/**
 * Estrutura de rota pronta para renderização desacoplada do provedor de mapas.
 */
data class ActivityRoute(
    val segments: List<RouteSegment>,
    val startPoint: RouteCoordinate?,
    val endPoint: RouteCoordinate?,
    val bounds: RouteBounds?,
    val totalPointCount: Int,
) {
    val hasPolyline: Boolean
        get() = segments.any { it.points.size >= 2 }

    val isSinglePoint: Boolean
        get() = totalPointCount == 1

    val isEmpty: Boolean
        get() = totalPointCount == 0
}
