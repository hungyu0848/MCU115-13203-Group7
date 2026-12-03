package com.example.wheretogo

/** The time limit includes travel, as specified by the conditions screen. */
enum class AvailableTime(val minutes: Int) {
    TWO_HOURS(120), HALF_DAY(240), ONE_DAY(480)
}

enum class PlacePreference {
    NATURE, HISTORY, FOOD, PHOTOGRAPHY, OUTDOORS
}

/** Resolve the departure location before distance-based recommendations run. */
data class Departure(val name: String, val latitude: Double, val longitude: Double) {
    init {
        require(name.isNotBlank()) { "Departure name is required" }
        require(latitude.isFinite() && latitude in -90.0..90.0) { "Invalid latitude" }
        require(longitude.isFinite() && longitude in -180.0..180.0) { "Invalid longitude" }
    }
}

data class TripConditions(
    val departure: Departure,
    val availableTime: AvailableTime,
    val budgetTwd: Int,
    // Empty preferences mean mixed recommendations, matching the approved UI.
    val preferences: Set<PlacePreference> = emptySet(),
    val transportCostTwd: Int? = null,
    val departureEpochSeconds: Long? = null,
    val mealCostTwd: Int? = null
) {
    init {
        require(budgetTwd >= 0) { "Budget cannot be negative" }
        require(transportCostTwd == null || transportCostTwd >= 0) { "Transport cost cannot be negative" }
        require(mealCostTwd == null || mealCostTwd >= 0) { "Meal cost cannot be negative" }
        require(departureEpochSeconds == null || departureEpochSeconds in 0L..253402271999L)
    }

    val fixedCostTwd: Long get() = (transportCostTwd ?: 0).toLong() + (mealCostTwd ?: 0)
    val admissionBudgetTwd: Long get() = budgetTwd - fixedCostTwd
}

object ConditionsInput {
    /** Whole NT dollars; zero permits a free outing. Never silently default invalid input. */
    fun parseBudgetTwd(raw: String): Int? {
        val text = raw.trim()
        if (text.isEmpty() || text.any { it !in '0'..'9' }) return null
        return text.toIntOrNull()
    }
}
