package com.example.wheretogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RestAreaTest {
    private val centre = LocalAttraction("ntpc:centre", Departure("三芝遊客中心", 25.24899, 121.50774),
        "新北市三芝區埔坪里埔頭坑164-2號", emptySet(), 45, 0, "https://example.org")

    @Test fun suggestionAddsRestTimeAndRespectsAvailableTime() {
        val departure = SampleSpots.attractions.first().location
        val stops = listOf(SampleSpots.attractions[1])
        val halfDay = TripConditions(departure, AvailableTime.HALF_DAY, 500)
        val baseline = (RoutePlanner.arrange(halfDay, stops) as RouteResult.Ready).route
        val suggestion = RestArea.suggest(baseline, listOf(centre))
        assertNotNull(suggestion)
        requireNotNull(suggestion)
        assertEquals(stops.toSet() + centre.copy(id = "rest:${centre.id}", visitMinutes = RestArea.MINUTES), suggestion.stops.toSet())
        assertEquals(baseline.visitMinutes + RestArea.MINUTES, suggestion.visitMinutes)
        val shortTrip = (RoutePlanner.arrange(halfDay.copy(availableTime = AvailableTime.TWO_HOURS),
            listOf(stops.first().copy(visitMinutes = (120 - baseline.travelMinutes - baseline.returnMinutes).toInt()))) as RouteResult.Ready).route
        assertNull(RestArea.suggest(shortTrip, listOf(centre)))
        assertNull(RestArea.suggest(suggestion, listOf(centre)))
    }

    @Test fun catalogueRestIsOptionalAndMustFitPublishedHours() {
        val facility = centre.copy(id = "ntpc:Attraction_A15011300H_010095",
            location = Departure("南方澳遊客中心", 24.58447, 121.8645),
            details = AttractionDetails("宜蘭縣", "", "", "INDOOR", "每日09:00-17:00", emptyList(), false))
        val origin = Departure("起點", 24.570, 121.8645)
        val destination = fixtureDestination(facility)
        val conditions = TripConditions(origin, AvailableTime.HALF_DAY, 500,
            departureEpochSeconds = TripClock.parse("2026-12-03 10:00"))
        val baseline = (RoutePlanner.inOrder(conditions, listOf(destination)) as RouteResult.Ready).route
        assertNull(RestArea.suggest(baseline, emptyList()))
        val suggested = requireNotNull(RestArea.suggest(baseline, listOf(facility)))
        assertEquals(listOf(destination), baseline.stops)
        assertEquals(listOf("rest:${facility.id}", destination.id), suggested.stops.map { it.id })
        assertEquals(RestArea.MINUTES.toLong(), suggested.visitMinutes - baseline.visitMinutes)
        assertEquals(baseline.knownCostTwd, suggested.knownCostTwd)

        val nearClosing = baseline.copy(conditions = conditions.copy(
            departureEpochSeconds = TripClock.parse("2026-12-03 16:45")))
        assertNull(RestArea.suggest(nearClosing, listOf(facility)))
    }

    @Test fun parksAndVisitorCentresOnTheWayAreOfferedButNotNextToAStopOrOnAShortRide() {
        fun place(name: String, latitude: Double, price: Int = 0) = LocalAttraction("t:$name",
            Departure(name, latitude, 121.3), "桃園市", emptySet(), 40, price, "https://example.org")
        val conditions = TripConditions(Departure("起點", 25.0, 121.3), AvailableTime.HALF_DAY, 500)
        fun route(latitude: Double) = (RoutePlanner.inOrder(conditions, listOf(place("老街", latitude))) as RouteResult.Ready).route
        val catalogue = listOf(place("收費公園", 25.07, 50), place("國家公園", 25.07), place("老街公園", 25.1401), place("中途公園", 25.09))
        val suggested = requireNotNull(RestArea.suggest(route(25.14), catalogue))
        assertEquals("中途公園", suggested.stops.single { it.isRest }.location.name)
        assertNull(RestArea.suggest(route(25.14), catalogue.dropLast(1)))
        assertNull(RestArea.suggest(route(25.03), listOf(place("中途公園", 25.015))))
    }

    private fun fixtureDestination(facility: LocalAttraction) = facility.copy(id = "destination",
        location = Departure("目的地", 24.650, 121.8645), visitMinutes = 30, details = null)
}
