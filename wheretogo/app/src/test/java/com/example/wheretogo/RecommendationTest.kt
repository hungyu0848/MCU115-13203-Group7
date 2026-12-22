package com.example.wheretogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationTest {
    private val origin = Departure("出發地", 25.0, 121.3)
    private val leaving = requireNotNull(TripClock.parse("2026-12-23 09:00"))

    /** 1 degree of latitude is 111 km. */
    private fun spot(name: String, km: Double, city: String, town: String, price: Int? = null) =
        LocalAttraction("t:$name", Departure(name, 25.0 + km / 111, 121.3), city + town, emptySet(), 45, price ?: 0,
            "https://example.org", price != null, AttractionDetails(city, "", "", "", "", emptyList(), true))

    private fun conditions(time: AvailableTime, budget: Int) =
        TripConditions(origin, time, budget, departureEpochSeconds = leaving)

    private val spots = (1..60).map { spot("公園$it", 1.0 + it * .05, "桃園市", "桃園區") } +
        listOf("新北市" to 12.0, "臺北市" to 22.0, "基隆市" to 34.0, "新竹縣" to 30.0).flatMap { (city, km) ->
            (1..8).map { spot("$city$it", km + it * .1, city, "第${it}區") }
        } + (1..8).map { spot("收費$it", 12.0 + it, "桃園市", "收${it}區", 100 + it * 20) }

    @Test fun moreTimeReachesMoreCountiesAndStillGetsBack() {
        val day = PlanningCatalog.recommend(conditions(AvailableTime.ONE_DAY, 0), catalogue = spots).take(20)
        val short = PlanningCatalog.recommend(conditions(AvailableTime.TWO_HOURS, 0), catalogue = spots).take(20)
        assertEquals(5, day.map { it.city }.distinct().size)
        assertTrue(day.count { it.town == "桃園市桃園區" } <= 6)
        assertEquals(setOf("桃園市", "新北市"), short.map { it.city }.toSet())
        assertTrue(short.all { PlanningCatalog.estimatedVisitMinutes(origin, it) <= 120 })
    }

    @Test fun aLargerBudgetBringsInPlacesThatCostSomething() {
        fun paid(budget: Int) = PlanningCatalog.recommend(conditions(AvailableTime.ONE_DAY, budget), catalogue = spots)
            .take(20).count { it.isPaid }
        assertEquals(0, paid(0))
        assertTrue(paid(300) in 1..5)
        assertTrue(paid(1000) in 6..8)
    }

    @Test fun automaticPlanIsVariedSpendsWithinBudgetAndChangesWhenAskedAgain() {
        val conditions = conditions(AvailableTime.ONE_DAY, 1000)
        val first = requireNotNull(RoutePlanner.automatic(conditions, spots))
        assertTrue(first.stops.map { it.city }.distinct().size >= 2)
        assertTrue(first.stops.count { it.town == "桃園市桃園區" } <= 2)
        assertTrue(first.admissionTwd in 200..1000)
        assertTrue(first.totalMinutes <= 480)
        val again = requireNotNull(RoutePlanner.automatic(conditions, spots, first.stops.map { it.id }.toSet()))
        assertTrue(again.stops.count { stop -> first.stops.any { it.id == stop.id } } <= 1)
    }

    @Test fun mergedCatalogueSkipsBuiltInSpotsAndIsReused() {
        val builtIn = listOf(spot("甲", 1.0, "桃園市", "甲區").copy(id = "tw:1"))
        val downloaded = listOf(spot("乙", 2.0, "桃園市", "乙區").copy(id = "ntpc:1"),
            spot("甲", 1.0, "桃園市", "甲區"), spot("甲", 9.0, "臺北市", "甲區"))
        val catalogue = SpotCatalogue()
        val merged = catalogue.merge(builtIn, downloaded)
        assertEquals(listOf("桃園市", "臺北市"), merged.map { it.city })
        assertTrue(merged === catalogue.merge(builtIn, downloaded))
    }
}
