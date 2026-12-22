package com.example.wheretogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageSummaryTest {
    @Test fun addsUpWhatThePhoneRecorded() {
        val summary = UsageSummary.of(listOf(UsageTotal("arrange_route", 3, 0), UsageTotal("auto_arrange_route", 5, 0),
            UsageTotal("save_trip", 2, 0), UsageTotal("page:spots", 9, 400_000), UsageTotal("page:route", 4, 260_000)))
        assertEquals(UsageSummary(planned = 8, automatic = 5, saved = 2, favorites = 0, minutes = 11, longestPage = "spots"), summary)
    }

    @Test fun nothingRecordedYetIsAllZero() {
        val summary = UsageSummary.of(emptyList())
        assertEquals(0L, summary.minutes)
        assertNull(summary.longestPage)
    }
}
