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

    fun suggest(route: TripRoute): TripRoute? {
        val points = listOf(route.conditions.departure) + route.stops.map { it.location }
        if (points.any { PlanningCatalog.distanceKm(it, stop.location) < 0.25 }) return null
        if (points.none { PlanningCatalog.distanceKm(it, stop.location) <= 8 }) return null
        return (0..route.stops.size).mapNotNull { index ->
            val withRest = route.stops.toMutableList().apply { add(index, stop) }
            (RoutePlanner.inOrder(route.conditions, withRest) as? RouteResult.Ready)?.route
        }.filter { candidate ->
            val arrivals = candidate.arrivals()
            candidate.travelMinutes - route.travelMinutes <= 15 &&
                candidate.stops.withIndex().none { (index, spot) ->
                    TripClock.isOpen(spot, arrivals.getOrNull(index)) == false
                }
        }.minByOrNull { it.travelMinutes }
    }
}
