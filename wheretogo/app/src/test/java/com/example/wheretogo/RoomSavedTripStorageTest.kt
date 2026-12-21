package com.example.wheretogo

import com.example.wheretogo.auth.RoomSavedTripStorage
import com.example.wheretogo.auth.SavedTripDao
import com.example.wheretogo.auth.SavedTripEntity
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class RoomSavedTripStorageTest {
    private class FakeDao : SavedTripDao {
        private val rows = mutableMapOf<Long, SavedTripEntity>()
        private var next = 1L
        override fun insert(trip: SavedTripEntity): Long {
            val id = next++
            rows[id] = trip.copy(id = id)
            return id
        }
        override fun find(accountId: Long, tripId: Long) = rows[tripId]?.takeIf { it.accountId == accountId }
        override fun list(accountId: Long) = rows.values.filter { it.accountId == accountId }.sortedByDescending { it.id }
        override fun recent(accountId: Long) = list(accountId).take(3)
        override fun delete(accountId: Long, tripId: Long): Int {
            if (find(accountId, tripId) == null) return 0
            rows.remove(tripId)
            return 1
        }
        override fun updateSnapshot(accountId: Long, tripId: Long, payload: String): Int {
            val row = find(accountId, tripId) ?: return 0
            rows[tripId] = row.copy(snapshotJson = payload)
            return 1
        }
    }

    @Test fun adapterKeepsSnapshotAndScopesEveryOperation() {
        val dao = FakeDao()
        val trips = SavedTrips(RoomSavedTripStorage(dao))
        val point = Departure("景點", 25.0, 121.0)
        val snapshot = SavedTripSnapshot(TripConditions(point, AvailableTime.ONE_DAY, 300),
            listOf(LocalAttraction("a", point, "地址", emptySet(), 60, 0, "https://example.org")),
            SavedRouteEstimate(4.0, 20, 60, 0, "直線距離估算"))
        val id = trips.save(1, snapshot)
        assertEquals(snapshot.stops, trips.read(1, id)!!.snapshot.stops)
        assertEquals(listOf(id), RoomSavedTripStorage(dao).recent(1).map { it.id })
        assertTrue(RoomSavedTripStorage(dao).recent(2).isEmpty())
        assertEquals("直線距離估算", trips.list(1).single().snapshot.estimate.methodDescription)
        assertNull(trips.read(2, id))
        val edited = SavedTripSnapshot(snapshot.conditions, snapshot.stops, snapshot.estimate, "新名稱", true)
        assertFalse(trips.update(2, id, edited))
        assertTrue(trips.update(1, id, edited))
        assertEquals("新名稱", trips.read(1, id)?.snapshot?.title)
        assertFalse(trips.delete(2, id))
        assertTrue(trips.delete(1, id))
        assertNull(trips.read(1, id))
    }

    @Test fun corruptSnapshotDoesNotBecomeAnEmptyTrip() {
        val dao = FakeDao()
        val id = dao.insert(SavedTripEntity(accountId = 1, snapshotJson = "{}"))
        assertThrows(IOException::class.java) { RoomSavedTripStorage(dao).find(1, id) }
        assertNotNull(dao.find(1, id))
    }
}
