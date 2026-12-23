package com.example.wheretogo

import org.junit.Assert.*
import org.junit.Test

class PlanningCatalogTest {
    private val start = SampleSpots.departures.first()

    @Test fun halfDayNorthCoastMatchesApprovedExampleWithoutNetwork() {
        val conditions = TripConditions(start, AvailableTime.HALF_DAY, 500,
            setOf(PlacePreference.NATURE, PlacePreference.PHOTOGRAPHY))
        val results = PlanningCatalog.recommend(conditions, catalogue = SampleSpots.attractions)
        // Both recommended places match every preference, so the nearer one leads; the partial match comes last.
        assertEquals(listOf("qianshui", "fugui", "baisha"), results.map { it.id })
        assertTrue(results.all { it.sourceUrl.startsWith("https://newtaipei.travel/") })
    }

    @Test fun timeLimitActuallyExcludesDistantStopsAndNoPreferenceAllowsMixedResults() {
        val results = PlanningCatalog.recommend(TripConditions(start, AvailableTime.TWO_HOURS, 0), catalogue = SampleSpots.attractions)
        assertTrue(results.any { it.id == "qianshui" })
        assertTrue(results.all { PlanningCatalog.estimatedVisitMinutes(start, it) <= 120 })
        val distant = SampleSpots.attractions.first().copy(id = "distant", location = Departure("臺南", 23.0, 120.2))
        assertFalse(PlanningCatalog.recommend(TripConditions(start, AvailableTime.TWO_HOURS, 0),
            catalogue = SampleSpots.attractions + distant).any { it.id == "distant" })
    }

    @Test fun unmatchedPreferenceAndUnknownQueryReturnEmptyRatherThanFakeResults() {
        assertTrue(PlanningCatalog.recommend(TripConditions(start, AvailableTime.HALF_DAY, 500,
            setOf(PlacePreference.FOOD)), catalogue = SampleSpots.attractions).isEmpty())
        assertTrue(PlanningCatalog.recommend(TripConditions(start, AvailableTime.HALF_DAY, 500), "不存在", SampleSpots.attractions).isEmpty())
        assertEquals(listOf("baisha"), PlanningCatalog.recommend(
            TripConditions(start, AvailableTime.HALF_DAY, 500), " 白沙灣 ", SampleSpots.attractions).map { it.id })
    }

    @Test fun originIsNotRecommendedAsAStopAndDistanceIsSymmetric() {
        val origin = SampleSpots.attractions.first().location
        assertFalse(PlanningCatalog.recommend(TripConditions(origin, AvailableTime.ONE_DAY, 500), catalogue = SampleSpots.attractions)
            .any { it.id == "qianshui" })
        assertEquals(0.0, PlanningCatalog.distanceKm(origin, origin), 0.000001)
        assertEquals(PlanningCatalog.distanceKm(start, origin), PlanningCatalog.distanceKm(origin, start), 0.000001)
        assertTrue(PlanningCatalog.distanceKm(start, origin) in 9.0..11.0)
    }

    @Test fun aFullDayStillPrefersNearbySpots() {
        val base = SampleSpots.attractions.first()
        val near = base.copy(id = "near", location = Departure("近", 25.05, 121.30))
        val far = base.copy(id = "far", location = Departure("遠", 25.13, 121.70))
        val origin = Departure("桃園", 25.0, 121.3)
        assertEquals(listOf("near", "far"), PlanningCatalog.recommend(
            TripConditions(origin, AvailableTime.ONE_DAY, 1000), catalogue = listOf(far, near)).map { it.id })
    }
}
