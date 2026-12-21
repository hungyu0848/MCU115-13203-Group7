package com.example.wheretogo

import android.os.SystemClock
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.google.gson.JsonParser
import java.io.IOException
import java.io.Reader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.Executors

/** A place found by the OpenStreetMap Nominatim geocoder. */
internal data class PlaceResult(val location: Departure, val address: String)

/**
 * Free-text place search for the departure field, backed by the public Nominatim service.
 * Follows its usage policy: requests only on an explicit search, at most one per second,
 * an identifying User-Agent, cached answers and no personal data in the query.
 */
internal object PlaceSearch {
    const val ATTRIBUTION = "https://www.openstreetmap.org/copyright"
    private const val ENDPOINT = "https://nominatim.openstreetmap.org/search"
    private const val USER_AGENT = "WhereToGo/2.1 (Android course project)"
    // Prefer results in northern Taiwan without excluding the rest of the country.
    private const val VIEWBOX = "120.8,25.35,122.05,24.3"
    private val cache = object : LinkedHashMap<String, List<PlaceResult>>(16, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<PlaceResult>>?) = size > 30
    }
    private var lastRequest = 0L

    @Synchronized fun search(query: String): List<PlaceResult> {
        val keyword = query.trim()
        if (keyword.isEmpty()) return emptyList()
        cache[keyword]?.let { return it }
        val wait = 1100 - (SystemClock.elapsedRealtime() - lastRequest)
        if (wait > 0) Thread.sleep(wait)
        lastRequest = SystemClock.elapsedRealtime()
        val url = "$ENDPOINT?format=jsonv2&addressdetails=0&limit=10&countrycodes=tw&accept-language=zh-TW" +
            "&viewbox=$VIEWBOX&q=" + URLEncoder.encode(keyword, "UTF-8")
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 10000
        connection.setRequestProperty("User-Agent", USER_AGENT)
        connection.setRequestProperty("Accept-Language", "zh-TW")
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("Place search unavailable")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use(::parse).also { cache[keyword] = it }
        } finally {
            connection.disconnect()
        }
    }

    fun parse(input: Reader): List<PlaceResult> = JsonParser.parseReader(input).asJsonArray.mapNotNull { item ->
        val row = item.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
        val lat = row.get("lat")?.asString?.toDoubleOrNull() ?: return@mapNotNull null
        val lon = row.get("lon")?.asString?.toDoubleOrNull() ?: return@mapNotNull null
        val full = row.get("display_name")?.asString?.trim().orEmpty()
        val name = row.get("name")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
            .ifEmpty { full.substringBefore(',').trim() }
        if (name.isEmpty() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return@mapNotNull null
        // Nominatim lists the address from the smallest unit up; show it the Taiwanese way, largest first.
        val address = full.split(',').map { it.trim() }.drop(1)
            .filterNot { it == "臺灣" || it == "台灣" || it.all { c -> c.isDigit() } }.reversed().joinToString("")
        PlaceResult(Departure(name, lat, lon), address)
    }.distinctBy { it.location.name to it.address }
}

internal class PlaceSearchViewModel : ViewModel() {
    sealed class State {
        object Idle : State()
        data class Loading(val query: String) : State()
        data class Failed(val query: String) : State()
        data class Ready(val query: String, val places: List<PlaceResult>) : State()
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val mutableState = MutableLiveData<State>(State.Idle)
    val state: LiveData<State> = mutableState

    fun search(query: String) {
        val keyword = query.trim()
        if (keyword.isEmpty()) { mutableState.value = State.Idle; return }
        val current = mutableState.value
        if ((current is State.Loading && current.query == keyword) ||
            (current is State.Ready && current.query == keyword)) return
        mutableState.value = State.Loading(keyword)
        executor.execute {
            val result = try {
                State.Ready(keyword, PlaceSearch.search(keyword))
            } catch (_: Exception) {
                State.Failed(keyword)
            }
            mutableState.postValue(result)
        }
    }

    override fun onCleared() {
        executor.shutdownNow()
    }
}
