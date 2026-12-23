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
    val details: AttractionDetails? = null,
    // Only used while planning, so saved trips do not keep it.
    val factory: Boolean = false
) {
    val isRest: Boolean get() = id.startsWith("rest:")

    // Worked out once: every planning step asks these for thousands of spots.
    internal val kind by lazy(LazyThreadSafetyMode.NONE) { if (factory) SpotKind.FACTORY else SpotKind.of(this) }
    internal val isFeatured by lazy(LazyThreadSafetyMode.NONE) { FeaturedSpots.find(city, location.name) != null }
    /** Good in the rain (true), bad in the rain (false) or not known (null). */
    internal val sheltered: Boolean? get() = when (details?.setting) {
        "INDOOR" -> true
        "OUTDOOR" -> kind.sheltered ?: false
        else -> kind.sheltered
    }
    internal val city by lazy(LazyThreadSafetyMode.NONE) { details?.city?.ifBlank { null } ?: address.take(3) }
    internal val town by lazy(LazyThreadSafetyMode.NONE) { address.take(6) }
    internal val openingWindows by lazy(LazyThreadSafetyMode.NONE) {
        details?.let { it.windows.ifEmpty { OpeningHours.parse(it.hours) } }.orEmpty()
    }
    /** Known hours, or when such a place is usually open if nobody published them. Never shown as opening hours. */
    internal val sensibleWindows get() = openingWindows.ifEmpty {
        when {
            "夜市" in location.name -> EVENING
            kind == SpotKind.MUSEUM || kind == SpotKind.FACTORY || kind == SpotKind.FARM -> DAYTIME
            // Always open, but nobody should be sent to a trail or the waterside in the dark.
            kind == SpotKind.TRAIL || kind == SpotKind.WATER -> DAYLIGHT
            else -> emptyList()
        }
    }

    val isPaid: Boolean get() = feeKnown && admissionTwd > 0

    init {
        require(id.isNotBlank()) { "Stop ID is required" }
        require(visitMinutes >= 0 && admissionTwd >= 0) { "Negative stay or admission estimate" }
    }

    private companion object {
        val EVENING = listOf(OpeningWindow(127, 17 * 60, 24 * 60))
        val DAYTIME = listOf(OpeningWindow(127, 9 * 60, 17 * 60))
        // The sun sets shortly after five in December.
        val DAYLIGHT = listOf(OpeningWindow(127, 6 * 60, 17 * 60))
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
    val feeNote: String? = null,
    // Part of the stay that is meant for a meal. Null in older saved trips and for stops without one.
    val mealMinutes: Int? = null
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

    /** Share of the suggestions that may be recommended places with a ticket, so a larger budget is of some use. */
    internal fun paidShare(admissionBudget: Long): Double = when {
        admissionBudget >= 800 -> .4
        admissionBudget >= 400 -> .3
        admissionBudget >= 150 -> .2
        else -> .0
    }

    private const val VARIED = 40

    /** Everything that fits the time, budget, preferences and opening hours, best and most varied first. */
    fun recommend(conditions: TripConditions, query: String = "", catalogue: List<LocalAttraction> = attractions,
                  rainy: Boolean = false): List<LocalAttraction> =
        varied(scored(conditions, query, catalogue, rainy), conditions)

    internal class Scored(val spot: LocalAttraction, val distanceKm: Double, val score: Double)

    /**
     * Distance and preferences decide; the team's own picks come first among equals.
     * How complete the official data is does not count, or the best documented factory would win.
     */
    internal fun scored(conditions: TripConditions, query: String, catalogue: List<LocalAttraction>,
                        rainy: Boolean = false): List<Scored> {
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
            val shelter = if (!rainy) 0.0 else when (spot.sheltered) { true -> .2; false -> -.2; null -> 0.0 }
            found += Scored(spot, distance, .5 * nearness + .4 * preference + (if (spot.isFeatured) .25 else 0.0) + shelter)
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
                // Sorted by score: once even a spot with the bonus could not catch up, stop looking.
                if (candidate.score + PAID_BONUS <= bestScore) break
                val spot = candidate.spot
                val score = candidate.score - .04 * (cities[spot.city] ?: 0) - .12 * (towns[spot.town] ?: 0) -
                    .06 * (kinds[spot.kind] ?: 0) + (if (wantsPaid && spot.isPaid && spot.isFeatured) PAID_BONUS else 0.0)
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

    private const val PAID_BONUS = .3

    fun matches(spot: LocalAttraction, query: String): Boolean {
        if (query.isBlank()) return true
        val keyword = query.trim().replace('台', '臺')
        return spot.location.name.replace('台', '臺').contains(keyword, true) ||
            spot.address.replace('台', '臺').contains(keyword, true)
    }
}
