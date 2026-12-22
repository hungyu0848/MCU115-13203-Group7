package com.example.wheretogo

/** Names an unnamed trip after the district it mostly visits, or its main counties, e.g. "石門半日遊" or "新北、基隆一日遊". */
internal object TripTitle {
    private val town = Regex("^(.{2})[市縣](.{1,3}?)[區鄉鎮市]")

    fun suggest(stops: List<LocalAttraction>, time: AvailableTime): String? {
        val places = stops.filterNot { it.isRest }.mapNotNull { town.find(it.address.trim())?.groupValues }
        // A one-character district such as 新竹市東區 says little alone, so use the city.
        val district = places.groupingBy { if (it[2].length > 1) it[2] else it[1] }.eachCount()
            .maxByOrNull { it.value } ?: return null
        val area = if (district.value * 2 >= places.size) district.key
            else places.groupingBy { it[1] }.eachCount().entries.sortedByDescending { it.value }.take(2)
                .joinToString("、") { it.key }
        return area + when (time) {
            AvailableTime.TWO_HOURS -> "小旅行"
            AvailableTime.HALF_DAY -> "半日遊"
            AvailableTime.ONE_DAY -> "一日遊"
        }
    }
}
