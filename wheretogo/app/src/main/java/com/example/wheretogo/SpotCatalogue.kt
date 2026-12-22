package com.example.wheretogo

/**
 * The built-in and downloaded spots as one list. Both come from the same national dataset,
 * so spots already built in are skipped. Kept until either list is replaced.
 */
internal class SpotCatalogue {
    private var local: List<LocalAttraction>? = null
    private var online: List<LocalAttraction>? = null
    private var merged = emptyList<LocalAttraction>()

    fun merge(builtIn: List<LocalAttraction>, downloaded: List<LocalAttraction>): List<LocalAttraction> {
        if (builtIn !== local || downloaded !== online) {
            val names = builtIn.mapTo(HashSet()) { it.location.name to it.city }
            val ids = builtIn.mapTo(HashSet()) { it.id.removePrefix("tw:") }
            merged = builtIn + downloaded.filter {
                (it.location.name to it.city) !in names && it.id.removePrefix(OnlineAttractions.PREFIX) !in ids
            }
            local = builtIn
            online = downloaded
        }
        return merged
    }
}
