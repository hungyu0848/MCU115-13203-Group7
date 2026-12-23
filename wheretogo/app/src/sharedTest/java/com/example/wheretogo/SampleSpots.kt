package com.example.wheretogo

/** A few real places for the tests, so none of them depends on the live list. */
internal object SampleSpots {
    val attractions = listOf(
        LocalAttraction("qianshui", Departure("淺水灣海濱公園", 25.25147, 121.46991),
            "新北市三芝區後厝里北勢子淡金公路",
            setOf(PlacePreference.NATURE, PlacePreference.PHOTOGRAPHY, PlacePreference.OUTDOORS),
            60, 0, "https://newtaipei.travel/zh-tw/attractions/detail/109631", feeKnown = false,
            details = AttractionDetails("新北市", "三芝的海濱公園，有弧形沙灘與岩岸。", "2022-10-20",
                "OUTDOOR", "", emptyList(), true)),
        LocalAttraction("baisha", Departure("白沙灣自然中心", 25.27841, 121.521283),
            "新北市石門區德茂里下員坑33-6號",
            setOf(PlacePreference.NATURE, PlacePreference.OUTDOORS),
            60, 0, "https://newtaipei.travel/zh-tw/attractions/detail/403570",
            details = AttractionDetails("新北市", "北海岸地質與海岸生態的環境教育場域。", "2023-05-18",
                "UNKNOWN", "週一至週五 09:00–17:00，週末公休。課程與參訪須預約詢問。",
                listOf(OpeningWindow(31, 540, 1020)), true)),
        LocalAttraction("fugui", Departure("富貴角", 25.29828, 121.53763),
            "新北市石門區富貴角",
            setOf(PlacePreference.NATURE, PlacePreference.PHOTOGRAPHY, PlacePreference.OUTDOORS),
            60, 0, "https://newtaipei.travel/zh-tw/attractions/detail/109642",
            details = AttractionDetails("新北市", "石門海岬的濱海步道、燈塔與風稜石地形。", "2024-09-24",
                "OUTDOOR", "戶外全年開放，燈塔時段請查官方資訊。", emptyList(), true))
    )

    val departures = listOf(Departure("淡水捷運站", 25.167583, 121.446000)) + attractions.map { it.location }

    /** A departure for the screen tests, far enough from the places above. */
    val departure = LocalAttraction("sample:departure", Departure("紅樹林生態教育館", 25.154698, 121.458697), "新北市淡水區中正東路二段68號",
        emptySet(), 45, 0, "https://example.org")
}
