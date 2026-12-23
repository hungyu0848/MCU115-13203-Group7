package com.example.wheretogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturedSpotsTest {
    private val cities = setOf("基隆市", "新北市", "臺北市", "桃園市", "新竹縣", "新竹市", "宜蘭縣")

    /** Fails with the line at fault when somebody edits the list with a typo in the format. */
    @Test fun everyLineOfTheListIsUsable() {
        assertTrue(FeaturedSpots.picks.size in 50..150)
        FeaturedSpots.picks.forEach { (key, pick) ->
            assertTrue(key.toString(), key.first in cities && key.second.isNotBlank() && key.second == key.second.trim())
            assertTrue(key.toString(), pick.minutes in 10..480 && (pick.priceTwd ?: 0) >= 0)
        }
        FeaturedSpots.prices.forEach { (key, price) ->
            assertTrue(key.toString(), key.first in cities && key.second == key.second.trim() && price.first >= 0)
        }
        assertEquals(cities, FeaturedSpots.picks.keys.map { it.first }.toSet())
    }

    private fun spot(name: String, city: String, estimated: Boolean = true, price: Int? = null, factory: Boolean = false) =
        LocalAttraction("t:$name", Departure(name, 25.0, 121.3), city, PlacePreference.entries.toSet(), 35, price ?: 0,
            "https://example.org", price != null, AttractionDetails(city, "", "", "", "", emptyList(), estimated), factory)

    @Test fun missingPriceAndEstimatedStayAreFilledInButOfficialValuesStay() {
        val filled = spot("野柳地質公園", "新北市").completed()
        assertEquals(listOf(90, 120, true, "全票 120 元"),
            listOf(filled.visitMinutes, filled.admissionTwd, filled.feeKnown, filled.details?.feeNote))
        val official = spot("野柳地質公園", "新北市", estimated = false, price = 60).completed()
        assertEquals(listOf(35, 60), listOf(official.visitMinutes, official.admissionTwd))
        val elsewhere = spot("野柳地質公園", "臺北市").completed()
        assertFalse(elsewhere.feeKnown || elsewhere.isFeatured)
    }

    @Test fun freeAndUnknownPricesAreNotTheSameThing() {
        val street = spot("九份老街", "新北市").completed()
        assertEquals(listOf(true, false, 0), listOf(street.feeKnown, street.isPaid, street.admissionTwd))
        val tower = spot("台北101", "臺北市").completed()
        assertEquals(listOf(true, 600, false), listOf(tower.feeKnown, tower.admissionTwd, tower.isFeatured))
        assertFalse(spot("沒有查到票價的地方", "新北市").completed().feeKnown)
    }

    @Test fun ordinaryPlacesStayAsLongAsTheirKindUsuallyTakes() {
        assertEquals(80, spot("某某步道", "新北市").completed().visitMinutes)
        assertEquals(30, spot("某某宮", "新北市").completed().visitMinutes)
        assertEquals(60, spot("某某老街", "新北市").completed().visitMinutes)
    }

    @Test fun factoriesAreNoSceneryWhateverTheirNameSays() {
        val plain = spot("義美生產‧生態‧生活廠區", "桃園市", factory = SpotKind.isFactory(setOf(14))).completed()
        assertEquals(SpotKind.FACTORY, plain.kind)
        assertEquals(setOf(PlacePreference.HISTORY, PlacePreference.FOOD), plain.preferences)
        assertFalse(SpotKind.isFactory(setOf(1, 3, 14, 25)))
        assertFalse(SpotKind.isFactory(setOf(12, 18)))
    }
}
