package com.example.wheretogo

import kotlin.math.abs
import kotlin.math.ceil

/** Shared planning assumption; this does not use a roads or live traffic service. */
object TravelEstimate {
    private const val DISTANCE_FACTOR = 1.5
    private const val AVERAGE_KMH = 45.0
    fun roadKm(straightDistanceKm: Double): Double = straightDistanceKm * DISTANCE_FACTOR

    fun minutes(straightDistanceKm: Double): Long {
        require(straightDistanceKm.isFinite() && straightDistanceKm >= 0)
        return ceil(straightDistanceKm * DISTANCE_FACTOR * 60 / AVERAGE_KMH).toLong()
    }

    /** The ride from the last stop back to the departure. */
    fun returnMinutes(departure: Departure, stops: List<LocalAttraction>): Long =
        stops.lastOrNull()?.let { minutes(PlanningCatalog.distanceKm(it.location, departure)) } ?: 0
}

data class TripRoute(
    val conditions: TripConditions,
    val stops: List<LocalAttraction>,
    val straightDistanceKm: Double,
    val travelMinutes: Long,
    val visitMinutes: Long,
    val admissionTwd: Long,
    val timings: List<StopTiming> = emptyList(),
    // Not part of travelMinutes. Zero for old saved trips, whose travel time already includes it.
    val returnMinutes: Long = TravelEstimate.returnMinutes(conditions.departure, stops)
) {
    val totalMinutes: Long get() = travelMinutes + visitMinutes + returnMinutes
    val knownCostTwd: Long get() = admissionTwd + conditions.fixedCostTwd
    fun arrivals(): List<Long> = conditions.departureEpochSeconds?.let { ItineraryTiming.arrivalTimes(it, timings) }.orEmpty()
    fun backAt(): Long? = conditions.departureEpochSeconds?.plus(totalMinutes * 60)
}

sealed class RouteResult {
    object NoSelection : RouteResult()
    data class Ready(val route: TripRoute) : RouteResult()
    data class ExceedsLimits(val route: TripRoute, val minutesOver: Long, val budgetOver: Long) : RouteResult()
}

object RoutePlanner {
    /** Nearest-neighbour order that visits places already open first; not a claim of the shortest road route. */
    fun arrange(conditions: TripConditions, selected: List<LocalAttraction>): RouteResult {
        if (selected.isEmpty()) return RouteResult.NoSelection
        require(selected.map { it.id }.distinct().size == selected.size) { "Duplicate stop IDs" }
        val remaining = selected.toMutableList()
        val ordered = mutableListOf<LocalAttraction>()
        var current = conditions.departure
        var clock = conditions.departureEpochSeconds
        while (remaining.isNotEmpty()) {
            val (next, km) = remaining.asSequence().map { it to PlanningCatalog.distanceKm(current, it.location) }
                .minWith(compareBy<Pair<LocalAttraction, Double>> { (spot, distance) ->
                    !TripClock.suits(spot, clock?.plus(TravelEstimate.minutes(distance) * 60))
                }.thenBy { it.second }.thenBy { it.first.id })
            clock = clock?.plus((TravelEstimate.minutes(km) + next.visitMinutes) * 60)
            ordered.add(next)
            remaining.remove(next)
            current = next.location
        }
        return inOrder(conditions, ordered)
    }

    fun inOrder(conditions: TripConditions, ordered: List<LocalAttraction>): RouteResult {
        if (ordered.isEmpty()) return RouteResult.NoSelection
        require(ordered.map { it.id }.distinct().size == ordered.size) { "Duplicate stop IDs" }
        var current = conditions.departure
        var distance = 0.0
        val timings = ordered.map { stop ->
            val km = PlanningCatalog.distanceKm(current, stop.location)
            current = stop.location
            distance += km
            StopTiming(TravelEstimate.minutes(km), stop.visitMinutes.toLong())
        }
        val route = buildRoute(conditions, ordered, distance, timings)
        val minutesOver = (route.totalMinutes - conditions.availableTime.minutes).coerceAtLeast(0)
        val budgetOver = (route.knownCostTwd - conditions.budgetTwd).coerceAtLeast(0)
        return if (minutesOver > 0 || budgetOver > 0) RouteResult.ExceedsLimits(route, minutesOver, budgetOver)
        else RouteResult.Ready(route)
    }

    private fun mostStops(time: AvailableTime) = when (time) {
        AvailableTime.TWO_HOURS -> 3
        AvailableTime.HALF_DAY -> 4
        AvailableTime.ONE_DAY -> 6
    }

    /**
     * Picks one place worth the trip, then adds stops where they cost the least extra riding.
     * New areas and new kinds of places count in a stop's favour, and so does a recommended place
     * with a ticket while the budget allows it. Stops in [seen] count less, so asking again gives another plan.
     * Longer outings keep some time free for a break on the way, and a full day also for a meal.
     */
    fun automatic(conditions: TripConditions, candidates: List<LocalAttraction>,
                  seen: Set<String> = emptySet(), rainy: Boolean = false): TripRoute? {
        val pool = PlanningCatalog.scored(conditions, "", candidates, rainy).take(400)
        val reach = PlanningCatalog.reachKm(conditions.availableTime)
        val limit = conditions.availableTime.minutes
        val spendingGoal = conditions.admissionBudgetTwd * .6
        val most = mostStops(conditions.availableTime)
        // Riding times are rough, so leave a little room before the time runs out.
        val usable = limit * .95 - when (conditions.availableTime) {
            AvailableTime.TWO_HOURS -> 0
            AvailableTime.HALF_DAY -> BREAK_MINUTES
            AvailableTime.ONE_DAY -> BREAK_MINUTES + MEAL_MINUTES
        }
        val home = pool.minByOrNull { it.distanceKm }?.spot?.city
        val sameCity = if (conditions.availableTime == AvailableTime.ONE_DAY) .12 else .06
        val chosen = mutableListOf<LocalAttraction>()
        var route: TripRoute? = null
        while (chosen.size < most) {
            val spent = chosen.sumOf { if (it.feeKnown) it.admissionTwd else 0 }
            val wantsPaid = spent < spendingGoal && chosen.count { it.isPaid } * 2 < most
            val options = pool.mapNotNull { candidate ->
                val spot = candidate.spot
                if (chosen.any { it.id == spot.id || samePlace(it, spot) }) return@mapNotNull null
                val (position, extra) = cheapestPosition(conditions.departure, chosen, spot)
                val riding = 1.6 * extra / limit
                var gain = candidate.score - riding
                if (chosen.isEmpty() && conditions.availableTime != AvailableTime.TWO_HOURS) {
                    // The first stop decides how far the outing goes; later ones fill in the way there and back.
                    gain += riding - (if (candidate.distanceKm in reach * .5..reach) 0.0 else .3) -
                        (if (spot.city == home) .2 else 0.0)
                }
                gain -= .15 * chosen.count { it.kind == spot.kind } + .12 * chosen.count { it.town == spot.town } +
                    sameCity * chosen.count { it.city == spot.city }
                if (spot.id in seen) gain -= .4
                if (spot.isPaid) gain += if (wantsPaid && spot.isFeatured) .25 else -.1
                Triple(spot, position, gain)
            }.sortedWith(compareByDescending<Triple<LocalAttraction, Int, Double>> { it.third }.thenBy { it.first.id })
            val next = options.firstNotNullOfOrNull { (spot, position, _) ->
                val stops = chosen.toMutableList().apply { add(position, spot) }
                (inOrder(conditions, stops) as? RouteResult.Ready)?.route?.takeIf { ready ->
                    val arrivals = ready.arrivals()
                    ready.totalMinutes <= usable && fitsHours(stops, arrivals)
                }
            } ?: break
            route = next
            chosen.clear()
            chosen.addAll(next.stops)
        }
        return route?.let(::withMeal)
    }

    private fun fitsHours(stops: List<LocalAttraction>, arrivals: List<Long>): Boolean = stops.indices.all {
        val arrival = arrivals.getOrNull(it)
        TripClock.visit(stops[it], arrival) == null && TripClock.suits(stops[it], arrival)
    }

    /**
     * Plans an hour to eat into a full day, at the stop where people are around noon, or else around six.
     * The route stays as it is when it is shorter, already has a meal, or has no room for one.
     */
    fun withMeal(route: TripRoute): TripRoute {
        val arrivals = route.arrivals()
        if (route.conditions.availableTime != AvailableTime.ONE_DAY || arrivals.size != route.stops.size ||
            route.stops.any { it.details?.mealMinutes != null }) return route
        val wasOpen = fitsHours(route.stops, arrivals)
        for (mealtime in listOf(12 * 60, 18 * 60)) {
            val candidates = route.stops.indices.filter { !route.stops[it].isRest && route.stops[it].details != null }
                .map { index ->
                    val arrival = TripClock.minuteOfDay(arrivals[index])
                    val leaving = arrival + route.stops[index].visitMinutes
                    index to if (mealtime in arrival..leaving) 0 else minOf(abs(arrival - mealtime), abs(leaving - mealtime))
                }
                .filter { (_, off) -> off <= 75 }
                .sortedWith(compareBy({ (index, _) -> route.stops[index].kind != SpotKind.FOOD }, { (_, off) -> off }))
            for ((index, _) in candidates) {
                val stop = route.stops[index]
                val stops = route.stops.toMutableList()
                stops[index] = stop.copy(visitMinutes = stop.visitMinutes + MEAL_MINUTES,
                    details = stop.details?.copy(mealMinutes = MEAL_MINUTES))
                val fed = (inOrder(route.conditions, stops) as? RouteResult.Ready)?.route ?: continue
                if (!wasOpen || fitsHours(stops, fed.arrivals())) return fed
            }
        }
        return route
    }

    private const val BREAK_MINUTES = 20
    private const val MEAL_MINUTES = 60

    /** Where a stop adds the least riding to a round trip, and how many minutes that is. */
    private fun cheapestPosition(departure: Departure, stops: List<LocalAttraction>, spot: LocalAttraction): Pair<Int, Long> {
        var best = 0
        var least = Double.POSITIVE_INFINITY
        for (index in 0..stops.size) {
            val before = stops.getOrNull(index - 1)?.location ?: departure
            val after = stops.getOrNull(index)?.location ?: departure
            val extra = PlanningCatalog.distanceKm(before, spot.location) +
                PlanningCatalog.distanceKm(spot.location, after) - PlanningCatalog.distanceKm(before, after)
            if (extra < least) { best = index; least = extra }
        }
        return best to TravelEstimate.minutes(least.coerceAtLeast(0.0))
    }

    /** "虎頭山公園" and "虎頭山公園全齡友善步道" are one visit, and so are two entries at one address. */
    private fun samePlace(a: LocalAttraction, b: LocalAttraction): Boolean {
        val distance = PlanningCatalog.distanceKm(a.location, b.location)
        return distance < .08 || distance < 3 &&
            a.location.name.take(3).length == 3 && a.location.name.take(3) == b.location.name.take(3)
    }

    private fun buildRoute(conditions: TripConditions, stops: List<LocalAttraction>, distance: Double,
                           timings: List<StopTiming>): TripRoute =
        TripRoute(conditions, stops.toList(), distance, timings.sumOf { it.travelMinutes },
            timings.sumOf { it.visitMinutes }, stops.sumOf { if (it.feeKnown) it.admissionTwd.toLong() else 0L }, timings)
}
