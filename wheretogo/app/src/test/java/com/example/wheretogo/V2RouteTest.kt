package com.example.wheretogo

import org.junit.Assert.*
import org.junit.Test

class V2RouteTest {
    private val origin = Departure("出發地", 25.0, 121.5)
    private val whenLeaving = requireNotNull(TripClock.parse("2026-12-04 23:58"))
    private fun stop(id: String, offset: Double, minutes: Int, cost: Int = 0, known: Boolean = true) =
        LocalAttraction(id, Departure(id, 25.0 + offset, 121.5), "", setOf(PlacePreference.NATURE),
            minutes, cost, "https://example.org", known)

    @Test fun orderedTimelineCrossesMidnightAndCountsTheWayBack() {
        val conditions = TripConditions(origin, AvailableTime.TWO_HOURS, 100, departureEpochSeconds = whenLeaving)
        val route = (RoutePlanner.inOrder(conditions, listOf(stop("a", .01, 25), stop("b", .02, 10)))
            as RouteResult.Ready).route
        assertEquals(listOf("2026-12-05 00:01", "2026-12-05 00:29"), route.arrivals().map(TripClock::format))
        // 41 minutes out and visiting, then 2.2 km (5 minutes) back.
        assertEquals(46L, route.totalMinutes)
        assertEquals("2026-12-05 00:44", route.backAt()?.let(TripClock::format))
        assertNull(TripClock.parse("2026-02-30 09:00"))
    }

    @Test fun automaticChecksTimeBudgetAndKnownHoursAndKeepsUnknownCostsExplicit() {
        val conditions = TripConditions(origin, AvailableTime.TWO_HOURS, 100,
            transportCostTwd = 20, departureEpochSeconds = whenLeaving, mealCostTwd = 25)
        val closed = stop("closed", .01, 20).copy(details =
            AttractionDetails("臺北市", "", "", "UNKNOWN", "", listOf(OpeningWindow(127, 540, 1020)), true))
        val unknown = stop("unknown", .02, 45, known = false)
        val known = stop("known", .03, 40, cost = 40).copy(details =
            AttractionDetails("臺北市", "", "", "UNKNOWN", "", listOf(OpeningWindow(127, 0, 1440)), true))
        val tooExpensive = stop("costly", .04, 20, cost = 60)
        val result = requireNotNull(RoutePlanner.automatic(conditions, listOf(closed, unknown, known, tooExpensive)))
        assertEquals(setOf("unknown", "known"), result.stops.map { it.id }.toSet())
        assertTrue(result.totalMinutes <= 120)
        assertEquals(85L, result.knownCostTwd)
        assertTrue(result.stops.any { !it.feeKnown })
        assertEquals((RoutePlanner.inOrder(conditions, result.stops) as RouteResult.Ready).route, result)
    }

    @Test fun timedSnapshotPersistsOrderAndUnknownCostAndNavigationKeepsAllStops() {
        val conditions = TripConditions(origin, AvailableTime.HALF_DAY, 300, departureEpochSeconds = whenLeaving)
        val stops = (1..6).map { stop("stop$it", it / 100.0, 20, known = it != 2) }
        val legs = listOf(5L, 7L, 8L, 10L, 4L, 6L)
        val snapshot = SavedTripSnapshot(conditions, stops, SavedRouteEstimate(10.0, 40, 120, 0, "rough"),
            "北部遊", true, legs)
        val restored = SavedTripCodec.decode(SavedTripCodec.encode(snapshot))
        assertEquals(stops, restored.stops)
        assertEquals(whenLeaving, restored.conditions.departureEpochSeconds)
        assertEquals("北部遊", restored.title)
        assertTrue(restored.outboundOnly)
        assertEquals(legs, restored.legTravelMinutes)
        assertThrows(java.io.IOException::class.java) {
            SavedTripCodec.decode(SavedTripCodec.encode(snapshot)
                .replace("\"legTravelMinutes\":[5,7,8,10,4,6]", "\"legTravelMinutes\":[5,7]"))
        }
        val urls = ExternalMap.itinerary(origin, stops.map { it.location })
        assertEquals(2, urls.size)
        assertTrue(urls.all { it.contains("travelmode=two-wheeler") })
        assertTrue(urls[1].contains("origin=25.04%2C121.5"))
        assertTrue(urls[1].contains("destination=25.06%2C121.5"))
        assertTrue(urls[1].contains("waypoints=25.05%2C121.5"))
    }
}
