package com.one.app.domain.activity

/**
 * Métricas finais consolidadas a partir da duração líquida e dos pontos GPS válidos.
 */
data class ComputedActivityMetrics(
    val totalDistanceMeters: Double,
    val averageSpeedMps: Double?,
    val maxSpeedMps: Double?,
    val averagePaceSecondsPerKm: Double?,
    val validPointCount: Int,
)

/**
 * Cálculos puros e determinísticos de métricas de resumo e construção de percurso segmentado.
 */
object ActivitySummaryCalculator {
    const val MIN_PACE_DISTANCE_METERS = 50.0
    const val MIN_SPEED_SAMPLE_INTERVAL_MILLIS = 2_000L

    fun filterValidPoints(
        points: List<TrackPoint>,
        activityType: ActivityType,
    ): List<TrackPoint> {
        val accepted = mutableListOf<TrackPoint>()
        var lastAccepted: TrackPoint? = null

        for (point in points.sortedBy { it.timestampMillis }) {
            if (!ActivityMetricsCalculator.isAcceptablePoint(point, lastAccepted, activityType)) {
                continue
            }
            accepted.add(point)
            lastAccepted = point
        }
        return accepted
    }

    fun computeMetrics(
        activityType: ActivityType,
        activeDurationMillis: Long,
        points: List<TrackPoint>,
    ): ComputedActivityMetrics {
        val validPoints = filterValidPoints(points, activityType)
        var totalDistance = 0.0
        var maxSpeed: Double? = null
        var previous: TrackPoint? = null

        for (point in validPoints) {
            val deltaMeters = ActivityMetricsCalculator.segmentDeltaMeters(previous, point)
            totalDistance += deltaMeters

            val candidateSpeed = resolvePlausiblePointSpeedMps(
                point = point,
                previous = previous,
                deltaMeters = deltaMeters,
                activityType = activityType,
            )
            if (candidateSpeed != null && candidateSpeed > 0.0) {
                maxSpeed = if (maxSpeed == null) candidateSpeed else maxOf(maxSpeed, candidateSpeed)
            }
            previous = point
        }

        val durationSeconds = activeDurationMillis / 1_000.0
        val averageSpeedMps = if (durationSeconds > 0.0 && totalDistance > 0.0) {
            totalDistance / durationSeconds
        } else {
            null
        }

        val averagePaceSecondsPerKm = if (
            activityType == ActivityType.RUNNING &&
            durationSeconds > 0.0 &&
            totalDistance >= MIN_PACE_DISTANCE_METERS
        ) {
            durationSeconds / (totalDistance / 1_000.0)
        } else {
            null
        }

        return ComputedActivityMetrics(
            totalDistanceMeters = totalDistance,
            averageSpeedMps = averageSpeedMps,
            maxSpeedMps = maxSpeed,
            averagePaceSecondsPerKm = averagePaceSecondsPerKm,
            validPointCount = validPoints.size,
        )
    }

    fun buildRoute(
        activityType: ActivityType,
        points: List<TrackPoint>,
    ): ActivityRoute {
        val validPoints = filterValidPoints(points, activityType)
        if (validPoints.isEmpty()) {
            return ActivityRoute(
                segments = emptyList(),
                startPoint = null,
                endPoint = null,
                bounds = null,
                totalPointCount = 0,
            )
        }

        val grouped = LinkedHashMap<Int, MutableList<RouteCoordinate>>()
        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLon = Double.POSITIVE_INFINITY
        var maxLon = Double.NEGATIVE_INFINITY

        for (point in validPoints) {
            val coord = RouteCoordinate(latitude = point.latitude, longitude = point.longitude)
            grouped.getOrPut(point.segmentIndex) { mutableListOf() }.add(coord)
            minLat = minOf(minLat, point.latitude)
            maxLat = maxOf(maxLat, point.latitude)
            minLon = minOf(minLon, point.longitude)
            maxLon = maxOf(maxLon, point.longitude)
        }

        val segments = grouped.entries.map { (segmentIndex, coords) ->
            RouteSegment(segmentIndex = segmentIndex, points = coords)
        }
        val first = validPoints.first()
        val last = validPoints.last()

        return ActivityRoute(
            segments = segments,
            startPoint = RouteCoordinate(first.latitude, first.longitude),
            endPoint = RouteCoordinate(last.latitude, last.longitude),
            bounds = RouteBounds(
                minLatitude = minLat,
                maxLatitude = maxLat,
                minLongitude = minLon,
                maxLongitude = maxLon,
            ),
            totalPointCount = validPoints.size,
        )
    }

    private fun resolvePlausiblePointSpeedMps(
        point: TrackPoint,
        previous: TrackPoint?,
        deltaMeters: Double,
        activityType: ActivityType,
    ): Double? {
        val reportedSpeed = point.speedMetersPerSecond?.toDouble()
        if (reportedSpeed != null && reportedSpeed > 0.0 && reportedSpeed <= activityType.maxPlausibleSpeedMps) {
            return reportedSpeed
        }
        if (previous == null || previous.segmentIndex != point.segmentIndex) {
            return null
        }
        val deltaMillis = point.timestampMillis - previous.timestampMillis
        if (deltaMillis < MIN_SPEED_SAMPLE_INTERVAL_MILLIS || deltaMeters <= 0.0) {
            return null
        }
        val derivedSpeed = deltaMeters / (deltaMillis / 1_000.0)
        return derivedSpeed.takeIf { it <= activityType.maxPlausibleSpeedMps }
    }
}
