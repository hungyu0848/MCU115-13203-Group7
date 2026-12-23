package com.example.wheretogo

import org.junit.Assert.*
import org.junit.Test

class TripTitleTest {
    private fun stops(vararg addresses: String) = addresses.mapIndexed { index, address ->
        PlanningCatalog.attractions.first().copy(id = "s$index", address = address)
    }

    @Test fun namesTheMostVisitedDistrict() {
        assertEquals("石門半日遊", TripTitle.suggest(
            stops("新北市淡水區英專路151號", "新北市石門區德茂里", "新北市石門區富貴角"), AvailableTime.HALF_DAY))
        assertEquals("新竹一日遊", TripTitle.suggest(stops("新竹市東區公園路"), AvailableTime.ONE_DAY))
        assertEquals("新北、基隆一日遊", TripTitle.suggest(stops("新北市林口區工九路", "桃園市龜山區文化一路",
            "新北市五股區成泰路", "基隆市仁愛區港西街", "基隆市七堵區大同街"), AvailableTime.ONE_DAY))
        assertNull(TripTitle.suggest(stops("", "未提供"), AvailableTime.TWO_HOURS))
    }

    @Test fun aTripThroughSeveralCountiesIsNamedAfterThem() {
        // Two of three stops share a district, which used to hide the other county.
        assertEquals("桃園、新北半日遊", TripTitle.suggest(
            stops("桃園市桃園區成功路", "桃園市桃園區公園路", "新北市板橋區西門街"), AvailableTime.HALF_DAY))
        assertEquals("新北、桃園半日遊", TripTitle.suggest(
            stops("桃園市龜山區文化一路", "新北市板橋區西門街", "新北市鶯歌區文化路"), AvailableTime.HALF_DAY))
        assertEquals("新北、桃園小旅行", TripTitle.suggest(
            stops("新北市板橋區西門街", "桃園市桃園區成功路"), AvailableTime.TWO_HOURS))
        assertEquals("新竹一日遊", TripTitle.suggest(
            stops("新竹市東區公園路", "新竹縣北埔鄉北埔街"), AvailableTime.ONE_DAY))
    }
}
