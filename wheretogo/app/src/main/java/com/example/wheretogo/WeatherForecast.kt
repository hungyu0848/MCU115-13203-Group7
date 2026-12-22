package com.example.wheretogo

import com.google.gson.JsonParser
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

data class HourlyWeather(
    val timeEpochSeconds: Long,
    val timeZone: String,
    val temperatureC: Double?,
    val condition: WeatherCondition,
    val precipitationProbability: Int?,
    val windKmh: Double? = null
)

/** Open-Meteo forecast values are hourly model estimates, not observations. */
object WeatherForecast {
    fun requestUrl(latitude: Double, longitude: Double): String = requestUrl(listOf(latitude to longitude))

    fun requestUrl(places: List<Pair<Double, Double>>): String {
        require(places.isNotEmpty())
        for ((latitude, longitude) in places) {
            require(latitude.isFinite() && latitude in -90.0..90.0)
            require(longitude.isFinite() && longitude in -180.0..180.0)
        }
        return "https://api.open-meteo.com/v1/forecast?latitude=${places.joinToString(",") { it.first.toString() }}" +
            "&longitude=${places.joinToString(",") { it.second.toString() }}" +
            "&hourly=temperature_2m,weather_code,precipitation_probability,wind_speed_10m" +
            "&timeformat=unixtime&timezone=auto&forecast_days=16&wind_speed_unit=kmh"
    }

    /** Return the nearest supplied hour, but never substitute an out-of-range forecast. */
    fun parseNearest(json: String, targetEpochSeconds: Long): HourlyWeather {
        try {
            val root = JsonParser.parseString(json).asJsonObject
            val zone = root.get("timezone").asString
            require(zone.isNotBlank() && java.util.TimeZone.getAvailableIDs().contains(zone))
            val hourly = root.getAsJsonObject("hourly")
            val times = hourly.getAsJsonArray("time")
            val temperatures = hourly.get("temperature_2m")?.takeUnless { it.isJsonNull }?.asJsonArray
            val codes = hourly.get("weather_code")?.takeUnless { it.isJsonNull }?.asJsonArray
            val probabilities = hourly.get("precipitation_probability")?.takeUnless { it.isJsonNull }?.asJsonArray
            val winds = hourly.get("wind_speed_10m")?.takeUnless { it.isJsonNull }?.asJsonArray
            require(times.size() > 0 && listOfNotNull(temperatures, codes, probabilities, winds).all { it.size() == times.size() })
            val epochs = times.map { it.asBigDecimal.longValueExact() }
            require(epochs.all { it in 0..253402300799L })
            require(epochs.zipWithNext().all { (a, b) -> a < b })
            require(targetEpochSeconds >= epochs.first() && targetEpochSeconds <= epochs.last() + 3599)
            val index = epochs.indices.minBy { abs(epochs[it] - targetEpochSeconds) }
            // A gap or the end of the forecast must not silently substitute a distant hour.
            require(abs(epochs[index] - targetEpochSeconds) <= 1800)
            val temp = temperatures?.get(index)?.takeUnless { it.isJsonNull }?.asDouble
            val probability = probabilities?.get(index)?.takeUnless { it.isJsonNull }?.asBigDecimal?.intValueExact()
            val code = codes?.get(index)?.takeUnless { it.isJsonNull }?.asBigDecimal?.intValueExact()
            val wind = winds?.get(index)?.takeUnless { it.isJsonNull }?.asDouble
            require(temp == null || temp.isFinite())
            require(probability == null || probability in 0..100)
            require(wind == null || wind.isFinite() && wind >= 0)
            return HourlyWeather(epochs[index], zone, temp,
                code?.let(WeatherCondition::fromWmoCode) ?: WeatherCondition.UNKNOWN, probability, wind)
        } catch (e: Exception) {
            throw IOException("Invalid or unavailable weather forecast", e)
        }
    }

    fun fetch(latitude: Double, longitude: Double, targetEpochSeconds: Long): HourlyWeather {
        return parseNearest(fetchSeries(latitude, longitude), targetEpochSeconds)
    }

    /** The highest chance of rain in any hour of an outing, or null when the forecast does not cover it. */
    fun highestRainChance(json: String, from: Long, until: Long): Int? = try {
        val hourly = JsonParser.parseString(json).asJsonObject.getAsJsonObject("hourly")
        val chances = hourly.getAsJsonArray("precipitation_probability")
        hourly.getAsJsonArray("time").withIndex()
            .filter { (_, time) -> time.asLong in from - 1800..until }
            .mapNotNull { (index, _) -> chances[index].takeUnless { it.isJsonNull }?.asInt?.takeIf { it in 0..100 } }
            .maxOrNull()
    } catch (_: RuntimeException) {
        null
    }

    fun fetchSeries(latitude: Double, longitude: Double): String = download(requestUrl(latitude, longitude))

    /** One request for several places; the answers keep the order of [places]. */
    fun fetchSeries(places: List<Pair<Double, Double>>): List<String> = places.chunked(10).flatMap { part ->
        split(download(requestUrl(part)), part.size)
    }

    internal fun split(body: String, expected: Int): List<String> {
        val root = JsonParser.parseString(body)
        val parts = if (root.isJsonArray) root.asJsonArray.map { it.toString() } else listOf(body)
        if (parts.size != expected) throw IOException("Unexpected number of forecasts")
        return parts
    }

    private fun download(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.setRequestProperty("User-Agent", "WhereToGoStudentProject/1.0")
            if (connection.responseCode != 200) throw IOException("Weather HTTP ${connection.responseCode}")
            val body = connection.inputStream.bufferedReader().use { reader ->
                val buffer = CharArray(4096)
                val result = StringBuilder()
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    if (result.length + count > 400_000) throw IOException("Weather response too large")
                    result.append(buffer, 0, count)
                }
                result.toString()
            }
            return body
        } finally { connection.disconnect() }
    }
}
