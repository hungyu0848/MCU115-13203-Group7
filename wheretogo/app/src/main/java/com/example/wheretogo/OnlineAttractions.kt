package com.example.wheretogo

import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import java.io.IOException
import java.io.Reader
import java.net.HttpURLConnection
import java.net.URI

internal object OnlineAttractions {
    const val SOURCE = "https://data.ntpc.gov.tw/datasets/b3a30a19-4b89-4da2-8d99-18200dc5dfde"
    private const val ENDPOINT = "https://data.ntpc.gov.tw/api/datasets/b3a30a19-4b89-4da2-8d99-18200dc5dfde/json?page=0&size=1000"
    const val PREFIX = "ntpc:"
    const val VISIT_MINUTES = 60

    fun download(): List<LocalAttraction> {
        val connection = URI(ENDPOINT).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = 7000
        connection.readTimeout = 10000
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("Attraction catalogue unavailable")
            }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use(::parse)
        } finally {
            connection.disconnect()
        }
    }

    fun parse(input: Reader): List<LocalAttraction> {
        val spots = mutableListOf<LocalAttraction>()
        JsonReader(input).use { json ->
            json.beginArray()
            while (json.hasNext()) {
                val row = JsonParser.parseReader(json)
                if (!row.isJsonObject) continue
                val fields = row.asJsonObject
                fun field(name: String) = fields[name]?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
                val id = field("Id")
                val name = field("Name")
                val lat = field("Py").toDoubleOrNull()
                val lon = field("Px").toDoubleOrNull()
                if (id.isEmpty() || name.isEmpty() || lat == null || lat !in -90.0..90.0 ||
                    lon == null || lon !in -180.0..180.0 || (lat == 0.0 && lon == 0.0)) continue
                spots += LocalAttraction(PREFIX + id, Departure(name, lat, lon), field("Add"),
                    emptySet(), VISIT_MINUTES, 0, SOURCE, feeKnown = false)
            }
            json.endArray()
        }
        if (spots.isEmpty()) throw IOException("Attraction catalogue has no usable entries")
        return spots.distinctBy { it.id }
    }

    fun search(catalogue: List<LocalAttraction>, query: String, origin: Departure): List<LocalAttraction> {
        val local = PlanningCatalog.attractions
        return matching(catalogue, query)
            .filter { spot -> local.none { it.location.name == spot.location.name } }
            .map { it to PlanningCatalog.distanceKm(origin, it.location) }
            .filter { (_, distance) -> distance > 0.05 }
            .sortedWith(compareBy<Pair<LocalAttraction, Double>> { it.second }.thenBy { it.first.id })
            .take(20)
            .map { it.first }
            .toList()
    }

    fun departures(catalogue: List<LocalAttraction>, query: String): List<LocalAttraction> {
        val keyword = query.trim()
        return matching(catalogue, keyword)
            .sortedWith(compareByDescending<LocalAttraction> { it.location.name.equals(keyword, true) }
                .thenBy { it.location.name }.thenBy { it.id })
            .take(12)
            .toList()
    }

    private fun matching(catalogue: List<LocalAttraction>, query: String): Sequence<LocalAttraction> {
        val keyword = query.trim()
        if (keyword.isEmpty()) return emptySequence()
        return catalogue.asSequence()
            .filter { it.location.name.contains(keyword, true) || it.address.contains(keyword, true) }
    }
}
