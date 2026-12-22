package com.example.wheretogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RestAreaTest {
    @Test fun suggestionAddsRestTimeAndRespectsAvailableTime() {
        val departure = PlanningCatalog.attractions.first().location
        val stops = listOf(PlanningCatalog.attractions[1])
        val halfDay = TripConditions(departure, AvailableTime.HALF_DAY, 500)
        val baseline = (RoutePlanner.arrange(halfDay, stops) as RouteResult.Ready).route
        val suggestion = RestArea.suggest(baseline)
        assertNotNull(suggestion)
        requireNotNull(suggestion)
        assertEquals(stops.toSet() + RestArea.stop, suggestion.stops.toSet())
        assertEquals(baseline.visitMinutes + RestArea.stop.visitMinutes, suggestion.visitMinutes)
        val shortTrip = (RoutePlanner.arrange(halfDay.copy(availableTime = AvailableTime.TWO_HOURS),
            listOf(stops.first().copy(visitMinutes = (120 - baseline.travelMinutes - baseline.returnMinutes).toInt()))) as RouteResult.Ready).route
        assertNull(RestArea.suggest(shortTrip))
        assertNull(RestArea.suggest(suggestion))
    }

    @Test fun catalogueRestIsOptionalAndMustFitPublishedHours() {
        val facility = RestArea.stop.copy(id = "tw:Attraction_A15011300H_010095",
            location = Departure("南方澳遊客中心", 24.58447, 121.8645),
            details = AttractionDetails("宜蘭縣", "", "", "INDOOR", "每日09:00-17:00", emptyList(), false))
        val origin = Departure("起點", 24.570, 121.8645)
        val destination = fixtureDestination(facility)
        val conditions = TripConditions(origin, AvailableTime.HALF_DAY, 500,
            departureEpochSeconds = TripClock.parse("2026-12-03 10:00"))
        val baseline = (RoutePlanner.inOrder(conditions, listOf(destination)) as RouteResult.Ready).route
        assertNull(RestArea.suggest(baseline))
        val suggested = requireNotNull(RestArea.suggest(baseline, listOf(facility)))
        assertEquals(listOf(destination), baseline.stops)
        assertEquals(listOf("rest:${facility.id}", destination.id), suggested.stops.map { it.id })
        assertEquals(20L, suggested.visitMinutes - baseline.visitMinutes)
        assertEquals(baseline.knownCostTwd, suggested.knownCostTwd)

        val nearClosing = baseline.copy(conditions = conditions.copy(
            departureEpochSeconds = TripClock.parse("2026-12-03 16:45")))
        assertNull(RestArea.suggest(nearClosing, listOf(facility)))
    }

    private fun fixtureDestination(facility: LocalAttraction) = facility.copy(id = "destination",
        location = Departure("目的地", 24.598, 121.8645), visitMinutes = 30, details = null)
}
