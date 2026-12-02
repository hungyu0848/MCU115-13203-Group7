package com.example.wheretogo

import kotlin.math.ceil

/** Shared planning assumption; this does not use a roads or live traffic service. */
object TravelEstimate {
    fun minutes(straightDistanceKm: Double): Long {
        require(straightDistanceKm.isFinite() && straightDistanceKm >= 0)
        return ceil(straightDistanceKm * 1.5 / 25 * 60).toLong()
    }
}

data class TripRoute(
    val conditions: TripConditions,
    val stops: List<LocalAttraction>,
    val straightDistanceKm: Double,
    val travelMinutes: Long,
    val visitMinutes: Long,
    val admissionTwd: Long
) {
    val totalMinutes: Long get() = travelMinutes + visitMinutes
    val knownCostTwd: Long get() = admissionTwd + (conditions.transportCostTwd ?: 0)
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
        var distance = 0.0
        while (remaining.isNotEmpty()) {
            val next = remaining.minWith(compareBy<LocalAttraction> {
                PlanningCatalog.distanceKm(current, it.location)
            }.thenBy { it.id })
            distance += PlanningCatalog.distanceKm(current, next.location)
            ordered.add(next)
            remaining.remove(next)
            current = next.location
        }
        // Keep the same round-trip assumption used by the individual recommendation filter.
        distance += PlanningCatalog.distanceKm(current, conditions.departure)
        val route = TripRoute(conditions, ordered.toList(), distance, TravelEstimate.minutes(distance),
            ordered.sumOf { it.visitMinutes.toLong() }, ordered.sumOf { it.admissionTwd.toLong() })
        val minutesOver = (route.totalMinutes - conditions.availableTime.minutes).coerceAtLeast(0)
        val budgetOver = (route.knownCostTwd - conditions.budgetTwd).coerceAtLeast(0)
        return if (minutesOver > 0 || budgetOver > 0) RouteResult.ExceedsLimits(route, minutesOver, budgetOver)
        else RouteResult.Ready(route)
    }
}
