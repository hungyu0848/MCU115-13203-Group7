package com.example.wheretogo

import kotlin.math.*

data class LocalAttraction(
    val id: String,
    val location: Departure,
    val address: String,
    val preferences: Set<PlacePreference>,
    val visitMinutes: Int,
    val admissionTwd: Int,
    val sourceUrl: String,
    val feeKnown: Boolean = true,
    val details: AttractionDetails? = null
) {
    val isRest: Boolean get() = id.startsWith("rest:")

    init {
        require(id.isNotBlank()) { "Stop ID is required" }
        require(visitMinutes >= 0 && admissionTwd >= 0) { "Negative stay or admission estimate" }
    }
}

data class AttractionDetails(
    val city: String,
    val description: String,
    val updated: String,
    val setting: String,
    val hours: String,
    val windows: List<OpeningWindow>,
    val estimatedStay: Boolean
)

data class OpeningWindow(val days: Int, val start: Int, val end: Int)

/** Small, curated starting catalogue; not an online search result or exhaustive POI list. */
object PlanningCatalog {
    val attractions = listOf(
        LocalAttraction("qianshui", Departure("淺水灣海濱公園", 25.25147, 121.46991),
            "新北市三芝區後厝里北勢子淡金公路",
            setOf(PlacePreference.NATURE, PlacePreference.PHOTOGRAPHY, PlacePreference.OUTDOORS),
            60, 0, "https://newtaipei.travel/zh-tw/attractions/detail/109631", feeKnown = false,
            details = AttractionDetails("新北市", "三芝的海濱公園，有弧形沙灘與岩岸。", "2022-10-20",
                "OUTDOOR", "", emptyList(), true)),
        LocalAttraction("baisha", Departure("白沙灣自然中心", 25.27841, 121.521283),
            "新北市石門區德茂里下員坑33-6號",
            setOf(PlacePreference.NATURE, PlacePreference.OUTDOORS),
            60, 0, "https://newtaipei.travel/zh-tw/attractions/detail/403570",
            details = AttractionDetails("新北市", "北海岸地質與海岸生態的環境教育場域。", "2023-05-18",
                "UNKNOWN", "週一至週五 09:00–17:00，週末公休。課程與參訪須預約詢問。",
                listOf(OpeningWindow(31, 540, 1020)), true)),
        LocalAttraction("fugui", Departure("富貴角", 25.29828, 121.53763),
            "新北市石門區富貴角",
            setOf(PlacePreference.NATURE, PlacePreference.PHOTOGRAPHY, PlacePreference.OUTDOORS),
            60, 0, "https://newtaipei.travel/zh-tw/attractions/detail/109642",
            details = AttractionDetails("新北市", "石門海岬的濱海步道、燈塔與風稜石地形。", "2024-09-24",
                "OUTDOOR", "戶外全年開放，燈塔時段請查官方資訊。", emptyList(), true))
    )

    val departures = listOf(Departure("淡水捷運站", 25.167583, 121.446000)) + attractions.map { it.location }

    fun distanceKm(a: Departure, b: Departure): Double {
        val lat = Math.toRadians(b.latitude - a.latitude)
        val lon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(lat / 2).pow(2) + cos(Math.toRadians(a.latitude)) *
            cos(Math.toRadians(b.latitude)) * sin(lon / 2).pow(2)
        return 6371.0 * 2 * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    // There and back plus the visit: a transparent screening estimate, not a road routing engine or travel-time guarantee.
    fun estimatedVisitMinutes(origin: Departure, spot: LocalAttraction): Long =
        TravelEstimate.minutes(distanceKm(origin, spot.location)) * 2 + spot.visitMinutes

    private const val DISTANCE_WEIGHT = .35
    private const val PREFERENCE_WEIGHT = .30
    private const val TIME_WEIGHT = .20
    private const val BUDGET_WEIGHT = .15
    private const val NEAR_KM = 40.0

    fun recommend(conditions: TripConditions, query: String = "",
                  catalogue: List<LocalAttraction> = attractions): List<LocalAttraction> =
        catalogue.asSequence().filter { matches(it, query) }.mapNotNull { spot ->
            val distance = distanceKm(conditions.departure, spot.location)
            val travel = TravelEstimate.minutes(distance)
            val total = travel * 2 + spot.visitMinutes
            val timeLimit = conditions.availableTime.minutes
            val budget = conditions.admissionBudgetTwd
            val preference = if (conditions.preferences.isEmpty()) 1.0 else
                spot.preferences.count { it in conditions.preferences }.toDouble() / conditions.preferences.size
            if (distance <= .05 || budget < 0 || (spot.feeKnown && spot.admissionTwd > budget) ||
                total > timeLimit || preference == 0.0 ||
                conditions.departureEpochSeconds?.let { leaving ->
                    TripClock.opensDuring(spot, leaving + travel * 60, leaving + (timeLimit - spot.visitMinutes - travel) * 60L)
                } == false) return@mapNotNull null
            // Distance counts in kilometres, not as a share of the time available, so a long
            // day still favours nearby spots instead of ranking a 40 km trip like a 5 km one.
            val nearness = (1 - distance / NEAR_KM).coerceAtLeast(0.0)
            val score = DISTANCE_WEIGHT * nearness +
                PREFERENCE_WEIGHT * preference + TIME_WEIGHT * (1 - total.toDouble() / timeLimit) +
                BUDGET_WEIGHT * (if (!spot.feeKnown) 0.0 else 1 - spot.admissionTwd.toDouble() / budget.coerceAtLeast(1))
            spot to score
        }.sortedWith(compareByDescending<Pair<LocalAttraction, Double>> { it.second }.thenBy { it.first.id })
            .map { it.first }.toList()

    fun matches(spot: LocalAttraction, query: String): Boolean {
        val keyword = query.trim().replace('台', '臺')
        return spot.location.name.replace('台', '臺').contains(keyword, true) ||
            spot.address.replace('台', '臺').contains(keyword, true)
    }
}
