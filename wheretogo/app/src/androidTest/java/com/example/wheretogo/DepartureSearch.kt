package com.example.wheretogo

import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** In the sample list, so the typed search finds it whatever the live services say. */
internal val TEST_DEPARTURE = SampleSpots.departure.location.name

internal fun useSampleSpots() = OnlineCatalogViewModel.use(SampleSpots.attractions + SampleSpots.departure)

internal fun PlanningActivity.departureNames(): List<String> =
    findViewById<LinearLayout>(R.id.departure_results).let { list ->
        (0 until list.childCount).map { list.getChildAt(it).findViewById<TextView>(R.id.place_name).text.toString() }
    }

/** Picks the departure the way a user does: open the search, type, search and tap the result. */
internal fun ActivityScenario<PlanningActivity>.chooseDeparture(name: String = TEST_DEPARTURE) {
    onActivity {
        assertTrue(it.findViewById<View>(R.id.departure_choice).performClick())
        it.findViewById<TextInputEditText>(R.id.departure_query).setText(name)
        assertTrue(it.findViewById<View>(R.id.departure_search).performClick())
    }
    val deadline = SystemClock.uptimeMillis() + 20_000
    var chosen = false
    do {
        onActivity {
            val row = it.departureNames().indexOf(name)
            if (row >= 0) {
                assertTrue(it.findViewById<LinearLayout>(R.id.departure_results).getChildAt(row).performClick())
                assertEquals(name, it.findViewById<MaterialAutoCompleteTextView>(R.id.departure_choice).text.toString())
                assertEquals(View.GONE, it.findViewById<View>(R.id.departure_search_panel).visibility)
                chosen = true
            }
        }
        if (!chosen) SystemClock.sleep(50)
    } while (!chosen && SystemClock.uptimeMillis() < deadline)
    assertTrue("$name was not listed within 20 seconds", chosen)
}
