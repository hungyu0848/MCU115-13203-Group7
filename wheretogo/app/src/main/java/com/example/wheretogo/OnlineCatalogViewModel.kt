package com.example.wheretogo

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** The official list of places: always asked for online, with the last download as the only stand-in. */
internal class OnlineCatalogViewModel(application: Application) : AndroidViewModel(application) {
    sealed class State {
        object Idle : State()
        object Loading : State()
        object Failed : State()

        /** [savedAt] is when an earlier download was made (epoch seconds), or null for the current list. */
        data class Ready(val spots: List<LocalAttraction>, val savedAt: Long? = null, val updating: Boolean = false) : State()
    }

    private val network = Executors.newSingleThreadExecutor()
    private val storage = Executors.newSingleThreadScheduledExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val savedFile = File(application.noBackupFilesDir, "attractions.zip")
    private val mutableState = MutableLiveData<State>(State.Idle)
    val state: LiveData<State> = mutableState
    private var downloading = false

    fun load() {
        val current = mutableState.value
        if (downloading || (current is State.Ready && current.savedAt == null)) return
        fresh()?.let { mutableState.value = State.Ready(it); return }
        downloading = true
        mutableState.value = if (current is State.Ready) current.copy(updating = true) else State.Loading
        // A slow server must not hold up the plan when an earlier list is at hand.
        storage.schedule({
            val saved = readSaved()?.copy(updating = true) ?: return@schedule
            main.post { if (downloading && mutableState.value == State.Loading) mutableState.value = saved }
        }, SLOW_SECONDS, TimeUnit.SECONDS)
        network.execute {
            val result = try {
                State.Ready(readOnline(savedFile))
            } catch (e: Exception) {
                Log.w("OnlineCatalog", "Online attraction download failed", e)
                readSaved() ?: State.Failed
            }
            main.post {
                downloading = false
                mutableState.value = result
            }
        }
    }

    private fun readSaved(): State.Ready? = try {
        if (!savedFile.exists()) null
        else State.Ready(OnlineAttractions.read(savedFile), savedFile.lastModified() / 1000)
    } catch (e: Exception) {
        Log.w("OnlineCatalog", "Saved attraction list unreadable", e)
        null
    }

    override fun onCleared() {
        network.shutdownNow()
        storage.shutdownNow()
    }

    private class Fetched(val spots: List<LocalAttraction>, val at: Long)

    companion object {
        private const val SLOW_SECONDS = 8L
        private const val FRESH_MILLIS = 6 * 60 * 60_000L
        @Volatile private var fetched: Fetched? = null

        private fun fresh() = fetched?.takeIf { SystemClock.elapsedRealtime() - it.at < FRESH_MILLIS }?.spots

        /** Called only on the worker. Concurrent screens share a single successful download. */
        @Synchronized private fun readOnline(saved: File): List<LocalAttraction> =
            fresh() ?: OnlineAttractions.download(saved).also { fetched = Fetched(it, SystemClock.elapsedRealtime()) }

        /** Screen tests plan with a fixed list instead of the live one; null forgets the list again. */
        @VisibleForTesting fun use(spots: List<LocalAttraction>?) {
            fetched = spots?.let { Fetched(it, SystemClock.elapsedRealtime()) }
        }
    }
}
