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

    private val picks = FeaturedSpots.picks.filterValues { it.priceTwd != null }.keys.take(8)
    private val tickets = picks.mapIndexed { index, (city, name) -> spot(name, 13.0 + index, city, "票${index}區", 120 + index * 20) }

    private val spots = (1..60).map { spot("公園$it", 1.0 + it * .05, "桃園市", "桃園區") } +
        listOf("新北市" to 12.0, "臺北市" to 22.0, "基隆市" to 34.0, "新竹縣" to 30.0).flatMap { (city, km) ->
            (1..8).map { spot("$city$it", km + it * .1, city, "第${it}區") }
        } + tickets

    @Test fun moreTimeReachesMoreCountiesAndStillGetsBack() {
        val day = PlanningCatalog.recommend(conditions(AvailableTime.ONE_DAY, 0), catalogue = spots).take(20)
        val short = PlanningCatalog.recommend(conditions(AvailableTime.TWO_HOURS, 0), catalogue = spots).take(20)
        assertEquals(5, day.map { it.city }.distinct().size)
        assertTrue(day.count { it.town == "桃園市桃園區" } <= 6)
        assertEquals(setOf("桃園市", "新北市"), short.map { it.city }.toSet())
        assertTrue(short.all { PlanningCatalog.estimatedVisitMinutes(origin, it) <= 120 })
    }

    @Test fun aTicketPriceAloneIsNoReasonToRecommendAPlace() {
        val factories = (1..8).map { spot("第${it}觀光工廠", 12.0 + it, "桃園市", "收${it}區", 100 + it * 20) }
        val free = factories.map { it.copy(id = it.id + "免費", location = it.location.copy(name = it.location.name + "二館"),
            admissionTwd = 0, feeKnown = false) }
        val conditions = conditions(AvailableTime.ONE_DAY, 1000)
        val scores = PlanningCatalog.scored(conditions, "", factories + free).groupBy({ it.spot.isPaid }, { it.score })
        assertEquals(scores[true], scores[false])
        val plan = requireNotNull(RoutePlanner.automatic(conditions, factories + free))
        assertEquals(0, plan.stops.count { it.isPaid })
    }

    @Test fun recommendedPlacesComeBeforeEqualOnes() {
        val pick = spot("大溪老街", 12.0, "桃園市", "大溪區")
        val same = spot("另一條老街", 12.0, "桃園市", "龍潭區")
        assertEquals(listOf(pick, same), PlanningCatalog.recommend(conditions(AvailableTime.HALF_DAY, 0), catalogue = listOf(same, pick)))
    }

    @Test fun rainMovesShelteredPlacesForwardAndHikesBack() {
        val hike = spot("山上步道", 3.0, "桃園市", "甲區")
        val museum = spot("鐵路博物館", 9.0, "桃園市", "乙區")
        fun order(rainy: Boolean) = PlanningCatalog.recommend(conditions(AvailableTime.HALF_DAY, 0), "", listOf(hike, museum), rainy)
        assertEquals(listOf(hike, museum), order(false))
        assertEquals(listOf(museum, hike), order(true))
    }

    @Test fun nightMarketsAreForTheEveningAndMuseumsForTheDayWhenNobodyPublishedTheirHours() {
        val market = spot("中壢觀光夜市", 3.0, "桃園市", "中壢區")
        val museum = spot("鐵路博物館", 3.0, "桃園市", "乙區")
        fun suggested(time: String) = PlanningCatalog.recommend(conditions(AvailableTime.HALF_DAY, 0)
            .copy(departureEpochSeconds = TripClock.parse(time)), catalogue = listOf(market, museum))
        assertEquals(listOf(museum), suggested("2026-12-23 09:00"))
        assertEquals(listOf(market), suggested("2026-12-23 17:00"))
        // The guess stays internal: the app still says the hours are not confirmed.
        assertTrue(market.openingWindows.isEmpty())
    }

    @Test fun ticketedPlacesAndMuseumsAreOnlyPlannedWhenTheVisitEndsByFive() {
        val garden = spot("林家花園", 3.0, "新北市", "板橋區", 80)
        val museum = spot("鐵路博物館", 4.0, "桃園市", "乙區")
        val street = spot("另一條老街", 5.0, "桃園市", "丙區")
        fun fits(spot: LocalAttraction, time: String) = TripClock.suits(spot, TripClock.parse(time))
        for (place in listOf(garden, museum)) {
            assertTrue(fits(place, "2026-12-23 16:00"))
            assertTrue(!fits(place, "2026-12-23 16:30"))
        }
        assertTrue(fits(street, "2026-12-23 16:59"))
        val late = conditions(AvailableTime.HALF_DAY, 500).copy(departureEpochSeconds = TripClock.parse("2026-12-23 16:20"))
        assertEquals(listOf(street), requireNotNull(RoutePlanner.automatic(late, listOf(garden, museum, street))).stops)
        assertTrue(garden.openingWindows.isEmpty())
    }

    @Test fun trailsAndTheWatersideAreForDaylightButStayTheUsersChoice() {
        for (name in listOf("大棟山", "青龍嶺", "擎天崗", "大尖山風景區")) assertEquals(name, SpotKind.TRAIL, spot(name, 3.0, "新北市", "甲區").kind)
        for (name in listOf("法鼓山", "乳姑山", "圓山大飯店", "龜山島")) assertTrue(name, spot(name, 3.0, "新北市", "甲區").kind != SpotKind.TRAIL)
        val trail = spot("山上步道", 3.0, "桃園市", "甲區")
        val waterfall = spot("深山瀑布", 4.0, "桃園市", "乙區")
        val street = spot("另一條老街", 5.0, "桃園市", "丙區")
        val all = listOf(trail, waterfall, street)
        fun leavingAt(time: String) = conditions(AvailableTime.HALF_DAY, 0).copy(departureEpochSeconds = TripClock.parse(time))
        fun suggested(time: String) = PlanningCatalog.recommend(leavingAt(time), catalogue = all).toSet()
        assertEquals(all.toSet(), suggested("2026-12-26 13:00"))
        assertEquals(setOf(street), suggested("2026-12-26 17:00"))
        val plan = requireNotNull(RoutePlanner.automatic(leavingAt("2026-12-26 16:00"), all))
        plan.stops.zip(plan.arrivals()).filter { (stop, _) -> stop != street }
            .forEach { (stop, arrival) -> assertTrue(stop.location.name, TripClock.minuteOfDay(arrival) < 17 * 60) }
        // Picked by hand after dark, the trail moves back but stays, without any claim about its opening hours.
        val evening = leavingAt("2026-12-26 18:00")
        val chosen = (RoutePlanner.arrange(evening, listOf(trail, street)) as RouteResult.Ready).route
        assertEquals(listOf(street, trail), chosen.stops)
        assertEquals(null, TripClock.visit(trail, evening.departureEpochSeconds))
        assertTrue(trail.openingWindows.isEmpty())
    }

    @Test fun aFullDayLeavesAnHourToEatAroundNoon() {
        val plan = requireNotNull(RoutePlanner.automatic(conditions(AvailableTime.ONE_DAY, 0), spots))
        val index = plan.stops.indexOfFirst { it.details?.mealMinutes == 60 }
        assertTrue(index >= 0)
        assertEquals(1, plan.stops.count { it.details?.mealMinutes != null })
        val arrival = TripClock.minuteOfDay(plan.arrivals()[index])
        assertTrue(arrival <= 13 * 60 + 15 && arrival + plan.stops[index].visitMinutes >= 12 * 60)
        assertEquals(plan, RoutePlanner.withMeal(plan))
        val short = requireNotNull(RoutePlanner.automatic(conditions(AvailableTime.HALF_DAY, 0), spots))
        assertTrue(short.stops.none { it.details?.mealMinutes != null })
    }

    @Test fun aMealDoesNotCauseAClosingWarning() {
        val museum = spot("鐵路博物館", 9.0, "桃園市", "乙區").let {
            it.copy(visitMinutes = 105, details = it.details?.copy(hours = "09:00-12:00", mealMinutes = 60))
        }
        assertEquals(null, TripClock.visit(museum, TripClock.parse("2026-12-23 11:10")))
        assertEquals(TripClock.Visit.ClosesEarly(720), TripClock.visit(museum, TripClock.parse("2026-12-23 11:30")))
    }

    @Test fun aLargerBudgetBringsInPlacesThatCostSomething() {
        fun paid(budget: Int) = PlanningCatalog.recommend(conditions(AvailableTime.ONE_DAY, budget), catalogue = spots)
            .take(20).count { it.isPaid }
        assertEquals(0, paid(0))
        assertTrue("${paid(300)}", paid(300) in 1..8)
        assertTrue("${paid(1000)}", paid(1000) in maxOf(6, paid(300))..8)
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
}
