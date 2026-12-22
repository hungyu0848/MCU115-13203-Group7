package com.example.wheretogo

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class WeatherForecastTest {
    private val json = """{"timezone":"Asia/Taipei","hourly":{"time":[3600,7200,10800],"temperature_2m":[21.5,null,23.0],"weather_code":[1,99,999],"precipitation_probability":[10,null,80]}}"""

    @Test fun selectsNearestHourAndKeepsMissingDataExplicit() {
        val weather = WeatherForecast.parseNearest(json, 7000)
        assertEquals(7200L, weather.timeEpochSeconds)
        assertEquals("Asia/Taipei", weather.timeZone)
        assertEquals(WeatherCondition.THUNDERSTORM_HEAVY_HAIL, weather.condition)
        assertNull(weather.temperatureC)
        assertNull(weather.precipitationProbability)
        assertEquals(WeatherCondition.UNKNOWN, WeatherForecast.parseNearest(json, 10800).condition)
    }

    @Test fun rejectsOutOfRangeAndMalformedData() {
        assertThrows(IOException::class.java) { WeatherForecast.parseNearest(json, 3599) }
        assertThrows(IOException::class.java) { WeatherForecast.parseNearest(json, 14400) }
        assertThrows(IOException::class.java) { WeatherForecast.parseNearest("{}", 7200) }
        assertThrows(IOException::class.java) { WeatherForecast.parseNearest(json.replace("[10,null,80]", "[101,null,80]"), 3600) }
        assertThrows(IOException::class.java) { WeatherForecast.parseNearest(json.replace("[10,null,80]", "[10.5,null,80]"), 3600) }
        assertThrows(IOException::class.java) { WeatherForecast.parseNearest(json.replace("[3600,7200,10800]", "[7200,3600,10800]"), 7200) }
    }

    @Test fun theHighestRainChanceOnlyCoversTheOuting() {
        assertEquals(10, WeatherForecast.highestRainChance(json, 3600, 7200))
        assertEquals(80, WeatherForecast.highestRainChance(json, 3600, 10800))
        assertNull(WeatherForecast.highestRainChance(json, 7200, 7300))
        assertNull(WeatherForecast.highestRainChance(json, 90_000, 99_000))
        assertNull(WeatherForecast.highestRainChance("{}", 3600, 7200))
    }

    @Test fun missingOptionalSeriesAreUnavailableRatherThanInvented() {
        val missing = """{"timezone":"Asia/Taipei","hourly":{"time":[3600]}}"""
        val weather = WeatherForecast.parseNearest(missing, 3600)
        assertNull(weather.temperatureC)
        assertNull(weather.precipitationProbability)
        assertEquals(WeatherCondition.UNKNOWN, weather.condition)
    }

    @Test fun distantHoursAreNotPresentedAsTheRequestedForecast() {
        val gap = """{"timezone":"Asia/Taipei","hourly":{"time":[3600,14400]}}"""
        assertEquals(3600L, WeatherForecast.parseNearest(gap, 5400).timeEpochSeconds)
        assertThrows(IOException::class.java) { WeatherForecast.parseNearest(gap, 5401) }
        assertThrows(IOException::class.java) { WeatherForecast.parseNearest(gap, 9000) }
        assertEquals(10800L, WeatherForecast.parseNearest(json, 12600).timeEpochSeconds)
        assertThrows(IOException::class.java) { WeatherForecast.parseNearest(json, 12601) }
    }

    @Test fun urlUsesCoordinatesAndDoesNotDependOnLocale() {
        val prior = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.FRANCE)
            val url = WeatherForecast.requestUrl(25.2, 121.5)
            assertTrue(url.contains("latitude=25.2&longitude=121.5"))
            assertTrue(url.contains("timeformat=unixtime&timezone=auto"))
            assertThrows(IllegalArgumentException::class.java) { WeatherForecast.requestUrl(Double.NaN, 0.0) }
        } finally { java.util.Locale.setDefault(prior) }
    }

    @Test fun reselectsTheTargetHourFromTheSameForecastAndKeepsWindOptional() {
        val series = json.replace("\"weather_code\"", "\"wind_speed_10m\":[12.4,null,19.0],\"weather_code\"")
        assertEquals(12.4, WeatherForecast.parseNearest(series, 3700).windKmh ?: -1.0, .001)
        assertNull(WeatherForecast.parseNearest(series, 7200).windKmh)
        assertEquals(19.0, WeatherForecast.parseNearest(series, 10700).windKmh ?: -1.0, .001)
        assertThrows(IOException::class.java) { WeatherForecast.parseNearest(series, 86400) }
    }
}
