package com.shaheem.buildtrack

import com.shaheem.buildtrack.data.remote.constructionAdvisory
import com.shaheem.buildtrack.data.remote.weatherDescription
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class WeatherUtilityTest {

    @Test
    fun mapsKnownWmoWeatherCodes() {
        assertEquals("Clear sky", weatherDescription(0))
        assertEquals("Mainly clear", weatherDescription(1))
        assertEquals("Partly cloudy", weatherDescription(2))
        assertEquals("Overcast", weatherDescription(3))
        assertEquals("Foggy conditions", weatherDescription(45))
        assertEquals("Moderate rain", weatherDescription(63))
        assertEquals("Thunderstorm alert", weatherDescription(95))
    }

    @Test
    fun constructionAdvisoryGeneratesSafetyWarnings() {
        // Severe Thunderstorm
        val thunderstormAdv = constructionAdvisory(28.0, 80.0, 5.0, 95)
        assertTrue(thunderstormAdv.contains("Severe Thunderstorm"))

        // Heavy Rain
        val heavyRainAdv = constructionAdvisory(27.0, 85.0, 3.5, 65)
        assertTrue(heavyRainAdv.contains("Heavy Rain"))

        // High Heat
        val heatAdv = constructionAdvisory(36.0, 60.0, 0.0, 0)
        assertTrue(heatAdv.contains("High Heat Warning"))

        // Favourable
        val normalAdv = constructionAdvisory(29.0, 70.0, 0.0, 0)
        assertTrue(normalAdv.contains("Favourable Site Conditions"))
    }

    @Test
    fun locationKeyFormattingIsConsistent() {
        val key = String.format(Locale.US, "%.3f,%.3f", 6.927079, 79.861244)
        assertEquals("6.927,79.861", key)
    }
}
