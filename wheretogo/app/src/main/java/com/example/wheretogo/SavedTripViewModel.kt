package com.example.wheretogo

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.wheretogo.auth.AccountDatabaseCandidateV2
import com.example.wheretogo.auth.RoomSavedTripStorage
import java.util.concurrent.Executors

internal class SavedTripViewModel(application: Application) : AndroidViewModel(application) {
    private var animatedSave = false
    data class State(
        val busy: Boolean = false,
        val saved: Boolean = false,
        val records: List<SavedTripRecord>? = null,
        val detail: SavedTripRecord? = null,
        val detailRequest: Long = 0L,
        val message: Int? = null
    )

    private val executor = Executors.newSingleThreadExecutor()
    private val database = AccountDatabaseCandidateV2.get(application)
    private val storage = RoomSavedTripStorage(database.trips())
    private val trips = SavedTrips(storage)
    private val mutableState = MutableLiveData(State())
    val state: LiveData<State> = mutableState

    fun load(accountId: Long) = run(accountId) {
        it.copy(records = trips.list(accountId))
    }

    fun loadRecent(accountId: Long) = run(accountId) {
        it.copy(records = storage.recent(accountId))
    }

    fun read(accountId: Long, tripId: Long) = run(accountId, tripId) {
        val app = getApplication<Application>()
        val snapshot = app.contentResolver.query(SavedTripProvider.tripUri(app, tripId),
            arrayOf(SavedTripProvider.SNAPSHOT), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) SavedTripCodec.decode(cursor.getString(0)) else null
        }
        if (snapshot == null) it.copy(detail = null, message = R.string.trip_missing)
        else it.copy(detail = SavedTripRecord(tripId, accountId, snapshot))
    }

    fun save(accountId: Long, route: TripRoute, method: String, title: String, tripId: Long = 0) = run(accountId) {
        if (it.saved) return@run it
        val estimate = SavedRouteEstimate(route.straightDistanceKm, route.travelMinutes,
            route.visitMinutes, route.admissionTwd, method)
        val snapshot = SavedTripSnapshot(route.conditions, route.stops, estimate, title, outboundOnly = true,
            legTravelMinutes = route.timings.map { timing -> timing.travelMinutes })
        if (tripId > 0) {
            if (!trips.update(accountId, tripId, snapshot)) return@run it.copy(message = R.string.trip_missing)
            ProjectRecords.usage(getApplication(), "update_trip")
            val updated = SavedTripRecord(tripId, accountId, snapshot)
            return@run it.copy(saved = true, detail = updated, message = R.string.trip_saved,
                records = it.records?.map { record -> if (record.id == tripId) updated else record })
        }
        trips.save(accountId, snapshot)
        ProjectRecords.usage(getApplication(), "save_trip")
        it.copy(saved = true, message = R.string.trip_saved)
    }

    fun resetSave() {
        val current = mutableState.value ?: return
        if (current.busy) return
        animatedSave = false
        mutableState.value = current.copy(saved = false, message = null)
    }

    fun takeSaveAnimation(): Boolean {
        if (animatedSave || mutableState.value?.saved != true) return false
        animatedSave = true
        return true
    }

    fun delete(accountId: Long, tripId: Long) = run(accountId) {
        val deleted = trips.delete(accountId, tripId)
        if (deleted) ProjectRecords.usage(getApplication(), "delete_trip")
        it.copy(
            records = it.records?.filterNot { trip -> trip.id == tripId },
            detail = null,
            message = if (deleted) R.string.trip_deleted else R.string.trip_missing
        )
    }

    private fun run(accountId: Long, detailRequest: Long? = null, operation: (State) -> State) {
        val current = mutableState.value ?: return
        if (current.busy) return
        val pending = current.copy(busy = true, message = null,
            detail = if (detailRequest == null) current.detail else null,
            detailRequest = detailRequest ?: current.detailRequest)
        mutableState.value = pending
        executor.execute {
            val result = try {
                if (accountId <= 0 || activeAccountId(getApplication()) != accountId ||
                    database.accounts().findById(accountId) == null) {
                    State(message = R.string.trip_session_ended)
                } else {
                    operation(pending)
                }
            } catch (_: Exception) {
                pending.copy(message = R.string.error_storage)
            }
            mutableState.postValue(result.copy(busy = false))
        }
    }

    override fun onCleared() {
        executor.shutdown()
    }

    companion object {
        fun activeAccountId(context: Context): Long =
            context.getSharedPreferences("auth_session", Context.MODE_PRIVATE)
                .getLong("account_id", -1L)
    }
}
