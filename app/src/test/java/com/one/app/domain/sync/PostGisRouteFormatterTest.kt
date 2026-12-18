package com.one.app.domain.sync

import com.one.app.data.remote.IsoTimestampCodec
import com.one.app.domain.activity.ActivityRoute
import com.one.app.domain.activity.RouteBounds
import com.one.app.domain.activity.RouteCoordinate
import com.one.app.domain.activity.RouteSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PostGisRouteFormatterTest {

    @Test
    fun `formats multi-segment route in PostGIS lon-lat order and skips single-point segments`() {
        val route = ActivityRoute(
            segments = listOf(
                RouteSegment(
                    segmentIndex = 0,
                    points = listOf(
                        RouteCoordinate(latitude = -23.5505, longitude = -46.6333),
                        RouteCoordinate(latitude = -23.5495, longitude = -46.6323),
                    ),
                ),
                RouteSegment(
                    segmentIndex = 1,
                    points = listOf(RouteCoordinate(latitude = -23.5400, longitude = -46.6200)),
                ),
                RouteSegment(
                    segmentIndex = 2,
                    points = listOf(
                        RouteCoordinate(latitude = -23.5300, longitude = -46.6100),
                        RouteCoordinate(latitude = -23.5290, longitude = -46.6090),
                    ),
                ),
            ),
            startPoint = RouteCoordinate(-23.5505, -46.6333),
            endPoint = RouteCoordinate(-23.5290, -46.6090),
            bounds = RouteBounds(-23.5505, -23.5290, -46.6333, -46.6090),
            totalPointCount = 5,
        )

        val wkt = PostGisRouteFormatter.toMultiLineStringWkt(route)
        assertEquals(
            "MULTILINESTRING((-46.633300 -23.550500, -46.632300 -23.549500), (-46.610000 -23.530000, -46.609000 -23.529000))",
            wkt,
        )
    }

    @Test
    fun `returns null WKT when no segment has at least two points`() {
        val emptyRoute = ActivityRoute(emptyList(), null, null, null, 0)
        assertNull(PostGisRouteFormatter.toMultiLineStringWkt(emptyRoute))
    }

    @Test
    fun `IsoTimestampCodec round-trips epoch millis and parses Postgres offset timestamps`() {
        val epoch = 1_766_000_000_123L
        val formatted = IsoTimestampCodec.formatEpochMillis(epoch)
        assertEquals(epoch, IsoTimestampCodec.parseToEpochMillis(formatted))

        val pgTimestamp = "2026-12-17T10:00:00.500000+00:00"
        val parsed = IsoTimestampCodec.parseToEpochMillis(pgTimestamp)
        assertEquals("2026-12-17T10:00:00.500Z", IsoTimestampCodec.formatEpochMillis(parsed!!))
    }
}
