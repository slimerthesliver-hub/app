package com.one.app.domain.sync

import com.one.app.domain.activity.ActivityRoute
import java.util.Locale

/**
 * Converte uma rota segmentada em WKT PostGIS `MULTILINESTRING` (ordem lon lat, SRID 4326).
 */
object PostGisRouteFormatter {

    fun toMultiLineStringWkt(route: ActivityRoute): String? {
        val validSegments = route.segments.filter { it.points.size >= 2 }
        if (validSegments.isEmpty()) return null

        val lines = validSegments.joinToString(separator = ", ") { segment ->
            val coords = segment.points.joinToString(separator = ", ") { pt ->
                String.format(Locale.US, "%.6f %.6f", pt.longitude, pt.latitude)
            }
            "($coords)"
        }
        return "MULTILINESTRING($lines)"
    }
}
