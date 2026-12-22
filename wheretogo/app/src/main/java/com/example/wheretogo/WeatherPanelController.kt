package com.example.wheretogo

import android.app.Activity
import android.os.SystemClock
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

/** One request covers every stop; old results cannot update a new screen. */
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
    private val button get() = activity.findViewById<MaterialButton>(R.id.weather_load)
    private val status get() = activity.findViewById<TextView>(R.id.weather_status)
    private val card get() = activity.findViewById<LinearLayout>(R.id.weather_card)

    init { button.setOnClickListener { load() } }

    fun setStops(value: List<LocalAttraction>, targets: List<Long>) {
        if (value == stops && targets == arrivals) return
        val refresh = requested && value.map { it.id }.any { id -> stops.any { it.id == id } }
        cancel()
        stops = value.toList()
        arrivals = targets.toList()
        card.isVisible = false
        button.isEnabled = arrivals.size == stops.size && stops.isNotEmpty()
        showStatus(if (button.isEnabled) null else R.string.v2_date_missing)
        requested = refresh
        if (refresh && button.isEnabled) load()
    }

    /** Online-first: fetch the forecast as soon as the details page opens, once per stop list. */
    fun autoLoad() {
        if (!requested && !loading && button.isEnabled) load()
    }

    private fun showStatus(message: Int?) {
        status.text = message?.let { activity.getString(it) }.orEmpty()
        status.isVisible = message != null
    }

    private fun load() {
        if (loading || stops.isEmpty() || arrivals.size != stops.size) return
        val token = generation.incrementAndGet()
        val selected = stops.zip(arrivals)
        val now = System.currentTimeMillis() / 1000
        requested = true
        loading = true
        button.isEnabled = false
        showStatus(R.string.weather_loading)
        job = executor.submit {
            fun key(stop: LocalAttraction) = stop.location.latitude to stop.location.longitude
            fun cached(stop: LocalAttraction) =
                cache[key(stop)]?.takeIf { SystemClock.elapsedRealtime() - it.first < 10 * 60_000L }?.second
            val reachable = selected.filter { (_, target) -> target in (now - 86400)..(now + 16L * 86400) }.map { it.first }
            val missing = reachable.filter { cached(it) == null }.map(::key).distinct()
            if (missing.isNotEmpty()) try {
                WeatherForecast.fetchSeries(missing).forEachIndexed { index, series ->
                    cache[missing[index]] = SystemClock.elapsedRealtime() to series
                }
            } catch (_: Exception) {
                // Stops without a forecast are shown as such below.
            }
            val forecasts = selected.map { (stop, target) ->
                if (stop !in reachable) null
                else cached(stop)?.let { runCatching { WeatherForecast.parseNearest(it, target) }.getOrNull() }
            }
            activity.runOnUiThread {
                if (generation.get() == token && !activity.isFinishing && !activity.isDestroyed) {
                    loading = false
                    button.isEnabled = true
                    render(selected, forecasts)
                }
            }
        }
    }

    private fun render(selected: List<Pair<LocalAttraction, Long>>, forecasts: List<HourlyWeather?>) {
        val known = forecasts.filterNotNull()
        card.isVisible = known.isNotEmpty()
        showStatus(when {
            known.isEmpty() -> R.string.weather_query_failed
            known.size < forecasts.size -> R.string.weather_partial
            else -> null
        })
        if (known.isEmpty()) return
        val temperatures = known.mapNotNull { it.temperatureC?.roundToInt() }
        // The least pleasant stop decides the picture: it is the one to prepare for.
        val worst = known.maxWith(compareBy({ it.condition.severity() }, { it.precipitationProbability ?: 0 }))
        val rain = known.mapNotNull { it.precipitationProbability }.maxOrNull()
        activity.findViewById<ImageView>(R.id.weather_summary_icon).setImageResource(worst.condition.icon())
        activity.findViewById<TextView>(R.id.weather_summary_temperature).text = when {
            temperatures.isEmpty() -> "–"
            temperatures.min() == temperatures.max() -> activity.getString(R.string.weather_one_temperature, temperatures.min())
            else -> activity.getString(R.string.weather_range, temperatures.min(), temperatures.max())
        }
        activity.findViewById<TextView>(R.id.weather_summary_text).text = listOfNotNull(
            activity.getString(worst.condition.label()),
            rain?.let { activity.getString(R.string.weather_highest_rain, it) }).joinToString("\n")

        val list = activity.findViewById<LinearLayout>(R.id.weather_results)
        list.removeAllViews()
        selected.zip(forecasts).forEachIndexed { index, (visit, weather) ->
            val (stop, arrival) = visit
            val tile = activity.layoutInflater.inflate(R.layout.item_weather_stop, list, false)
            val time = TripClock.format(arrival).drop(11)
            val chance = weather?.precipitationProbability
            tile.isActivated = weather.isWet()
            tile.findViewById<TextView>(R.id.weather_stop_time).text = time
            tile.findViewById<ImageView>(R.id.weather_stop_icon).setImageResource(
                (weather?.condition ?: WeatherCondition.UNKNOWN).icon())
            tile.findViewById<TextView>(R.id.weather_stop_temperature).text =
                weather?.temperatureC?.let { activity.getString(R.string.weather_short_temperature, it.roundToInt()) } ?: "–"
            tile.findViewById<TextView>(R.id.weather_stop_rain).text =
                chance?.let { activity.getString(R.string.weather_short_rain, it) } ?: activity.getString(R.string.weather_no_data)
            tile.findViewById<TextView>(R.id.weather_stop_name).text =
                activity.getString(R.string.weather_stop_name, index + 1, stop.location.name)
            tile.contentDescription = listOfNotNull(stop.location.name, time,
                weather?.let { activity.getString(it.condition.label()) } ?: activity.getString(R.string.weather_no_data),
                weather?.temperatureC?.let { activity.getString(R.string.weather_one_temperature, it.roundToInt()) },
                chance?.let { activity.getString(R.string.weather_short_rain, it) }).joinToString("，")
            list.addView(tile)
        }
        val advice = listOfNotNull(
            R.string.weather_advice_rain.takeIf { known.any { it.isWet() } },
            R.string.weather_advice_wind.takeIf { known.any { (it.windKmh ?: 0.0) >= STRONG_WIND_KMH } })
        activity.findViewById<TextView>(R.id.weather_advice).apply {
            text = advice.joinToString("\n") { activity.getString(it) }
            isVisible = advice.isNotEmpty()
        }
    }

    private fun HourlyWeather?.isWet() = this != null && (precipitationProbability ?: 0) >= 60

    fun cancel() {
        generation.incrementAndGet()
        job?.cancel(true)
        job = null
        if (loading) {
            loading = false
            button.isEnabled = true
            requested = false
            showStatus(R.string.weather_cancelled)
        }
    }

    fun close() { cancel(); executor.shutdownNow() }

    private companion object {
        // Beaufort 6, when riding becomes hard to control.
        const val STRONG_WIND_KMH = 39.0
    }
}

internal fun WeatherCondition.icon(): Int = when (label()) {
    R.string.weather_clear -> R.drawable.ic_weather
    R.string.weather_fog -> R.drawable.ic_weather_fog
    R.string.weather_drizzle, R.string.weather_rain, R.string.weather_showers, R.string.weather_freezing -> R.drawable.ic_weather_rain
    R.string.weather_snow, R.string.weather_snow_showers -> R.drawable.ic_weather_snow
    R.string.weather_thunder, R.string.weather_hail -> R.drawable.ic_weather_thunder
    else -> R.drawable.ic_weather_cloud
}

private fun WeatherCondition.severity(): Int = when (icon()) {
    R.drawable.ic_weather -> 0
    R.drawable.ic_weather_cloud -> 1
    R.drawable.ic_weather_fog -> 2
    R.drawable.ic_weather_rain -> 3
    else -> 4
}

internal fun WeatherCondition.label(): Int = when (this) {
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
