package com.example.wheretogo

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.textfield.TextInputEditText
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors

/** The daytime hours of the next three days for one place. */
internal class PlaceWeatherViewModel : ViewModel() {
    data class Day(val label: Int, val epochSeconds: Long, val hours: List<Pair<Int, HourlyWeather>>)
    data class State(val place: Departure? = null, val days: List<Day> = emptyList(),
                     val loading: Boolean = false, val failed: Boolean = false)

    private val executor = Executors.newSingleThreadExecutor()
    private val mutableState = MutableLiveData(State())
    val state: LiveData<State> = mutableState

    fun load(place: Departure) {
        val current = mutableState.value
        if (current?.place == place && !current.failed) return
        mutableState.value = State(place, loading = true)
        executor.execute {
            val result = try {
                val days = daytime(WeatherForecast.fetchSeries(place.latitude, place.longitude),
                    System.currentTimeMillis() / 1000)
                State(place, days, failed = days.isEmpty())
            } catch (_: Exception) {
                State(place, failed = true)
            }
            if (mutableState.value?.place == place) mutableState.postValue(result)
        }
    }

    override fun onCleared() {
        executor.shutdownNow()
    }

    companion object {
        private val LABELS = listOf(R.string.weather_today, R.string.weather_tomorrow, R.string.weather_day_after)

        fun daytime(series: String, now: Long): List<Day> = LABELS.mapIndexedNotNull { offset, label ->
            val day = Calendar.getInstance(TimeZone.getTimeZone("Asia/Taipei")).apply {
                timeInMillis = now * 1000
                add(Calendar.DAY_OF_MONTH, offset)
                set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            val hours = (9..21 step 3).mapNotNull { hour ->
                day.set(Calendar.HOUR_OF_DAY, hour)
                val time = day.timeInMillis / 1000
                if (time < now - 3600) null
                else runCatching { WeatherForecast.parseNearest(series, time) }.getOrNull()?.let { hour to it }
            }
            if (hours.isEmpty()) null else Day(label, day.timeInMillis / 1000, hours)
        }
    }
}

class WeatherActivity : AppCompatActivity() {
    private val usage by lazy { PageUsage(this) }
    private lateinit var weather: PlaceWeatherViewModel
    private lateinit var places: PlaceSearchViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (SavedTripViewModel.activeAccountId(this) <= 0) {
            finish()
            return
        }
        enableTravelEdgeToEdge()
        setContentView(R.layout.activity_weather)
        findViewById<View>(R.id.weather_page).applyTravelInsets()
        usage.show("weather")
        findViewById<View>(R.id.weather_back).setOnClickListener { finish() }
        weather = ViewModelProvider(this)[PlaceWeatherViewModel::class.java]
        places = ViewModelProvider(this)[PlaceSearchViewModel::class.java]
        findViewById<TextInputEditText>(R.id.weather_query).setOnEditorActionListener { field, action, event ->
            val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
            if (action != EditorInfo.IME_ACTION_SEARCH && !enter) return@setOnEditorActionListener false
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(field.windowToken, 0)
            places.search(field.text.toString())
            true
        }
        findViewById<View>(R.id.weather_retry).setOnClickListener { weather.state.value?.place?.let(weather::load) }
        places.state.observe(this) { renderPlaces(it) }
        weather.state.observe(this) { renderWeather(it) }
        if (savedInstanceState == null) intent.getStringExtra(EXTRA_NAME)?.let { name ->
            weather.load(Departure(name, intent.getDoubleExtra(EXTRA_LATITUDE, 0.0), intent.getDoubleExtra(EXTRA_LONGITUDE, 0.0)))
        }
    }

    private fun renderPlaces(state: PlaceSearchViewModel.State) {
        val found = (state as? PlaceSearchViewModel.State.Ready)?.places.orEmpty()
        val message = when {
            state is PlaceSearchViewModel.State.Loading -> R.string.place_searching
            state is PlaceSearchViewModel.State.Failed -> R.string.departure_search_failed
            state is PlaceSearchViewModel.State.Ready && found.isEmpty() -> R.string.departure_search_empty
            else -> null
        }
        findViewById<TextView>(R.id.weather_search_status).apply {
            isVisible = message != null
            text = message?.let { getString(it) }.orEmpty()
        }
        val list = findViewById<LinearLayout>(R.id.weather_places)
        list.removeAllViews()
        found.take(6).forEach { place ->
            val row = layoutInflater.inflate(R.layout.item_place_result, list, false)
            row.findViewById<TextView>(R.id.place_name).text = place.location.name
            row.findViewById<TextView>(R.id.place_address).apply {
                text = place.address
                isVisible = place.address.isNotBlank()
            }
            row.setOnClickListener {
                places.search("")
                weather.load(place.location)
            }
            list.addView(row)
        }
        findViewById<View>(R.id.weather_result).isVisible = found.isEmpty()
    }

    private fun renderWeather(state: PlaceWeatherViewModel.State) {
        findViewById<TextView>(R.id.weather_place).text = state.place?.name ?: getString(R.string.weather_pick_place)
        findViewById<View>(R.id.weather_progress).isVisible = state.loading
        findViewById<View>(R.id.weather_failed).isVisible = state.failed
        findViewById<View>(R.id.weather_retry).isVisible = state.failed
        val list = findViewById<LinearLayout>(R.id.weather_days)
        list.removeAllViews()
        for (day in state.days) {
            val card = layoutInflater.inflate(R.layout.item_weather_day, list, false)
            card.findViewById<TextView>(R.id.weather_day_title).text =
                getString(R.string.weather_day_title, getString(day.label), TripClock.format(day.epochSeconds).substring(5, 10).replace('-', '/'))
            card.findViewById<View>(R.id.weather_day_rain).isVisible =
                day.hours.any { (_, hour) -> (hour.precipitationProbability ?: 0) >= 60 }
            val hours = card.findViewById<LinearLayout>(R.id.weather_day_hours)
            for ((hour, value) in day.hours) {
                val row = layoutInflater.inflate(R.layout.item_weather_hour, hours, false)
                row.findViewById<TextView>(R.id.weather_hour).text = getString(R.string.weather_hour, hour)
                row.findViewById<TextView>(R.id.weather_condition).text = getString(value.condition.label())
                row.findViewById<TextView>(R.id.weather_values).text = getString(R.string.weather_hour_values,
                    value.temperatureC?.let { getString(R.string.weather_degrees, it) } ?: "–",
                    value.precipitationProbability?.let { getString(R.string.weather_probability, it) } ?: "–")
                hours.addView(row)
            }
            list.addView(card)
        }
    }

    override fun onResume() {
        super.onResume()
        usage.resume()
    }

    override fun onPause() {
        usage.pause()
        super.onPause()
    }

    companion object {
        const val EXTRA_NAME = "weather_place"
        const val EXTRA_LATITUDE = "weather_latitude"
        const val EXTRA_LONGITUDE = "weather_longitude"
    }
}
