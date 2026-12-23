package com.example.wheretogo

import org.junit.Assert.*
import org.junit.Test

class FavoriteSpotsTest {
    private class FakeDao : FavoriteSpotDao {
        val rows = linkedMapOf<Pair<Long, String>, FavoriteSpotEntity>()
        override fun put(row: FavoriteSpotEntity) { rows[row.accountId to row.spotId] = row }
        override fun delete(accountId: Long, spotId: String) { rows.remove(accountId to spotId) }
        override fun list(accountId: Long) = rows.values.filter { it.accountId == accountId }
    }

    private val spots = SampleSpots.attractions

    @Test fun keepsEveryDetailAndSeparatesAccounts() {
        val favorites = FavoriteSpots(FakeDao())
        spots.forEach { favorites.set(1, it, true) }
        favorites.set(1, spots[0], true)
        favorites.set(2, spots[1], true)
        assertEquals(spots.toSet(), favorites.list(1).toSet())
        assertEquals(spots.size, favorites.list(1).size)
        favorites.set(1, spots[1], false)
        assertFalse(spots[1] in favorites.list(1))
        assertEquals(listOf(spots[1]), favorites.list(2))
    }

    @Test fun favouritesOfTheFormerBuiltInListStayUsable() {
        val dao = FakeDao()
        dao.put(FavoriteSpotEntity(1, "tw:Attraction_1", SavedTripCodec.encodeSpot(spots[0].copy(id = "tw:Attraction_1"))))
        val favorites = FavoriteSpots(dao)
        val kept = favorites.list(1).single()
        assertEquals("ntpc:Attraction_1", kept.id)
        favorites.set(1, kept, false)
        assertEquals(emptyList<LocalAttraction>(), favorites.list(1))
    }

    @Test fun unreadableRowDoesNotHideTheOthers() {
        val dao = FakeDao()
        dao.put(FavoriteSpotEntity(1, "broken", "{}"))
        FavoriteSpots(dao).set(1, spots[0], true)
        assertEquals(listOf(spots[0]), FavoriteSpots(dao).list(1))
    }

    @Test fun listsNearestFirstWithCurrentDataAndKeepsSpotsMissingFromTheCatalogue() {
        val departure = SampleSpots.departures.first()
        val stale = spots[0].copy(visitMinutes = 5)
        val result = FavoriteSpots.arrange(listOf(spots[2], stale), listOf(spots[0]), departure, "")
        assertEquals(listOf(spots[0], spots[2]), result)
        assertEquals(listOf(spots[2]),
            FavoriteSpots.arrange(listOf(spots[2], stale), emptyList(), departure, "富貴"))
    }
}
