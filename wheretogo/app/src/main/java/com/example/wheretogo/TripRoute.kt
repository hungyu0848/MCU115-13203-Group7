package com.example.wheretogo

import kotlin.math.ceil

/** Shared planning assumption; this does not use a roads or live traffic service. */
object TravelEstimate {
    private const val DISTANCE_FACTOR = 1.5
    private const val AVERAGE_KMH = 45.0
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
                    TripClock.isOpen(spot, clock?.plus(TravelEstimate.minutes(distance) * 60)) == false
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

    fun automatic(conditions: TripConditions, candidates: List<LocalAttraction>): TripRoute? {
        val remaining = PlanningCatalog.recommend(conditions, catalogue = candidates).toMutableList()
        val chosen = mutableListOf<LocalAttraction>()
        val timings = mutableListOf<StopTiming>()
        var origin = conditions.departure
        var elapsed = 0L
        var knownCost = conditions.fixedCostTwd
        var distance = 0.0
        while (remaining.isNotEmpty()) {
            var bestIndex = -1
            var bestDistance = Double.POSITIVE_INFINITY
            var bestTravel = 0L
            for ((index, spot) in remaining.withIndex()) {
                if (knownCost + (if (spot.feeKnown) spot.admissionTwd else 0) > conditions.budgetTwd) continue
                val km = PlanningCatalog.distanceKm(origin, spot.location)
                if (km >= bestDistance) continue
                val travel = TravelEstimate.minutes(km)
                if (elapsed + travel + spot.visitMinutes +
                    TravelEstimate.returnMinutes(conditions.departure, listOf(spot)) > conditions.availableTime.minutes ||
                    TripClock.isOpen(spot, conditions.departureEpochSeconds?.plus((elapsed + travel) * 60)) == false) continue
                bestIndex = index
                bestDistance = km
                bestTravel = travel
                // The first stop follows recommendation rank. Later stops use nearest feasible distance.
                if (chosen.isEmpty()) break
            }
            if (bestIndex < 0) break
            val next = remaining.removeAt(bestIndex)
            require(chosen.none { it.id == next.id }) { "Duplicate stop IDs" }
            chosen.add(next)
            timings.add(StopTiming(bestTravel, next.visitMinutes.toLong()))
            origin = next.location
            elapsed += bestTravel + next.visitMinutes
            distance += bestDistance
            if (next.feeKnown) knownCost += next.admissionTwd
        }
        return if (chosen.isEmpty()) null else buildRoute(conditions, chosen, distance, timings)
    }

    private fun buildRoute(conditions: TripConditions, stops: List<LocalAttraction>, distance: Double,
                           timings: List<StopTiming>): TripRoute =
        TripRoute(conditions, stops.toList(), distance, timings.sumOf { it.travelMinutes },
            timings.sumOf { it.visitMinutes }, stops.sumOf { if (it.feeKnown) it.admissionTwd.toLong() else 0L }, timings)
}
