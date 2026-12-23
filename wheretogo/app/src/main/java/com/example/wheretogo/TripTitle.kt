package com.example.wheretogo

/** Names an unnamed trip after its county or counties, or the district it mostly visits, e.g. "桃園、新北半日遊" or "石門半日遊". */
internal object TripTitle {
    private val town = Regex("^(.{2})([市縣])(.{1,3}?)[區鄉鎮市]")

    fun suggest(stops: List<LocalAttraction>, time: AvailableTime): String? {
        val places = stops.filterNot { it.isRest }.mapNotNull { town.find(it.address.trim())?.groupValues }
        if (places.isEmpty()) return null
        val area = if (places.distinctBy { it[1] + it[2] }.size > 1) {
            // One district cannot stand for a trip through several counties. Equal counts keep the order of the trip.
            places.groupingBy { it[1] }.eachCount().entries.sortedByDescending { it.value }.take(2)
                .joinToString("、") { it.key }
        } else {
            // A one-character district such as 新竹市東區 says little alone, so use the city.
            val district = places.groupingBy { if (it[3].length > 1) it[3] else it[1] }.eachCount().entries
                .maxBy { it.value }
            if (district.value * 2 >= places.size) district.key else places.first()[1]
        }
        return area + when (time) {
            AvailableTime.TWO_HOURS -> "小旅行"
            AvailableTime.HALF_DAY -> "半日遊"
            AvailableTime.ONE_DAY -> "一日遊"
        }
    }
}
