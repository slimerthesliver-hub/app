package com.one.app.ui.activity

import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityFormattersTest {

    @Test
    fun `formats speed safely including null zero and non-finite values`() {
        assertEquals("-- km/h", ActivityFormatters.formatSpeedKmh(null))
        assertEquals("-- km/h", ActivityFormatters.formatSpeedKmh(0.0))
        assertEquals("-- km/h", ActivityFormatters.formatSpeedKmh(Double.NaN))
        assertEquals("-- km/h", ActivityFormatters.formatSpeedKmh(Double.POSITIVE_INFINITY))
        // Exemplo ilustrativo: 3.0 m/s = 10.8 km/h
        assertEquals("10.8 km/h", ActivityFormatters.formatSpeedKmh(3.0))
    }

    @Test
    fun `formats pace safely including null zero and non-finite values`() {
        assertEquals("-- /km", ActivityFormatters.formatPaceMinPerKm(null))
        assertEquals("-- /km", ActivityFormatters.formatPaceMinPerKm(0.0))
        assertEquals("-- /km", ActivityFormatters.formatPaceMinPerKm(Double.NaN))
        // Exemplo ilustrativo: 330 s/km = 5:30 /km
        assertEquals("5:30 /km", ActivityFormatters.formatPaceMinPerKm(330.0))
    }
}
