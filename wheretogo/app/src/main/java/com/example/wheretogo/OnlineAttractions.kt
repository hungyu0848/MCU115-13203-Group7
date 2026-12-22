package com.example.wheretogo

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonReader
import java.io.IOException
import java.io.Reader
import java.net.HttpURLConnection
import java.net.URI
import java.util.zip.ZipInputStream

internal object OnlineAttractions {
    /** 交通部觀光署「景點 - 觀光資訊資料庫」, filtered on the device to the seven northern counties. */
    const val SOURCE = "https://data.gov.tw/dataset/7777"
    private const val ENDPOINT = "https://media.taiwan.net.tw/XMLReleaseAll_public/v2.0/Zh_tw/Attraction-json.zip"
    private const val ENTRY = "AttractionList.json"
    private const val FEE_ENTRY = "AttractionFeeList.json"
    // Kept for saved-trip compatibility: stops with this prefix come from the online catalogue.
    const val PREFIX = "ntpc:"
    const val VISIT_MINUTES = 60

    private class Area(val code: String, val south: Double, val north: Double, val west: Double, val east: Double)
    private val NORTH = mapOf(
        "新北市" to Area("65000", 24.65, 25.32, 121.25, 122.02),
        "臺北市" to Area("63000", 24.94, 25.22, 121.44, 121.68),
        "桃園市" to Area("68000", 24.58, 25.14, 120.96, 121.50),
        "宜蘭縣" to Area("10002", 24.28, 25.15, 121.28, 122.00),
        "新竹縣" to Area("10004", 24.43, 25.00, 120.90, 121.42),
        "新竹市" to Area("10018", 24.71, 24.86, 120.87, 121.03),
        "基隆市" to Area("10017", 25.03, 25.20, 121.60, 121.86),
    )
    private val NATURE = setOf(2, 7, 8, 9, 11, 15, 16, 17, 18, 19, 24)
    private val HISTORY = setOf(1, 3, 4, 5, 21, 22, 25)
    private val OUTDOOR = setOf(7, 8, 11, 15, 16, 17, 18, 19, 24)
    private val INDOOR = setOf(25, 27)
    private val PHOTO = setOf(7, 8, 11, 16, 18, 24)
    // 6 is food, 14 is a tourism factory; both also list places that sell something else entirely.
    private val FOOD = setOf(6, 14)
    private val FOOD_NAME = Regex("夜市|老街|漁市|美食|餅|糕|巧克力|米粉|豆腐|茶廠|咖啡|酒|麵包|爆米花|水產|食|鴨|蜜餞|醬")
    /** Some offices repeat the county and district inside the street line. */
    internal fun tidyAddress(address: String): String = address.replace(REPEATED_AREA, "$1$2")

    private val REPEATED_AREA = Regex("^([^縣市]{2}[縣市])(.{1,3}?[區鄉鎮市])(?:\\1\\2|\\2|\\1)")
    private val CLOSED = Regex("暫停開放|暫時關閉")
    private val CITY_PREFIX = Regex("^(?:新北|臺北|台北|桃園|宜蘭|新竹|基隆)[：:]")

    fun download(): List<LocalAttraction> {
        val connection = URI(ENDPOINT).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 30_000
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("Attraction catalogue unavailable")
            }
            var rows: List<Pair<LocalAttraction, Fee>>? = null
            var prices = emptyMap<String, List<Pair<String, Int>>>()
            ZipInputStream(connection.inputStream.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.name == ENTRY) rows = read(zip.bufferedReader(Charsets.UTF_8))
                    else if (entry.name == FEE_ENTRY) prices =
                        runCatching { parseFees(zip.bufferedReader(Charsets.UTF_8)) }.getOrDefault(emptyMap())
                }
            }
            return finish(rows ?: throw IOException("Attraction list missing from archive"), prices)
        } finally {
            connection.disconnect()
        }
    }

    private class Fee(val text: String, val free: Boolean)

    /** Streams the official AttractionList JSON object and keeps open, public spots in northern Taiwan. */
    fun parse(input: Reader, prices: Map<String, List<Pair<String, Int>>> = emptyMap()): List<LocalAttraction> =
        finish(read(input), prices)

    /** Ticket names and prices by attraction, from the separate official fee list. */
    fun parseFees(input: Reader): Map<String, List<Pair<String, Int>>> =
        JsonParser.parseReader(input).asJsonObject.getAsJsonArray("AttractionFees").associate { item ->
            val row = item.asJsonObject
            row.get("AttractionID").asString to row.getAsJsonArray("Fees").map { feeRow(it.asJsonObject) }
        }

    private fun feeRow(fee: JsonObject): Pair<String, Int> =
        fee.get("Name")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty() to
            (fee.get("Price")?.takeIf { it.isJsonPrimitive }?.asString?.toDoubleOrNull()?.toInt() ?: 0)

    private fun finish(rows: List<Pair<LocalAttraction, Fee>>, prices: Map<String, List<Pair<String, Int>>>) =
        rows.map { (spot, fee) ->
            val price = TicketPrice.resolve(fee.text, prices[spot.id.removePrefix(PREFIX)].orEmpty(), fee.free)
            spot.copy(admissionTwd = price ?: 0, feeKnown = price != null)
        }.groupBy { it.location.name to it.city }.values.map { same ->
            // A county and the tourism bureau may both list a place, often only one of them with the price.
            val near = same.filter { PlanningCatalog.distanceKm(it.location, same.first().location) < 2 }
            val priced = near.firstOrNull { it.isPaid } ?: near.firstOrNull { it.feeKnown } ?: same.first()
            same.first().copy(admissionTwd = priced.admissionTwd, feeKnown = priced.feeKnown,
                preferences = same.flatMapTo(mutableSetOf()) { it.preferences },
                details = same.first().details?.copy(feeNote = priced.details?.feeNote),
                factory = same.any { it.factory }).completed()
        }

    private fun read(input: Reader): List<Pair<LocalAttraction, Fee>> {
        val spots = mutableListOf<Pair<LocalAttraction, Fee>>()
        val json = JsonReader(input)
        json.isLenient = true
        if (json.peek() == JsonToken.BEGIN_ARRAY) readRows(json, spots) else {
            json.beginObject()
            while (json.hasNext()) {
                if (json.nextName() == "Attractions") readRows(json, spots) else json.skipValue()
            }
            json.endObject()
        }
        if (spots.isEmpty()) throw IOException("Attraction catalogue has no usable entries")
        return spots.distinctBy { it.first.id }
    }

    private fun readRows(json: JsonReader, spots: MutableList<Pair<LocalAttraction, Fee>>) {
        json.beginArray()
        while (json.hasNext()) {
            val row = JsonParser.parseReader(json)
            if (row.isJsonObject) toSpot(row.asJsonObject)?.let(spots::add)
        }
        json.endArray()
    }

    private fun toSpot(row: JsonObject): Pair<LocalAttraction, Fee>? {
        fun JsonObject.text(name: String) = get(name)?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
        fun JsonObject.number(name: String) = get(name)?.takeIf { it.isJsonPrimitive }?.asString?.toDoubleOrNull()
        val address = row.get("PostalAddress")?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val city = address.text("City").replace('台', '臺')
        val area = NORTH[city] ?: return null
        val id = row.text("AttractionID")
        val name = row.text("AttractionName").replace(CITY_PREFIX, "")
        val lat = row.number("PositionLat")
        val lon = row.number("PositionLon")
        if (id.isEmpty() || name.isEmpty() || CLOSED.containsMatchIn(name) || lat == null || lon == null || address.text("CityCode") != area.code ||
            lat !in area.south..area.north || lon !in area.west..area.east ||
            row.number("ServiceStatus")?.toInt() != 1 || row.number("IsPublicAccess")?.toInt() == 0) return null
        val classes = row.get("AttractionClasses")?.takeIf { it.isJsonArray }?.asJsonArray
            ?.mapNotNull { it.takeIf { v -> v.isJsonPrimitive }?.asString?.toIntOrNull() }?.toSet().orEmpty()
        val tags = buildSet {
            if (classes.any { it in NATURE }) add(PlacePreference.NATURE)
            if (classes.any { it in HISTORY }) add(PlacePreference.HISTORY)
            if (classes.any { it in OUTDOOR }) add(PlacePreference.OUTDOORS)
            if (classes.any { it in PHOTO }) add(PlacePreference.PHOTOGRAPHY)
            if (classes.any { it in FOOD } && FOOD_NAME.containsMatchIn(name)) add(PlacePreference.FOOD)
        }
        val duration = row.number("VisitDuration")?.toInt()
        val estimated = duration == null || duration !in 5..480
        val minutes = if (!estimated) duration!! else if (classes.any { it in OUTDOOR }) 45 else 35
        val fee = Fee(row.text("FeeInfo"), row.number("IsAccessibleForFree")?.toInt() == 1)
        val description = row.text("Description").replace(Regex("-[^-]{2,6}-"), " ")
            .replace(Regex("\\s+"), " ").trim().take(140)
        val setting = when {
            classes.isNotEmpty() && classes.all { it in OUTDOOR } -> "OUTDOOR"
            classes.isNotEmpty() && classes.all { it in INDOOR } -> "INDOOR"
            else -> "UNKNOWN"
        }
        val details = AttractionDetails(city, description, row.text("UpdateTime").take(10), setting,
            row.text("ServiceTimeInfo"), emptyList(), estimated, feeNote(fee.text))
        return LocalAttraction(PREFIX + id, Departure(name, lat, lon),
            tidyAddress(city + address.text("Town") + address.text("StreetAddress")), tags, minutes, 0, SOURCE,
            feeKnown = false, details = details, factory = SpotKind.isFactory(classes)) to fee
    }

    internal fun feeNote(text: String): String? =
        text.replace(Regex("\\s+"), " ").trim().take(160).ifEmpty { null }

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
