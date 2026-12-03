package com.example.wheretogo

internal object RestArea {
    val stop = LocalAttraction(
        id = "rest:sanzhi-visitor-centre",
        location = Departure("三芝遊客中心", 25.24899, 121.50774),
        address = "新北市三芝區埔坪里埔頭坑164-2號",
        preferences = emptySet(),
        visitMinutes = 20,
        admissionTwd = 0,
        sourceUrl = "https://newtaipei.travel/zh-tw/attractions/detail/109609"
    )

    // Reviewed facilities from the official bundled catalogue. Their coordinates and fees stay in the catalogue.
    private val candidateIds = setOf(
        "tw:Attraction_A15011300H_020615", // 極東公園
        "tw:Attraction_A15011300H_010078", // 東港榕樹公園
        "tw:Attraction_A15011300H_010095"  // 南方澳遊客中心
    )

    fun suggest(route: TripRoute, catalogue: List<LocalAttraction> = emptyList()): TripRoute? {
        if (route.stops.any { it.isRest }) return null
        val points = listOf(route.conditions.departure) + route.stops.map { it.location }
        val candidates = listOf(stop) + catalogue.filter { it.id in candidateIds }.map { spot ->
            val details = spot.details?.let {
                if (it.hours == "每日09:00-17:00" && it.windows.isEmpty()) {
                    it.copy(windows = listOf(OpeningWindow(127, 9 * 60, 17 * 60)))
                } else it
            }
            spot.copy(id = "rest:${spot.id}", visitMinutes = stop.visitMinutes, details = details)
        }
        return candidates.asSequence().filter { rest ->
            points.minOf { PlanningCatalog.distanceKm(it, rest.location) } in 0.25..8.0
        }.flatMap { rest ->
            route.stops.indices.asSequence().mapNotNull { index ->
                val withRest = route.stops.toMutableList().apply { add(index, rest) }
                (RoutePlanner.inOrder(route.conditions, withRest) as? RouteResult.Ready)?.route
            }
        }.filter { candidate ->
            if (candidate.travelMinutes - route.travelMinutes > 15) return@filter false
            val arrivals = candidate.arrivals()
            candidate.stops.withIndex().none { (index, spot) ->
                val arrival = arrivals.getOrNull(index)
                TripClock.isOpen(spot, arrival) == false ||
                    (spot.isRest && arrival != null &&
                        TripClock.isOpen(spot, arrival + spot.visitMinutes * 60L - 1) == false)
            }
        }.minWithOrNull(compareBy<TripRoute> { it.travelMinutes }.thenBy { it.straightDistanceKm })
    }
}
