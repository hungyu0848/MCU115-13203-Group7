package com.example.wheretogo.auth

import com.example.wheretogo.SavedTripCodec
import com.example.wheretogo.SavedTripRecord
import com.example.wheretogo.SavedTripSnapshot
import com.example.wheretogo.SavedTripStorage

/** Blocking DAO adapter; callers must authenticate and run it off the main thread. */
class RoomSavedTripStorage(private val dao: SavedTripDao) : SavedTripStorage {
    override fun insert(accountId: Long, snapshot: SavedTripSnapshot): Long =
        dao.insert(SavedTripEntity(accountId = accountId, snapshotJson = SavedTripCodec.encode(snapshot)))

    override fun find(accountId: Long, tripId: Long): SavedTripRecord? =
        dao.find(accountId, tripId)?.toRecord()

    override fun list(accountId: Long): List<SavedTripRecord> = dao.list(accountId).map { it.toRecord() }

    fun recent(accountId: Long): List<SavedTripRecord> = dao.recent(accountId).map { it.toRecord() }

    override fun delete(accountId: Long, tripId: Long): Boolean = dao.delete(accountId, tripId) == 1

    override fun update(accountId: Long, tripId: Long, snapshot: SavedTripSnapshot): Boolean =
        dao.updateSnapshot(accountId, tripId, SavedTripCodec.encode(snapshot)) == 1

    private fun SavedTripEntity.toRecord(): SavedTripRecord =
        SavedTripRecord(id, accountId, SavedTripCodec.decode(snapshotJson))
}
