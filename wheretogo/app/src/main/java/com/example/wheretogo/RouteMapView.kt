package com.example.wheretogo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.http.HttpResponseCache
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.View
import android.view.MotionEvent
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.hypot

enum class MapLoadState { IDLE, LOADING, READY, FAILED }

/** A bounded, non-prefetching native OSM viewport; no JS, location permission or API key. */
class RouteMapView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    /** Drawn at [x], [y]; that is a little beside the real place when another marker would cover it. */
    private data class Marker(val indices: List<Int>, val x: Float, val y: Float, val placeX: Float, val placeY: Float,
                              val label: String)

    private var locations = emptyList<Departure>()
    private var markers = emptyList<Marker>()
    private var geometry: RouteMapGeometry? = null
    private var tiles = emptyList<MapTile>()
    private val images = mutableMapOf<MapTile, Bitmap>()
    private var executor = Executors.newSingleThreadExecutor()
    private var loadingJob: Future<*>? = null
    private val generation = AtomicInteger()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val primary = context.getColor(R.color.travel_primary)
    private val deepBlue = context.getColor(R.color.travel_deep_blue)
    private val leader = context.getColor(R.color.travel_text)
    private val backdrop = context.getColor(R.color.travel_secondary_container)
    private val path = Path()
    private val tileBounds = RectF()
    private val ui = Handler(Looper.getMainLooper())
    private val autoLoad = Runnable {
        if (loadState == MapLoadState.IDLE) loadVisibleTiles()
    }
    private val scale get() = resources.displayMetrics.density.toDouble()
    var onStateChanged: ((MapLoadState) -> Unit)? = null
    var onMarkerSelected: ((List<Int>) -> Unit)? = null
    var loadState = MapLoadState.IDLE
        private set
    internal var tileLoader: (MapTile) -> Bitmap = { downloadTile(it) }
    private val roads = RoadRouteLoader()
    private var road: RoadRoute? = null
    internal var roadLoader: (List<Departure>) -> RoadRoute = { RoadRoutes.load(it) }

    fun setRoute(route: TripRoute) {
        val points = listOf(route.conditions.departure) + route.stops.map { it.location }
        if (points != locations) {
            locations = points
            road = RoadRoutes.cached(points)
            rebuildGeometry()
            contentDescription = context.getString(R.string.route_map_description,
                locations.mapIndexed { index, location -> "${label(index)} ${location.name}" }.joinToString("，"))
            invalidate()
        }
        scheduleAutoLoad()
        requestRoad()
    }

    /** Straight lines show at once; the road line replaces them if and when it arrives. */
    private fun requestRoad() {
        if (road != null) return
        val stops = locations
        roads.request(stops, roadLoader) { answer ->
            if (stops == locations) {
                road = answer
                rebuildGeometry()
                scheduleAutoLoad()
                invalidate()
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildGeometry()
        scheduleAutoLoad()
    }

    private fun rebuildGeometry() {
        val viewport = if (locations.isNotEmpty() && width / scale >= 96 && height / scale >= 96)
            RouteMapGeometry.fitRoad(locations, road?.line.orEmpty(), width / scale, height / scale) else null
        if (viewport != geometry) {
            cancelLoading()
            geometry = viewport
            tiles = viewport?.tiles().orEmpty()
            images.keys.retainAll(tiles.toSet())
            updateState(MapLoadState.IDLE)
        }
        path.rewind()
        val pixels = viewport?.let { map -> locations.map(map::point) }.orEmpty()
        val along = road
        if (viewport == null || along == null) addLine(pixels) else {
            addLine(along.line.map(viewport::point))
            // Joins each stop to the road nearest to it.
            pixels.zip(along.snapped.map(viewport::point)).forEach { (stop, onRoad) -> addLine(listOf(stop, onRoad)) }
        }
        val groups = pixels.indices.groupBy { locations[it].latitude to locations[it].longitude }.values.toList()
        val places = groups.map { pixels[it.first()] }
        val shown = viewport?.let { RouteMapGeometry.spread(places, MARKER_GAP, it.width, it.height) }.orEmpty()
        markers = groups.mapIndexed { index, indices ->
            Marker(indices, (shown[index].x * scale).toFloat(), (shown[index].y * scale).toFloat(),
                (places[index].x * scale).toFloat(), (places[index].y * scale).toFloat(),
                label(indices.first()) + if (indices.size > 1) "+" else "")
        }
    }

    /** The same start mark and numbers as the list of stops. */
    private fun label(index: Int) = if (index == 0) context.getString(R.string.route_start_badge) else index.toString()

    private fun addLine(points: List<MapPoint>) = points.forEachIndexed { index, point ->
        val x = (point.x * scale).toFloat()
        val y = (point.y * scale).toFloat()
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }

    private fun scheduleAutoLoad() {
        ui.removeCallbacks(autoLoad)
        ui.post(autoLoad)
    }

    fun loadVisibleTiles() {
        if (!isAttachedToWindow || !isShown || geometry == null) return
        requestRoad()
        if (loadState == MapLoadState.LOADING || loadState == MapLoadState.READY) return
        if (tiles.size > 24 || tiles.isEmpty()) { updateState(MapLoadState.FAILED); return }
        val pending = tiles.filterNot(images::containsKey)
        if (pending.isEmpty()) { updateState(MapLoadState.READY); return }
        val token = generation.get()
        val loader = tileLoader
        val cacheDir = context.applicationContext.cacheDir
        updateState(MapLoadState.LOADING)
        loadingJob = executor.submit {
            var failed = false
            try {
                // Android's HTTP cache respects Cache-Control, Expires and conditional validation.
                synchronized(cacheLock) {
                    if (HttpResponseCache.getInstalled() == null)
                        HttpResponseCache.install(File(cacheDir, "osm-http"), 20L * 1024 * 1024)
                }
                for (tile in pending) {
                    if (generation.get() != token || Thread.currentThread().isInterrupted) return@submit
                    val bitmap = loader(tile)
                    if (generation.get() != token || Thread.currentThread().isInterrupted) return@submit
                    ui.post {
                        if (generation.get() == token) { images[tile] = bitmap; invalidate() }
                    }
                }
            } catch (_: IOException) { failed = true }
            ui.post {
                if (generation.get() == token) {
                    loadingJob = null
                    updateState(if (failed) MapLoadState.FAILED else MapLoadState.READY)
                }
            }
        }
    }

    private fun downloadTile(tile: MapTile): Bitmap {
        val connection = URL("$TILE_BASE/${tile.zoom}/${tile.x}/${tile.y}.png").openConnection() as HttpURLConnection
        try {
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.useCaches = true
            // Any non-success (including 403/429) stops this batch without an automatic retry.
            if (connection.responseCode != 200) throw IOException("Map tile HTTP ${connection.responseCode}")
            return connection.inputStream.use { BitmapFactory.decodeStream(it) }
                ?: throw IOException("Invalid map tile image")
        } finally { connection.disconnect() }
    }

    private fun updateState(state: MapLoadState) {
        if (state == loadState) return
        loadState = state
        onStateChanged?.invoke(state)
        invalidate()
    }

    fun cancelLoading() {
        ui.removeCallbacksAndMessages(null)
        if (loadState != MapLoadState.LOADING) return
        generation.incrementAndGet()
        loadingJob?.cancel(true)
        loadingJob = null
        updateState(MapLoadState.IDLE)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(backdrop)
        if (geometry == null) return
        val factor = scale.toFloat()
        images.forEach { (tile, bitmap) ->
            paint.color = Color.WHITE
            tileBounds.set((tile.left * scale).toFloat(), (tile.top * scale).toFloat(),
                ((tile.left + 256) * scale).toFloat(), ((tile.top + 256) * scale).toFloat())
            canvas.drawBitmap(bitmap, null, tileBounds, paint)
        }
        paint.color = primary
        paint.strokeWidth = 2 * factor
        paint.style = Paint.Style.STROKE
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
        paint.color = leader
        markers.forEach { marker ->
            if (hypot(marker.x - marker.placeX, marker.y - marker.placeY) < factor) return@forEach
            canvas.drawLine(marker.placeX, marker.placeY, marker.x, marker.y, paint)
            canvas.drawCircle(marker.placeX, marker.placeY, 3 * factor, paint)
        }
        markers.forEach { marker ->
            paint.color = Color.WHITE
            canvas.drawCircle(marker.x, marker.y, 17 * factor, paint)
            paint.color = if (marker.indices.first() == 0) deepBlue else primary
            canvas.drawCircle(marker.x, marker.y, 14 * factor, paint)
            paint.color = Color.WHITE
            paint.textSize = 13 * factor
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(marker.label, marker.x, marker.y - (paint.ascent() + paint.descent()) / 2, paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) return geometry != null
        if (event.actionMasked != MotionEvent.ACTION_UP) return true
        val hit = markers.minByOrNull { kotlin.math.hypot(it.x - event.x, it.y - event.y) } ?: return false
        if (kotlin.math.hypot(hit.x - event.x, hit.y - event.y) <= 24 * scale) {
            performClick()
            onMarkerSelected?.invoke(hit.indices)
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onDetachedFromWindow() {
        cancelLoading()
        roads.cancel()
        executor.shutdownNow()
        super.onDetachedFromWindow()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (executor.isShutdown) executor = Executors.newSingleThreadExecutor()
        scheduleAutoLoad()
        requestRoad()
    }

    companion object {
        private val cacheLock = Any()
        // Two markers of 17 dp radius and a little air, in the logical pixels of RouteMapGeometry.
        private const val MARKER_GAP = 36.0
        private const val TILE_BASE = "https://tile.openstreetmap.org"
        private const val USER_AGENT = "WhereToGoStudentProject/1.0 (Android; com.example.wheretogo)"
    }
}
