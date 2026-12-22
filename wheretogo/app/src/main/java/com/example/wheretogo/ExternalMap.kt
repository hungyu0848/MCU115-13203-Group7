package com.example.wheretogo

import java.net.URLEncoder

/** Open a single stop in a compatible external map; navigation is chosen there. */
object ExternalMap {
    fun destination(location: Departure): String =
        "geo:0,0?q=${location.latitude},${location.longitude}"

    fun browserDirections(location: Departure): String =
        "https://www.google.com/maps/dir/?api=1&destination=${location.latitude}%2C${location.longitude}"

    fun navigate(location: Departure): String = browserDirections(location) + "&travelmode=two-wheeler&dir_action=navigate"

    /** The map's own page for the place, which has photos; nothing is copied into the app. */
    fun photos(spot: LocalAttraction): String = "https://www.google.com/maps/search/?api=1&query=" +
        URLEncoder.encode("${spot.location.name} ${spot.address}".trim(), "UTF-8")

    fun itinerary(origin: Departure, stops: List<Departure>): List<String> {
        var start = origin
        return stops.chunked(4).map { segment ->
            val end = segment.last()
            val url = browserDirections(end) + "&travelmode=two-wheeler&origin=" + coordinates(start) +
                if (segment.size == 1) "" else
                    "&waypoints=" + segment.dropLast(1).joinToString("%7C", transform = ::coordinates)
            start = end
            url
        }
    }

    private fun coordinates(location: Departure) = "${location.latitude}%2C${location.longitude}"
}
