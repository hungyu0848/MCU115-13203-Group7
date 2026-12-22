package com.example.wheretogo

import org.junit.Assert.*
import org.junit.Test

class PlaceWeatherTest {
    @Test fun daytimeSkipsPastHoursAndCoversThreeDays() {
        val start = requireNotNull(TripClock.parse("2026-12-22 00:00"))
        val times = (0 until 96).map { start + it * 3600L }
        val series = """{"timezone":"Asia/Taipei","hourly":{"time":$times,"temperature_2m":${times.map { 20.0 }},""" +
            """"weather_code":${times.map { 0 }},"precipitation_probability":${times.map { 70 }}}}"""
        val days = PlaceWeatherViewModel.daytime(series, requireNotNull(TripClock.parse("2026-12-22 16:30")))
        assertEquals(listOf(listOf(18, 21), listOf(9, 12, 15, 18, 21), listOf(9, 12, 15, 18, 21)),
            days.map { day -> day.hours.map { it.first } })
        assertEquals(start + 33 * 3600L, days[1].hours.first().second.timeEpochSeconds)
        assertEquals(2, PlaceWeatherViewModel.daytime(series, requireNotNull(TripClock.parse("2026-12-22 23:00"))).size)
    }
}
