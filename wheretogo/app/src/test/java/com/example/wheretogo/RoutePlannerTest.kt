package com.example.wheretogo

import org.junit.Assert.*
import org.junit.Test

class RoutePlannerTest {
    private val origin = SampleSpots.departures.first()
    private fun conditions(time: AvailableTime = AvailableTime.ONE_DAY, budget: Int = 500) =
        TripConditions(origin, time, budget)

    @Test fun noSelectionHasExplicitResult() {
        assertSame(RouteResult.NoSelection, RoutePlanner.arrange(conditions(), emptyList()))
    }

    @Test fun shuffledSelectionHasStableOutboundOrder() {
        val selected = SampleSpots.attractions.reversed()
        val route = (RoutePlanner.arrange(conditions(), selected) as RouteResult.Ready).route
        assertEquals(listOf("qianshui", "baisha", "fugui"), route.stops.map { it.id })
        assertEquals(180L, route.visitMinutes)
        assertEquals(0L, route.admissionTwd)
        val outbound = PlanningCatalog.distanceKm(origin, route.stops.first().location) +
            route.stops.zipWithNext().sumOf { (a, b) -> PlanningCatalog.distanceKm(a.location, b.location) }
        assertEquals(outbound, route.straightDistanceKm, 0.000001)
        assertEquals(TravelEstimate.minutes(PlanningCatalog.distanceKm(route.stops.last().location, origin)), route.returnMinutes)
        assertTrue(route.returnMinutes > 0)
        assertEquals(route.travelMinutes + 180 + route.returnMinutes, route.totalMinutes)
        assertEquals(selected, SampleSpots.attractions.reversed())
    }

    @Test fun individuallyEligibleStopsCanExceedCombinedHalfDayLimit() {
        val c = conditions(AvailableTime.HALF_DAY)
        assertEquals(3, PlanningCatalog.recommend(c, catalogue = SampleSpots.attractions).size)
        val longerStays = PlanningCatalog.recommend(c, catalogue = SampleSpots.attractions).map { it.copy(visitMinutes = 100) }
        assertTrue(longerStays.all { PlanningCatalog.estimatedVisitMinutes(origin, it) < 240 })
        val result = RoutePlanner.arrange(c, longerStays) as RouteResult.ExceedsLimits
        assertTrue(result.minutesOver > 0)
        assertEquals(result.route.totalMinutes - 240, result.minutesOver)
        assertEquals(0L, result.budgetOver)
    }

    @Test fun singleStopUsesSameTimeEstimateAsRecommendations() {
        val stop = SampleSpots.attractions.first()
        val route = (RoutePlanner.arrange(conditions(), listOf(stop)) as RouteResult.Ready).route
        assertEquals(PlanningCatalog.estimatedVisitMinutes(origin, stop), route.totalMinutes)
    }

    @Test fun costsAreSummedWithoutIntegerOverflowAndBothLimitsAreReported() {
        val stops = SampleSpots.attractions.take(2).map {
            it.copy(admissionTwd = Int.MAX_VALUE, visitMinutes = Int.MAX_VALUE, feeKnown = true)
        }
        val result = RoutePlanner.arrange(conditions(), stops) as RouteResult.ExceedsLimits
        assertEquals(4294967294L, result.route.admissionTwd)
        assertTrue(result.budgetOver > 0)
        assertTrue(result.minutesOver > 0)
    }

    @Test fun exactLimitsAreAllowedAndInvalidStopMetadataFailsFast() {
        val stop = SampleSpots.attractions.first()
        val travel = TravelEstimate.minutes(PlanningCatalog.distanceKm(origin, stop.location))
        val exact = stop.copy(visitMinutes = (480 - travel * 2).toInt(), admissionTwd = 500, feeKnown = true)
        val result = RoutePlanner.arrange(conditions(), listOf(exact)) as RouteResult.Ready
        assertEquals(480L, result.route.totalMinutes)
        assertEquals(500L, result.route.admissionTwd)
        assertThrows(IllegalArgumentException::class.java) { stop.copy(admissionTwd = -1) }
        assertThrows(IllegalArgumentException::class.java) { RoutePlanner.arrange(conditions(), listOf(stop, stop)) }
    }

    @Test fun reservedTransportAndAdmissionShareTheSameBudget() {
        val conditions = conditions(budget = 100).copy(transportCostTwd = 80)
        val stop = SampleSpots.attractions.first().copy(admissionTwd = 30, feeKnown = true)
        assertEquals(20L, conditions.admissionBudgetTwd)
        val result = RoutePlanner.arrange(conditions, listOf(stop)) as RouteResult.ExceedsLimits
        assertEquals(10L, result.budgetOver)
        assertEquals(110L, result.route.knownCostTwd)
        assertEquals(30L, result.route.admissionTwd)
    }
}
