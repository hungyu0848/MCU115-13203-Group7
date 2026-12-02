package com.example.wheretogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineAttractionsTest {
    @Test fun officialRowsUseLatitudeAndLongitudeInTheCorrectOrder() {
        val data = OnlineAttractions.parse("""[
            {"Id":"north","Name":"北海岸景點","Add":"石門區","Py":"25.29","Px":121.53},
            {"Id":"south","Name":"南邊景點","Add":"三芝區","Py":25.25,"Px":"121.47"},
            {"Id":"north","Name":"重複資料","Py":"25.29","Px":"121.53"},
            {"Id":"bad","Name":"無效座標","Py":"NaN","Px":"121.53"}
        ]""".reader())

        assertEquals(2, data.size)
        assertEquals(Departure("北海岸景點", 25.29, 121.53), data.first().location)
        assertEquals(listOf("ntpc:south", "ntpc:north"), OnlineAttractions.search(data,
            " 景點 ", Departure("淡水", 25.17, 121.44)).map { it.id })
        assertEquals("ntpc:north", OnlineAttractions.search(data, "石門區",
            Departure("淡水", 25.17, 121.44)).single().id)
        assertTrue(OnlineAttractions.search(data, "", data.first().location).isEmpty())
    }

    @Test fun officialDepartureSearchMatchesAddressAndPrioritizesExactName() {
        val related = PlanningCatalog.attractions.first().copy(id = "ntpc:related",
            location = Departure("三芝遊客中心公車站", 25.24, 121.5), address = "新北市三芝區")
        val exact = related.copy(id = "ntpc:exact", location = related.location.copy(name = "三芝遊客中心"))
        assertEquals(listOf(exact, related), OnlineAttractions.departures(listOf(related, exact), "三芝遊客中心"))
        assertEquals(setOf(exact, related), OnlineAttractions.departures(listOf(related, exact), "三芝區").toSet())
    }
}
