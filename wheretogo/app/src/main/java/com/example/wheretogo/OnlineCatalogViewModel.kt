package com.example.wheretogo

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import java.util.concurrent.Executors

internal class OnlineCatalogViewModel : ViewModel() {
    sealed class State {
        object Idle : State()
        object Loading : State()
        object Failed : State()
        data class Ready(val spots: List<LocalAttraction>) : State()
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val mutableState = MutableLiveData<State>(State.Idle)
    val state: LiveData<State> = mutableState

    fun load() {
        val current = mutableState.value
        if (current == State.Loading || current is State.Ready) return
        mutableState.value = State.Loading
        executor.execute {
            val result = try {
                State.Ready(readCatalogue())
            } catch (e: Exception) {
                Log.w("OnlineCatalog", "Online attraction download failed", e)
                State.Failed
            }
            mutableState.postValue(result)
        }
    }

    override fun onCleared() {
        executor.shutdownNow()
    }

    private companion object {
        const val CACHE_MILLIS = 6 * 60 * 60_000L
        private var cached: List<LocalAttraction>? = null
        private var fetchedAt = 0L

        // Called only on the worker. Concurrent screens share a single successful download.
        @Synchronized fun readCatalogue(): List<LocalAttraction> {
            val current = cached
            if (current != null && SystemClock.elapsedRealtime() - fetchedAt < CACHE_MILLIS) return current
            return try {
                OnlineAttractions.download().also {
                    fetchedAt = SystemClock.elapsedRealtime()
                    cached = it
                }
            } catch (e: Exception) {
                // An older list beats none; the next screen tries again.
                if (current == null) throw e
                Log.w("OnlineCatalog", "Kept the earlier attraction list", e)
                current
            }
        }
    }
}
