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
            listOf(stops.first().copy(visitMinutes = (120 - baseline.travelMinutes).toInt()))) as RouteResult.Ready).route
        assertNull(RestArea.suggest(shortTrip))
        assertNull(RestArea.suggest(suggestion))
    }
}
