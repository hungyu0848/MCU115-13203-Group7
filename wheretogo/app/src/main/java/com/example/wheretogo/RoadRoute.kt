package com.example.wheretogo

import android.os.Handler
import android.os.Looper
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * The line to draw along real roads. [snapped] holds the place on the road nearest to each stop,
 * in the order of the stops, so a stop away from the road can be joined to the line.
 */
internal data class RoadRoute(val line: List<Departure>, val snapped: List<Departure>)

/**
 * Road shapes from the public OSRM server run by FOSSGIS, for drawing only: planned times and
 * distances never come from here. Follows its usage policy: at most one request per second,
 * an identifying User-Agent, no bulk use, and answers kept while the app is running.
 */
internal object RoadRoutes {
    private const val ENDPOINT = "https://router.project-osrm.org/route/v1/driving/"
    private const val USER_AGENT = "WhereToGoStudentProject/1.0 (Android; com.example.wheretogo)"
    private const val TIMEOUT_MS = 6000
    private const val TOTAL_MS = 12_000L
    private const val MAX_BYTES = 2 * 1024 * 1024
    private const val MAX_SNAP_METRES = 3000.0
    private const val REQUEST_GAP_MS = 1100L
    private val cache = object : LinkedHashMap<String, RoadRoute>(16, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, RoadRoute>?) = size > 20
    }
    private var nextRequest = System.nanoTime()

    /** One request covers the whole trip, however many stops it has. */
    fun query(stops: List<Departure>): String = stops.joinToString(";") {
        String.format(Locale.US, "%.5f,%.5f", it.longitude, it.latitude)
    } + "?overview=simplified&geometries=geojson&steps=false&continue_straight=false"

    fun cached(stops: List<Departure>): RoadRoute? = synchronized(cache) { cache[query(stops)] }

    /** Blocks; call it away from the main thread. Throws when there is no usable road route. */
    fun load(stops: List<Departure>, endpoint: String = ENDPOINT): RoadRoute {
        val query = query(stops)
        synchronized(cache) { cache[query] }?.let { return it }
        waitForTurn()
        return parse(download(endpoint + query), stops.size).also { synchronized(cache) { cache[query] = it } }
    }

    private fun waitForTurn() {
        val wait = synchronized(this) {
            val now = System.nanoTime()
            val turn = if (nextRequest - now > 0) nextRequest else now
            nextRequest = turn + TimeUnit.MILLISECONDS.toNanos(REQUEST_GAP_MS)
            turn - now
        }
        // Also stops a request that was cancelled before it was sent.
        Thread.sleep(TimeUnit.NANOSECONDS.toMillis(wait) + 1)
    }

    private fun download(address: String): String {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TOTAL_MS)
        val connection = URI(address).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", USER_AGENT)
            if (connection.responseCode != HttpURLConnection.HTTP_OK)
                throw IOException("Road route HTTP ${connection.responseCode}")
            val body = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            connection.inputStream.use { input ->
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    body.write(buffer, 0, count)
                    if (body.size() > MAX_BYTES || System.nanoTime() - deadline > 0)
                        throw IOException("Road route too large or too slow")
                }
            }
            return body.toString("UTF-8")
        } finally {
            connection.disconnect()
        }
    }

    fun parse(json: String, stopCount: Int): RoadRoute {
        val root = JsonParser.parseString(json).asJsonObject
        if (root.get("code")?.asString != "Ok") throw IOException("No road route")
        val line = root.getAsJsonArray("routes").get(0).asJsonObject
            .getAsJsonObject("geometry").getAsJsonArray("coordinates").map { point(it.asJsonArray) }
        val waypoints = root.getAsJsonArray("waypoints").map { it.asJsonObject }
        if (line.size < 2 || waypoints.size != stopCount) throw IOException("Incomplete road route")
        // A stop this far from any road (an outlying island, say) would get a misleading line.
        if (waypoints.any { metres(it) > MAX_SNAP_METRES }) throw IOException("Stop too far from a road")
        return RoadRoute(line, waypoints.map { point(it.getAsJsonArray("location")) })
    }

    private fun metres(waypoint: JsonObject) = waypoint.get("distance")?.asDouble ?: 0.0

    private fun point(pair: JsonArray) =
        Departure("road", pair.get(1).asDouble, pair.get(0).asDouble)
}

/** Loads one road route at a time for a map view. Use it from the main thread. */
internal class RoadRouteLoader {
    private val ui = Handler(Looper.getMainLooper())
    private var wanted: List<Departure>? = null
    private var worker: Thread? = null
    private var failedAt = 0L

    /** Calls [onReady] only on success; without it the map simply keeps its straight lines. */
    fun request(stops: List<Departure>, load: (List<Departure>) -> RoadRoute, onReady: (RoadRoute) -> Unit) {
        if (stops.distinctBy { it.latitude to it.longitude }.size < 2) { cancel(); return }
        if (stops == wanted) {
            if (worker != null) return
            if (System.nanoTime() - failedAt < TimeUnit.SECONDS.toNanos(RETRY_SECONDS)) return
        }
        cancel()
        wanted = stops
        worker = thread(name = "road-route", isDaemon = true) {
            val self = Thread.currentThread()
            // Whatever goes wrong here (no network, a changed answer), the trip must stay usable.
            val road = try { load(stops) } catch (_: Exception) { null }
            ui.post {
                if (worker === self) {
                    worker = null
                    if (road == null) failedAt = System.nanoTime() else { wanted = null; onReady(road) }
                }
            }
        }
    }

    fun cancel() {
        worker?.interrupt()
        worker = null
        wanted = null
    }

    private companion object { const val RETRY_SECONDS = 10L }
}
