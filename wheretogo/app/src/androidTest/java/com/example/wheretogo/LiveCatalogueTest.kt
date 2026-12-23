package com.example.wheretogo

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

/** Needs a connection; skipped when the official server cannot be reached. */
@RunWith(AndroidJUnit4::class)
class LiveCatalogueTest {
    @Test fun officialListStillHoldsEveryRecommendedAndPricedPlace() {
        val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "live-check.zip")
        try {
            val started = SystemClock.elapsedRealtime()
            val spots = try { OnlineAttractions.download(file) } catch (e: IOException) {
                assumeTrue("Official list not reachable: $e", false)
                return
            }
            val downloaded = SystemClock.elapsedRealtime()
            assertEquals(spots, OnlineAttractions.read(file))
            Log.i("LiveCatalogueTest", "${spots.size} places, ${file.length() / 1024} KB, ${downloaded - started} ms online, " +
                "${SystemClock.elapsedRealtime() - downloaded} ms saved, ${spots.count { it.feeKnown }} with a price")
            val names = spots.mapTo(HashSet()) { it.city to it.location.name }
            assertEquals(emptyList<Any>(), (FeaturedSpots.picks.keys + FeaturedSpots.prices.keys).filterNot { it in names })
            assertTrue(names.none { "三貂角燈塔" in it.second })
            // The outing shown in class: Saturday 13:00 from Taoyuan, half a day, NT$500.
            val outing = TripConditions(Departure("桃園市", 24.9929, 121.3010), AvailableTime.HALF_DAY, 500,
                departureEpochSeconds = TripClock.parse("2026-12-26 13:00"))
            val route = requireNotNull(RoutePlanner.automatic(outing, spots))
            Log.i("LiveCatalogueTest", route.stops.zip(route.arrivals()).joinToString { (stop, arrival) ->
                "${TripClock.format(arrival)} ${stop.location.name} NT$${if (stop.feeKnown) stop.admissionTwd else "?"}" } +
                ", back ${route.backAt()?.let(TripClock::format)}")
            assertTrue(route.stops.size >= 2 && route.totalMinutes <= 240 && route.admissionTwd <= 500)
        } finally {
            file.delete()
        }
    }
}
