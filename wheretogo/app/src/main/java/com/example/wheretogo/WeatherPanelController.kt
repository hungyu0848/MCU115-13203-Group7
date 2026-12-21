package com.example.wheretogo

import android.app.Activity
import android.os.SystemClock
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger

/** One explicit request per stop, serialized; old results cannot update a new screen. */
class WeatherPanelController(private val activity: Activity) {
    private val executor = Executors.newSingleThreadExecutor()
    private val generation = AtomicInteger()
    private var stops = emptyList<LocalAttraction>()
    private var arrivals = emptyList<Long>()
    private var loading = false
    private var requested = false
    private var job: Future<*>? = null
    // Accessed only from the single worker, never persisted or shared across users.
    private val cache = object : LinkedHashMap<Pair<Double, Double>, Pair<Long, String>>(32, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<Double, Double>, Pair<Long, String>>?) =
            size > 32
    }
    private var lastRequestMillis = 0L
    private val button get() = activity.findViewById<MaterialButton>(R.id.weather_load)
    private val status get() = activity.findViewById<TextView>(R.id.weather_status)
    private val results get() = activity.findViewById<LinearLayout>(R.id.weather_results)

    init { button.setOnClickListener { load() } }

    fun setStops(value: List<LocalAttraction>, targets: List<Long>) {
        if (value == stops && targets == arrivals) return
        val refresh = requested && value.map { it.id }.any { id -> stops.any { it.id == id } }
        cancel()
        stops = value.toList()
        arrivals = targets.toList()
        results.removeAllViews()
        button.isEnabled = arrivals.size == stops.size && stops.isNotEmpty()
        status.text = if (button.isEnabled) "" else activity.getString(R.string.v2_date_missing)
        requested = refresh
        if (refresh && button.isEnabled) load()
    }

    /** Online-first: fetch the forecast as soon as the details page opens, once per stop list. */
    fun autoLoad() {
        if (!requested && !loading && button.isEnabled) load()
    }

    private fun load() {
        if (loading || stops.isEmpty() || arrivals.size != stops.size) return
        val token = generation.incrementAndGet()
        val selected = stops.zip(arrivals)
        val now = System.currentTimeMillis() / 1000
        requested = true
        loading = true
        button.isEnabled = false
        status.setText(R.string.weather_loading)
        results.removeAllViews()
        job = executor.submit {
            var failures = false
            val failedRequests = mutableSetOf<Pair<Double, Double>>()
            for ((stop, target) in selected) {
                if (generation.get() != token || Thread.currentThread().isInterrupted) return@submit
                val key = stop.location.latitude to stop.location.longitude
                val cached = cache[key]?.takeIf {
                    SystemClock.elapsedRealtime() - it.first < 10 * 60_000L
                }
                val series = if (target !in (now - 86400)..(now + 16L * 86400) || key in failedRequests) null
                else if (cached != null) cached.second else {
                    val wait = (1100L - (SystemClock.elapsedRealtime() - lastRequestMillis)).coerceAtLeast(0)
                    if (wait > 0) try { Thread.sleep(wait) } catch (_: InterruptedException) { return@submit }
                    if (generation.get() != token) return@submit
                    lastRequestMillis = SystemClock.elapsedRealtime()
                    try {
                        WeatherForecast.fetchSeries(key.first, key.second).also {
                            cache[key] = SystemClock.elapsedRealtime() to it
                        }
                    } catch (_: Exception) { failedRequests.add(key); null }
                }
                val forecast = series?.let { runCatching { WeatherForecast.parseNearest(it, target) }.getOrNull() }
                if (forecast == null) failures = true
                activity.runOnUiThread {
                    if (generation.get() == token && !activity.isFinishing && !activity.isDestroyed) {
                        val text = if (forecast == null) activity.getString(R.string.weather_row_failed, stop.location.name)
                            else format(stop.location.name, forecast)
                        results.addView(TextView(activity).apply {
                            this.text = text
                            setTextAppearance(R.style.TextAppearance_WhereToGo_Body)
                            val padding = resources.getDimensionPixelSize(R.dimen.travel_space_small)
                            setPadding(0, padding, 0, padding)
                        })
                    }
                }
            }
            activity.runOnUiThread {
                if (generation.get() == token && !activity.isFinishing && !activity.isDestroyed) {
                    loading = false
                    button.isEnabled = true
                    status.setText(if (failures) R.string.weather_partial else R.string.weather_complete)
                }
            }
        }
    }

    private fun format(name: String, weather: HourlyWeather): String {
        val formatter = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.TAIWAN)
        formatter.timeZone = TimeZone.getTimeZone(weather.timeZone)
        val temperature = weather.temperatureC?.let { activity.getString(R.string.weather_temperature, it) }
            ?: activity.getString(R.string.weather_unavailable)
        val probability = weather.precipitationProbability?.let { activity.getString(R.string.weather_probability, it) }
            ?: activity.getString(R.string.weather_unavailable)
        val base = activity.getString(R.string.weather_row, name, formatter.format(Date(weather.timeEpochSeconds * 1000)),
            weather.timeZone, activity.getString(conditionLabel(weather.condition)), temperature, probability)
        val wind = weather.windKmh?.let { activity.getString(R.string.weather_wind, it) }
            ?: activity.getString(R.string.weather_unavailable)
        return base + "\n" + activity.getString(R.string.weather_wind_label, wind) +
            if ((weather.precipitationProbability ?: 0) >= 60) "\n" + activity.getString(R.string.weather_rain_reminder)
            else ""
    }

    private fun conditionLabel(condition: WeatherCondition): Int = when (condition) {
        WeatherCondition.CLEAR, WeatherCondition.MAINLY_CLEAR -> R.string.weather_clear
        WeatherCondition.PARTLY_CLOUDY, WeatherCondition.OVERCAST -> R.string.weather_cloudy
        WeatherCondition.FOG, WeatherCondition.RIME_FOG -> R.string.weather_fog
        WeatherCondition.LIGHT_DRIZZLE, WeatherCondition.MODERATE_DRIZZLE, WeatherCondition.DENSE_DRIZZLE -> R.string.weather_drizzle
        WeatherCondition.LIGHT_FREEZING_DRIZZLE, WeatherCondition.DENSE_FREEZING_DRIZZLE,
        WeatherCondition.LIGHT_FREEZING_RAIN, WeatherCondition.HEAVY_FREEZING_RAIN -> R.string.weather_freezing
        WeatherCondition.LIGHT_RAIN, WeatherCondition.MODERATE_RAIN, WeatherCondition.HEAVY_RAIN -> R.string.weather_rain
        WeatherCondition.LIGHT_SNOW, WeatherCondition.MODERATE_SNOW, WeatherCondition.HEAVY_SNOW,
        WeatherCondition.SNOW_GRAINS -> R.string.weather_snow
        WeatherCondition.LIGHT_RAIN_SHOWERS, WeatherCondition.MODERATE_RAIN_SHOWERS,
        WeatherCondition.HEAVY_RAIN_SHOWERS -> R.string.weather_showers
        WeatherCondition.LIGHT_SNOW_SHOWERS, WeatherCondition.HEAVY_SNOW_SHOWERS -> R.string.weather_snow_showers
        WeatherCondition.THUNDERSTORM, WeatherCondition.HEAVY_THUNDERSTORM -> R.string.weather_thunder
        WeatherCondition.THUNDERSTORM_LIGHT_HAIL, WeatherCondition.THUNDERSTORM_HEAVY_HAIL -> R.string.weather_hail
        WeatherCondition.UNKNOWN -> R.string.weather_unknown
    }

    fun cancel() {
        generation.incrementAndGet()
        job?.cancel(true)
        job = null
        if (loading) {
            loading = false
            button.isEnabled = true
            status.setText(R.string.weather_cancelled)
        }
    }

    fun close() { cancel(); executor.shutdownNow() }
}
