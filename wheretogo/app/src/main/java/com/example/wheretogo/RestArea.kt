package com.example.wheretogo

/** Suggests one short break on the way, never on the route unless the user adds it. */
internal object RestArea {
    val stop = LocalAttraction(
        id = "rest:sanzhi-visitor-centre",
        location = Departure("三芝遊客中心", 25.24899, 121.50774),
        address = "新北市三芝區埔坪里埔頭坑164-2號",
        preferences = emptySet(),
        visitMinutes = 15,
        admissionTwd = 0,
        sourceUrl = "https://newtaipei.travel/zh-tw/attractions/detail/109609"
    )

    private const val MOST_EXTRA_MINUTES = 15L
    // Below this nobody needs a break.
    private const val LEAST_RIDING_MINUTES = 20L
    private val CENTRE = Regex("遊客(?:服務)?中心|旅遊服務中心|服務區|驛站")
    private val PARK = Regex("公園")
    // Parks in name only: a day out, a monument or somewhere without a place to sit down.
    private val UNSUITABLE = Regex("國家|遊樂|步道|遺址|歷史|墓|紀念|酒店|海上|動物|關閉|暫停")

    private class Option(val rest: LocalAttraction, val position: Int, val value: Double)

    /** Visitor centres, service areas and free parks close to the way, preferably halfway along a long ride. */
    fun suggest(route: TripRoute, catalogue: List<LocalAttraction> = emptyList()): TripRoute? {
        if (route.stops.any { it.isRest } || route.travelMinutes + route.returnMinutes < LEAST_RIDING_MINUTES) return null
        val home = route.conditions.departure
        val points = listOf(home) + route.stops.map { it.location } + home
        val options = ArrayList<Option>()
        for (place in listOf(stop) + catalogue.filter(::isRestPlace)) {
            val from = points.map { PlanningCatalog.distanceKm(it, place.location) }
            // Next to a stop or the start, a break of its own makes no sense.
            if (from.min() < .25) continue
            for (index in 0 until points.lastIndex) {
                val leg = PlanningCatalog.distanceKm(points[index], points[index + 1])
                val extra = from[index] + from[index + 1] - leg
                if (TravelEstimate.minutes(extra.coerceAtLeast(0.0)) > MOST_EXTRA_MINUTES) continue
                options += Option(place, index, extra - .3 * leg - if (CENTRE.containsMatchIn(place.location.name)) 1.0 else 0.0)
            }
        }
        options.sortBy { it.value }
        return options.asSequence().take(40).mapNotNull { option ->
            val rest = if (option.rest.isRest) option.rest
                else option.rest.copy(id = "rest:${option.rest.id}", visitMinutes = stop.visitMinutes, admissionTwd = 0)
            val stops = route.stops.toMutableList().apply { add(option.position, rest) }
            (RoutePlanner.inOrder(route.conditions, stops) as? RouteResult.Ready)?.route
        }.firstOrNull { candidate ->
            val arrivals = candidate.arrivals()
            candidate.stops.withIndex().none { (index, spot) ->
                val arrival = arrivals.getOrNull(index)
                TripClock.isOpen(spot, arrival) == false || (spot.isRest && arrival != null &&
                    TripClock.isOpen(spot, arrival + spot.visitMinutes * 60L - 1) == false)
            }
        }
    }

    private fun isRestPlace(spot: LocalAttraction): Boolean {
        val name = spot.location.name
        return !spot.isPaid && !spot.isFeatured && !UNSUITABLE.containsMatchIn(name) &&
            (CENTRE.containsMatchIn(name) || PARK.containsMatchIn(name))
    }
}
