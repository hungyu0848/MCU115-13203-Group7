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

    // Worked out once: every planning step asks these for thousands of spots.
    internal val kind by lazy(LazyThreadSafetyMode.NONE) { SpotKind.of(this) }
    internal val city by lazy(LazyThreadSafetyMode.NONE) { details?.city?.ifBlank { null } ?: address.take(3) }
    internal val town by lazy(LazyThreadSafetyMode.NONE) { address.take(6) }
    internal val openingWindows by lazy(LazyThreadSafetyMode.NONE) {
        details?.let { it.windows.ifEmpty { OpeningHours.parse(it.hours) } }.orEmpty()
    }

    val isPaid: Boolean get() = feeKnown && admissionTwd > 0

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
    val estimatedStay: Boolean,
    // Official wording about tickets, such as what a ticket can be exchanged for. Null in older saved trips.
    val feeNote: String? = null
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

    /** Straight-line reach that still leaves most of the outing for visiting. */
    fun reachKm(time: AvailableTime): Double = when (time) {
        AvailableTime.TWO_HOURS -> 10.0
        AvailableTime.HALF_DAY -> 22.0
        AvailableTime.ONE_DAY -> 40.0
    }

    /** Share of the suggestions that should cost something, so a larger budget is really used. */
    internal fun paidShare(admissionBudget: Long): Double = when {
        admissionBudget >= 800 -> .4
        admissionBudget >= 400 -> .3
        admissionBudget >= 150 -> .2
        else -> .0
    }

    private const val VARIED = 40

    /** Everything that fits the time, budget, preferences and opening hours, best and most varied first. */
    fun recommend(conditions: TripConditions, query: String = "",
                  catalogue: List<LocalAttraction> = attractions): List<LocalAttraction> =
        varied(scored(conditions, query, catalogue), conditions)

    internal class Scored(val spot: LocalAttraction, val distanceKm: Double, val score: Double)

    internal fun scored(conditions: TripConditions, query: String,
                        catalogue: List<LocalAttraction>): List<Scored> {
        val reach = reachKm(conditions.availableTime)
        val timeLimit = conditions.availableTime.minutes
        val budget = conditions.admissionBudgetTwd
        if (budget < 0) return emptyList()
        val found = ArrayList<Scored>()
        for (spot in catalogue) {
            if (!matches(spot, query)) continue
            val distance = distanceKm(conditions.departure, spot.location)
            val travel = TravelEstimate.minutes(distance)
            val total = travel * 2 + spot.visitMinutes
            if (distance <= .05 || total > timeLimit || (spot.feeKnown && spot.admissionTwd > budget)) continue
            val preference = if (conditions.preferences.isEmpty()) 1.0 else
                spot.preferences.count { it in conditions.preferences }.toDouble() / conditions.preferences.size
            if (preference == 0.0 || conditions.departureEpochSeconds?.let { leaving ->
                    TripClock.opensDuring(spot, leaving + travel * 60, leaving + (timeLimit - spot.visitMinutes - travel) * 60L)
                } == false) continue
            // Within reach distance hardly matters, so a full day is not stuck around the corner.
            // Past it the score drops quickly, so the day is not spent on the road.
            val nearness = if (distance <= reach) 1 - .3 * distance / reach
                else (1.4 * (1.5 - distance / reach)).coerceAtLeast(0.0)
            found += Scored(spot, distance, .5 * nearness + .4 * preference +
                (if (spot.feeKnown) .1 else 0.0) + (if (spot.openingWindows.isNotEmpty()) .1 else 0.0))
        }
        found.sortWith(compareByDescending<Scored> { it.score }.thenBy { it.spot.id })
        return found
    }

    /** Fills the first places one by one, holding back areas and kinds that are already shown. */
    private fun varied(ranked: List<Scored>, conditions: TripConditions): List<LocalAttraction> {
        val reach = reachKm(conditions.availableTime) * 1.5
        val left = ranked.filterTo(ArrayList()) { it.distanceKm <= reach }
        val shown = ArrayList<LocalAttraction>(ranked.size)
        val cities = HashMap<String, Int>()
        val towns = HashMap<String, Int>()
        val kinds = HashMap<SpotKind, Int>()
        val share = paidShare(conditions.admissionBudgetTwd)
        var paid = 0
        while (left.isNotEmpty() && shown.size < VARIED) {
            val wantsPaid = paid < share * (shown.size + 1)
            var best = 0
            var bestScore = Double.NEGATIVE_INFINITY
            for (index in left.indices) {
                val candidate = left[index]
                // Sorted by score: once even a priced spot could not catch up, stop looking.
                if (candidate.score + PAID_BONUS <= bestScore) break
                val spot = candidate.spot
                val score = candidate.score - .04 * (cities[spot.city] ?: 0) - .12 * (towns[spot.town] ?: 0) -
                    .06 * (kinds[spot.kind] ?: 0) + (if (wantsPaid && spot.isPaid) PAID_BONUS else 0.0)
                if (score > bestScore) { best = index; bestScore = score }
            }
            val spot = left.removeAt(best).spot
            shown += spot
            cities.merge(spot.city, 1, Int::plus)
            towns.merge(spot.town, 1, Int::plus)
            kinds.merge(spot.kind, 1, Int::plus)
            if (spot.isPaid) paid++
        }
        val first = shown.mapTo(HashSet()) { it.id }
        ranked.forEach { if (it.spot.id !in first) shown += it.spot }
        return shown
    }

    private const val PAID_BONUS = .5

    fun matches(spot: LocalAttraction, query: String): Boolean {
        if (query.isBlank()) return true
        val keyword = query.trim().replace('台', '臺')
        return spot.location.name.replace('台', '臺').contains(keyword, true) ||
            spot.address.replace('台', '臺').contains(keyword, true)
    }
}
