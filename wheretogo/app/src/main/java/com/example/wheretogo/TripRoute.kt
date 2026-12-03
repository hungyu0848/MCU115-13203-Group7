package com.example.wheretogo

import kotlin.math.ceil

/** Shared planning assumption; this does not use a roads or live traffic service. */
object TravelEstimate {
    private const val DISTANCE_FACTOR = 1.5
    private const val AVERAGE_KMH = 25.0
    fun minutes(straightDistanceKm: Double): Long {
        require(straightDistanceKm.isFinite() && straightDistanceKm >= 0)
        return ceil(straightDistanceKm * DISTANCE_FACTOR * 60 / AVERAGE_KMH).toLong()
    }
}

data class TripRoute(
    val conditions: TripConditions,
    val stops: List<LocalAttraction>,
    val straightDistanceKm: Double,
    val travelMinutes: Long,
    val visitMinutes: Long,
    val admissionTwd: Long,
    val timings: List<StopTiming> = emptyList()
) {
    val totalMinutes: Long get() = travelMinutes + visitMinutes
    val knownCostTwd: Long get() = admissionTwd + conditions.fixedCostTwd
    fun arrivals(): List<Long> = conditions.departureEpochSeconds?.let { ItineraryTiming.arrivalTimes(it, timings) }.orEmpty()
}

sealed class RouteResult {
    object NoSelection : RouteResult()
    data class Ready(val route: TripRoute) : RouteResult()
    data class ExceedsLimits(val route: TripRoute, val minutesOver: Long, val budgetOver: Long) : RouteResult()
}

object RoutePlanner {
    /** Deterministic nearest-neighbour order; not a claim of the shortest road route. */
    fun arrange(conditions: TripConditions, selected: List<LocalAttraction>): RouteResult {
        if (selected.isEmpty()) return RouteResult.NoSelection
        require(selected.map { it.id }.distinct().size == selected.size) { "Duplicate stop IDs" }
        val remaining = selected.toMutableList()
        val ordered = mutableListOf<LocalAttraction>()
        var current = conditions.departure
        while (remaining.isNotEmpty()) {
            val next = remaining.asSequence().map { it to PlanningCatalog.distanceKm(current, it.location) }
                .minWith(compareBy<Pair<LocalAttraction, Double>> { it.second }.thenBy { it.first.id }).first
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
        val route = TripRoute(conditions, ordered.toList(), distance, timings.sumOf { it.travelMinutes },
            timings.sumOf { it.visitMinutes }, ordered.filter { it.feeKnown }.sumOf { it.admissionTwd.toLong() }, timings)
        val minutesOver = (route.totalMinutes - conditions.availableTime.minutes).coerceAtLeast(0)
        val budgetOver = (route.knownCostTwd - conditions.budgetTwd).coerceAtLeast(0)
        return if (minutesOver > 0 || budgetOver > 0) RouteResult.ExceedsLimits(route, minutesOver, budgetOver)
        else RouteResult.Ready(route)
    }

    fun automatic(conditions: TripConditions, candidates: List<LocalAttraction>): TripRoute? {
        val remaining = PlanningCatalog.recommend(conditions, catalogue = candidates).toMutableList()
        val chosen = mutableListOf<LocalAttraction>()
        var result: TripRoute? = null
        while (remaining.isNotEmpty()) {
            val origin = chosen.lastOrNull()?.location ?: conditions.departure
            val elapsed = result?.totalMinutes ?: 0L
            val knownCost = result?.knownCostTwd ?: conditions.fixedCostTwd
            val next = remaining.asSequence()
                .mapIndexed { index, spot -> Triple(spot, PlanningCatalog.distanceKm(origin, spot.location), index) }
                .filter { (spot, distance) ->
                    val travel = TravelEstimate.minutes(distance)
                    elapsed + travel + spot.visitMinutes <= conditions.availableTime.minutes &&
                        knownCost + (if (spot.feeKnown) spot.admissionTwd else 0) <= conditions.budgetTwd &&
                        TripClock.isOpen(spot, conditions.departureEpochSeconds?.plus((elapsed + travel) * 60)) != false
                }
                .minWithOrNull(compareBy<Triple<LocalAttraction, Double, Int>> {
                    if (chosen.isEmpty()) it.third.toDouble() else it.second
                }.thenBy { it.third })?.first ?: break
            chosen.add(next)
            remaining.remove(next)
            result = (inOrder(conditions, chosen) as? RouteResult.Ready)?.route ?: break
        }
        return result
    }
}
