package com.example.wheretogo

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.Gson
import java.io.IOException

/** Versioned snapshot payload. Account ownership belongs in the database, not this JSON. */
object SavedTripCodec {
    private const val BASE_VERSION = 1
    private const val TRANSPORT_VERSION = 2
    private const val TIMED_VERSION = 3
    private val gson = Gson()

    fun encode(snapshot: SavedTripSnapshot): String {
        val root = JsonObject()
        val transportCost = snapshot.conditions.transportCostTwd
        val timed = snapshot.outboundOnly || snapshot.title.isNotEmpty() || snapshot.conditions.departureEpochSeconds != null ||
            snapshot.conditions.mealCostTwd != null || snapshot.stops.any { !it.feeKnown || it.details != null }
        root.addProperty("version", if (timed) TIMED_VERSION else if (transportCost == null) BASE_VERSION else TRANSPORT_VERSION)
        if (timed) {
            root.addProperty("title", snapshot.title)
            root.addProperty("outboundOnly", snapshot.outboundOnly)
            snapshot.legTravelMinutes?.let { legs ->
                root.add("legTravelMinutes", JsonArray().apply { legs.forEach { add(it) } })
            }
        }
        root.add("conditions", JsonObject().apply {
            add("departure", location(snapshot.conditions.departure))
            addProperty("availableTime", snapshot.conditions.availableTime.name)
            addProperty("budgetTwd", snapshot.conditions.budgetTwd)
            add("preferences", preferences(snapshot.conditions.preferences))
            if (transportCost != null || timed) addProperty("transportCostTwd", transportCost)
            if (timed) {
                addProperty("departureEpochSeconds", snapshot.conditions.departureEpochSeconds)
                addProperty("mealCostTwd", snapshot.conditions.mealCostTwd)
            }
        })
        root.add("stops", JsonArray().apply {
            snapshot.stops.forEach { add(stop(it, timed)) }
        })
        root.add("estimate", JsonObject().apply {
            addProperty("straightDistanceKm", snapshot.estimate.straightDistanceKm)
            addProperty("travelMinutes", snapshot.estimate.travelMinutes)
            addProperty("visitMinutes", snapshot.estimate.visitMinutes)
            addProperty("admissionTwd", snapshot.estimate.admissionTwd)
            addProperty("methodDescription", snapshot.estimate.methodDescription)
        })
        return root.toString()
    }

    fun decode(json: String): SavedTripSnapshot = try {
        val root = JsonParser.parseString(json).asJsonObject
        val version = number(root, "version").intValueExact()
        require(version in BASE_VERSION..TIMED_VERSION) { "Unsupported snapshot version" }
        val timed = version == TIMED_VERSION
        val rootFields = arrayOf("version", "conditions", "stops", "estimate")
        when {
            timed && root.has("legTravelMinutes") -> requireKeys(root, *rootFields, "title", "outboundOnly", "legTravelMinutes")
            timed -> requireKeys(root, *rootFields, "title", "outboundOnly")
            else -> requireKeys(root, *rootFields)
        }
        val conditions = root.getAsJsonObject("conditions")
        val fields = arrayOf("departure", "availableTime", "budgetTwd", "preferences")
        val transportCost = if (version == BASE_VERSION) {
            requireKeys(conditions, *fields)
            null
        } else if (!timed) {
            requireKeys(conditions, *fields, "transportCostTwd")
            number(conditions, "transportCostTwd").intValueExact()
        } else {
            requireKeys(conditions, *fields, "transportCostTwd", "departureEpochSeconds", "mealCostTwd")
            nullableNumber(conditions, "transportCostTwd")?.intValueExact()
        }
        val tripConditions = TripConditions(
            readLocation(conditions.getAsJsonObject("departure")),
            AvailableTime.valueOf(string(conditions, "availableTime")),
            number(conditions, "budgetTwd").intValueExact(),
            readPreferences(conditions.getAsJsonArray("preferences")),
            transportCost,
            if (timed) nullableNumber(conditions, "departureEpochSeconds")?.longValueExact() else null,
            if (timed) nullableNumber(conditions, "mealCostTwd")?.intValueExact() else null
        )
        val stops = root.getAsJsonArray("stops").map { readStop(it.asJsonObject, timed) }
        val estimate = root.getAsJsonObject("estimate")
        requireKeys(estimate, "straightDistanceKm", "travelMinutes", "visitMinutes", "admissionTwd", "methodDescription")
        SavedTripSnapshot(tripConditions, stops, SavedRouteEstimate(
            number(estimate, "straightDistanceKm").toDouble(), number(estimate, "travelMinutes").longValueExact(),
            number(estimate, "visitMinutes").longValueExact(), number(estimate, "admissionTwd").longValueExact(),
            string(estimate, "methodDescription")), if (timed) string(root, "title") else "",
            timed && boolean(root, "outboundOnly"),
            if (timed) root.getAsJsonArray("legTravelMinutes")?.map { item ->
                require(item.isJsonPrimitive && item.asJsonPrimitive.isNumber)
                item.asBigDecimal.longValueExact()
            } else null)
    } catch (e: Exception) {
        throw IOException("Invalid or unsupported saved trip snapshot", e)
    }

    /** A single spot in the same format as a stop of a current snapshot. */
    fun encodeSpot(spot: LocalAttraction): String = stop(spot, timed = true).toString()

    fun decodeSpot(json: String): LocalAttraction = try {
        readStop(JsonParser.parseString(json).asJsonObject, timed = true)
    } catch (e: Exception) {
        throw IOException("Invalid saved spot", e)
    }

    private fun stop(stop: LocalAttraction, timed: Boolean) = JsonObject().apply {
        addProperty("id", stop.id)
        add("location", location(stop.location))
        addProperty("address", stop.address)
        add("preferences", preferences(stop.preferences))
        addProperty("visitMinutes", stop.visitMinutes)
        addProperty("admissionTwd", stop.admissionTwd)
        addProperty("sourceUrl", stop.sourceUrl)
        if (timed) {
            addProperty("feeKnown", stop.feeKnown)
            add("details", gson.toJsonTree(stop.details))
        }
    }

    private fun readStop(stop: JsonObject, timed: Boolean): LocalAttraction {
        val stopFields = arrayOf("id", "location", "address", "preferences", "visitMinutes", "admissionTwd", "sourceUrl")
        if (timed) requireKeys(stop, *stopFields, "feeKnown", "details") else requireKeys(stop, *stopFields)
        val id = string(stop, "id")
        return LocalAttraction(OnlineAttractions.currentId(id), readLocation(stop.getAsJsonObject("location")),
            string(stop, "address"), readPreferences(stop.getAsJsonArray("preferences")),
            number(stop, "visitMinutes").intValueExact(), number(stop, "admissionTwd").intValueExact(),
            string(stop, "sourceUrl"),
            if (timed) boolean(stop, "feeKnown") else !id.startsWith(OnlineAttractions.PREFIX),
            if (timed) gson.fromJson(stop.get("details"), AttractionDetails::class.java) else null)
    }

    private fun location(value: Departure) = JsonObject().apply {
        addProperty("name", value.name)
        addProperty("latitude", value.latitude)
        addProperty("longitude", value.longitude)
    }

    private fun readLocation(value: JsonObject): Departure {
        requireKeys(value, "name", "latitude", "longitude")
        return Departure(string(value, "name"), number(value, "latitude").toDouble(), number(value, "longitude").toDouble())
    }

    private fun requireKeys(value: JsonObject, vararg expected: String) {
        require(value.keySet() == expected.toSet()) { "Missing or unexpected snapshot fields" }
    }

    private fun preferences(values: Set<PlacePreference>) = JsonArray().apply {
        values.map { it.name }.sorted().forEach { add(it) }
    }

    private fun readPreferences(values: JsonArray): Set<PlacePreference> {
        val result = values.map { value -> PlacePreference.valueOf(text(value)) }
        require(result.distinct().size == result.size) { "Duplicate preferences" }
        return result.toSet()
    }

    private fun text(value: JsonElement): String {
        require(value.isJsonPrimitive && value.asJsonPrimitive.isString)
        return value.asString
    }

    private fun string(value: JsonObject, key: String): String = text(requireNotNull(value.get(key)))

    private fun number(value: JsonObject, key: String): java.math.BigDecimal {
        val element = requireNotNull(value.get(key))
        require(element.isJsonPrimitive && element.asJsonPrimitive.isNumber)
        return element.asBigDecimal
    }

    private fun nullableNumber(value: JsonObject, key: String) =
        if (value.get(key).isJsonNull) null else number(value, key)

    private fun boolean(value: JsonObject, key: String): Boolean {
        val element = value.get(key)
        require(element.isJsonPrimitive && element.asJsonPrimitive.isBoolean)
        return element.asBoolean
    }
}
