package com.example.wheretogo

import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import java.util.concurrent.Executors

/** Keeps the forecast at the departure point, so a wet day can bring indoor places forward. */
internal class RainViewModel : ViewModel() {
    private class Forecast(val place: Departure, val series: String)

    private val executor = Executors.newSingleThreadExecutor()
    private val forecast = MutableLiveData<Forecast?>()
    private var requested: Departure? = null
    /** Changes whenever another forecast arrives; ask [chance] for the value. */
    val updates: LiveData<*> = forecast

    /** Suggestions work without a forecast, so a failure only means no change; the next visit tries again. */
    fun load(place: Departure) {
        if (requested == place) return
        requested = place
        executor.execute {
            val series = try {
                WeatherForecast.fetchSeries(place.latitude, place.longitude)
            } catch (e: Exception) {
                Log.w("RainForecast", "Forecast for the suggestions failed", e)
                null
            }
            handleResult(place, series)
        }
    }

    private fun handleResult(place: Departure, series: String?) {
        if (series != null) forecast.postValue(Forecast(place, series))
        else android.os.Handler(android.os.Looper.getMainLooper()).post { if (requested == place) requested = null }
    }

    fun chance(conditions: TripConditions): Int? {
        val known = forecast.value?.takeIf { it.place == conditions.departure } ?: return null
        val leaving = conditions.departureEpochSeconds ?: return null
        return WeatherForecast.highestRainChance(known.series, leaving, leaving + conditions.availableTime.minutes * 60L)
    }

    override fun onCleared() {
        executor.shutdownNow()
    }

    companion object {
        const val LIKELY = 60
    }
}
