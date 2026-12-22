package com.example.wheretogo

/** Names an unnamed trip after the district it mostly visits, e.g. "石門半日遊". */
internal object TripTitle {
    private val town = Regex("^(.{2})[市縣](.{1,3}?)[區鄉鎮市]")

    fun suggest(stops: List<LocalAttraction>, time: AvailableTime): String? {
        val area = stops.filterNot { it.isRest }.mapNotNull { stop ->
            // A one-character district such as 新竹市東區 says little alone, so use the city.
            town.find(stop.address.trim())?.let { if (it.groupValues[2].length > 1) it.groupValues[2] else it.groupValues[1] }
        }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: return null
        return area + when (time) {
            AvailableTime.TWO_HOURS -> "小旅行"
            AvailableTime.HALF_DAY -> "半日遊"
            AvailableTime.ONE_DAY -> "一日遊"
        }
    }
}
