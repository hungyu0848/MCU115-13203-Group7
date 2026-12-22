package com.example.wheretogo

import org.junit.Assert.*
import org.junit.Test

class OpeningHoursTest {
    private fun w(days: Int, from: Int, to: Int) = OpeningWindow(days, from * 60, to * 60)

    @Test fun readsCommonOfficialFormats() {
        assertEquals(listOf(w(127, 9, 17)), OpeningHours.parse("09:00~17:00"))
        assertEquals(listOf(w(127, 9, 17)), OpeningHours.parse("每日 9:00–17:00（需事先預約）"))
        assertEquals(listOf(w(127, 0, 24)), OpeningHours.parse("24 小時,開放式空間"))
        assertEquals(listOf(w(127, 0, 24)), OpeningHours.parse("營業時間:24 小時,開放式空間"))
        assertEquals(listOf(w(126, 9, 17)), OpeningHours.parse("週二～週日 09:00～17:00（每週一休館）"))
        assertEquals(listOf(w(126, 10, 17)), OpeningHours.parse("營業時間:10:00~17:00 (週一固定公休)"))
        assertEquals(listOf(OpeningWindow(127, 570, 1020)), OpeningHours.parse("周一~周日：09:30-17:00"))
        assertEquals(listOf(w(31, 9, 17), w(96, 9, 18)), OpeningHours.parse("平日09:00-17:00，假日09:00-18:00"))
    }

    @Test fun readsWeekdaysThatRunTogether() {
        val hours = "營業時間 週一：公休週二：公休週三：13：00 ~ 18：00週四：10：00 ~ 18：00週五：10：00 ~ 18：00" +
            "週六：10：00 ~ 18：00週日：10：00 ~ 18：00"
        assertEquals(listOf(w(4, 13, 18), w(8, 10, 18), w(16, 10, 18), w(32, 10, 18), w(64, 10, 18)),
            OpeningHours.parse(hours))
    }

    @Test fun leavesSeasonalClosedOrUnclearTextUnknown() {
        for (text in listOf("", "週二至週日 9:00~17:00(整修中暫停開放)", "5、6、10月09:00-17:00/7-9月09:00-18:00",
            "暫不開放,夜間點燈時間:每日 18:00-22:00", "12:00-13:00午休", "電話預約前往", "全年無休",
            "9:00-17:00(週一及民俗節日休館)", "1.主建物:10:00~18:002.光復樓餐廳:10:00~20:00")) {
            assertEquals(text, emptyList<OpeningWindow>(), OpeningHours.parse(text))
        }
    }

    /** The official system writes 01:00 to 12:59 where a place has no fixed hours. */
    @Test fun thePlaceholderHoursAreNotTakenAsClosingAtNoon() {
        assertEquals(emptyList<OpeningWindow>(), OpeningHours.parse("01:00-12:59"))
        assertEquals("", OpeningHours.withoutPlaceholder("每日 01:00 ~ 12:59"))
        assertEquals("08:00-17:00", OpeningHours.withoutPlaceholder("08:00-17:00"))
        assertTrue(OpeningHours.isPlaceholder(OpeningWindow(127, 60, 779)))
        assertFalse(OpeningHours.isPlaceholder(OpeningWindow(127, 60, 1020)))
    }

    @Test fun routeNotesAndOrderRespectOpeningHours() {
        // 2026-12-23 is a Wednesday.
        val leaving = requireNotNull(TripClock.parse("2026-12-23 09:00"))
        val origin = Departure("出發地", 25.0, 121.5)
        fun stop(id: String, offset: Double, hours: String) = LocalAttraction(id, Departure(id, 25.0 + offset, 121.5),
            "", setOf(PlacePreference.NATURE), 30, 0, "https://example.org",
            details = AttractionDetails("臺北市", "", "", "UNKNOWN", hours, emptyList(), true))
        val late = stop("late", .01, "10:00-18:00")
        val open = stop("open", .03, "08:00-18:00")
        assertEquals(TripClock.Visit.OpensLater(600), TripClock.visit(late, leaving))
        assertEquals(TripClock.Visit.Closed, TripClock.visit(stop("c", .01, "週三公休，09:00-17:00"), leaving))
        assertEquals(TripClock.Visit.ClosesEarly(560), TripClock.visit(stop("e", .01, "08:00-09:20"), leaving))
        assertNull(TripClock.visit(open, leaving))
        assertNull(TripClock.visit(stop("u", .01, "電話預約前往"), leaving))
        val conditions = TripConditions(origin, AvailableTime.HALF_DAY, 500, departureEpochSeconds = leaving)
        val route = (RoutePlanner.arrange(conditions, listOf(late, open)) as RouteResult.Ready).route
        assertEquals(listOf("open", "late"), route.stops.map { it.id })
        // Opening later in the same outing is still worth recommending; a closed day is not.
        assertEquals(setOf("open", "late"), PlanningCatalog.recommend(conditions,
            catalogue = listOf(open, late, stop("shut", .02, "週三公休，09:00-17:00"))).map { it.id }.toSet())
    }
}
