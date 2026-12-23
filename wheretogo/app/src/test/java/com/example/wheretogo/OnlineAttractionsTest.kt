package com.example.wheretogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineAttractionsTest {
    private fun row(id: String, name: String, city: String, code: String, lat: Any, lon: Any,
                    classes: String = "[7]", status: Int = 1) = """
        {"AttractionID":"$id","AttractionName":"$name","Description":"-景點簡介-\t海邊步道",
         "PositionLat":$lat,"PositionLon":$lon,"AttractionClasses":$classes,"ServiceStatus":$status,
         "PostalAddress":{"City":"$city","CityCode":"$code","Town":"石門區","StreetAddress":"中央路"},
         "UpdateTime":"2026-12-01T10:00:00+08:00"}"""

    @Test fun keepsOpenNorthernSpotsWithTagsAndCorrectCoordinates() {
        val json = """{"UpdateTime":"2026-12-02","Attractions":[
            ${row("Attraction_A_1", "北海岸景點", "新北市", "65000", 25.29, 121.53)},
            ${row("Attraction_A_2", "南邊景點", "新北市", "65000", "25.25", "121.47", "[1]")},
            ${row("Attraction_A_3", "高雄景點", "高雄市", "64000", 22.6, 120.3)},
            ${row("Attraction_A_4", "停業景點", "臺北市", "63000", 25.05, 121.5, status = 2)},
            ${row("Attraction_A_8", "溫泉博物館(暫不開放)", "臺北市", "63000", 25.13, 121.5)},
            ${row("Attraction_A_9", "大霸尖山", "新竹縣", "10004", 24.46, 121.25)},
            ${row("Attraction_A_6", "三貂角燈塔", "新北市", "65000", 25.0075, 122.0019)},
            ${row("Attraction_A_5", "座標錯誤", "基隆市", "10017", 23.0, 121.7)}
        ]}"""
        val data = OnlineAttractions.parse(json.reader())

        assertEquals(listOf("北海岸景點", "南邊景點"), data.map { it.location.name })
        assertEquals(Departure("北海岸景點", 25.29, 121.53), data.first().location)
        assertTrue(PlacePreference.NATURE in data.first().preferences)
        assertTrue(PlacePreference.HISTORY in data[1].preferences)
        assertEquals("新北市石門區中央路", data.first().address)
    }

    @Test fun onlyAReadableDownloadReplacesTheSavedOne() {
        fun archive(content: String) = java.io.ByteArrayOutputStream().also { out ->
            java.util.zip.ZipOutputStream(out).use {
                it.putNextEntry(java.util.zip.ZipEntry("AttractionList.json"))
                it.write(content.toByteArray())
            }
        }.toByteArray()
        val folder = java.nio.file.Files.createTempDirectory("attractions").toFile()
        try {
            val saved = java.io.File(folder, "attractions.zip")
            val good = archive("""{"Attractions":[${row("Attraction_A_1", "北海岸景點", "新北市", "65000", 25.29, 121.53)}]}""")
            val first = OnlineAttractions.store(good.inputStream(), saved)
            assertEquals(first, OnlineAttractions.read(saved))
            for (broken in listOf(good.copyOf(good.size / 2), archive("""{"Attractions":[]}"""), "<html>".toByteArray())) {
                assertTrue(runCatching { OnlineAttractions.store(broken.inputStream(), saved) }.isFailure)
                assertEquals(first, OnlineAttractions.read(saved))
            }
            assertEquals(listOf("attractions.zip"), folder.list()?.toList())
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test fun aPointInTheSeaIsMovedToTheShore() {
        val row = row("Attraction_A_7", "外木山湖海灣", "基隆市", "10017", 25.1725, 121.7089)
        assertEquals(Departure("外木山湖海灣", 25.1706, 121.7085),
            OnlineAttractions.parse("""{"Attractions":[$row]}""".reader()).single().location)
    }

    @Test fun officialDepartureSearchMatchesAddressAndPrioritizesExactName() {
        val related = SampleSpots.attractions.first().copy(id = "ntpc:related",
            location = Departure("三芝遊客中心公車站", 25.24, 121.5), address = "新北市三芝區")
        val exact = related.copy(id = "ntpc:exact", location = related.location.copy(name = "三芝遊客中心"))
        assertEquals(listOf(exact, related), OnlineAttractions.departures(listOf(related, exact), "三芝遊客中心"))
        assertEquals(setOf(exact, related), OnlineAttractions.departures(listOf(related, exact), "三芝區").toSet())
    }

    @Test fun departureSearchTreatsBothWaysOfWritingTaiAlike() {
        val museum = SampleSpots.attractions.first().copy(id = "ntpc:museum",
            location = Departure("臺北市立美術館", 25.07, 121.52), address = "臺北市中山區中山北路")
        val park = museum.copy(id = "ntpc:park", location = Departure("二二八公園", 25.04, 121.51), address = "臺北市中正區")
        assertEquals(setOf(museum, park), OnlineAttractions.departures(listOf(park, museum), "台北").toSet())
        assertEquals(listOf(museum), OnlineAttractions.departures(listOf(park, museum), " 台北市立美術館 "))
    }

    @Test fun placeSearchReadsNominatimRows() {
        val places = PlaceSearch.parse("""[
            {"lat":"25.0478","lon":"121.5170","name":"臺北車站","display_name":"臺北車站, 黎明里, 中正區, 臺北市, 100, 臺灣"},
            {"lat":"bad","lon":"121.5","name":"壞資料","display_name":"壞資料"}
        ]""".reader())
        assertEquals(1, places.size)
        assertEquals(Departure("臺北車站", 25.0478, 121.5170), places.single().location)
        assertEquals("臺北市中正區黎明里", places.single().address)
    }
}
