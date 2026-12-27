package com.example.wheretogo

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.core.widget.NestedScrollView
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.textfield.TextInputEditText
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class RouteFlowTest {
    @Before fun requireExistingQaSession() {
        QaSessionGuard.requireExisting()
        useSampleSpots()
    }

    private fun openSpots(activity: PlanningActivity) {
        activity.findViewById<View>(R.id.conditions_next).performClick()
    }

    private fun chooseStop(activity: PlanningActivity, spot: LocalAttraction) {
        activity.findViewById<TextInputEditText>(R.id.spot_query).setText(spot.location.name)
        activity.findViewById<View>(R.id.spot_search).performClick()
        val list = activity.findViewById<LinearLayout>(R.id.spot_list)
        val card = (0 until list.childCount).map(list::getChildAt).single { it.tag == spot.id }
        card.findViewById<MaterialCheckBox>(R.id.spot_checked).isChecked = true
    }

    private fun rows(activity: PlanningActivity) = activity.findViewById<LinearLayout>(R.id.route_stop_list)

    private fun stopTitle(activity: PlanningActivity, row: Int) =
        rows(activity).getChildAt(row).findViewById<TextView>(R.id.route_stop_title).text.toString()

    private fun openStopMenu(scenario: ActivityScenario<PlanningActivity>, row: Int) {
        scenario.onActivity { activity ->
            val anchor = rows(activity).getChildAt(row).findViewById<View>(R.id.route_stop_actions)
            val scroll = activity.findViewById<NestedScrollView>(R.id.planning_root)
            val bounds = Rect(0, 0, anchor.width, anchor.height)
            scroll.offsetDescendantRectToMyCoords(anchor, bounds)
            scroll.scrollTo(0, (bounds.top - anchor.height).coerceAtLeast(0))
            assertTrue(anchor.performClick())
        }
    }

    @Test fun combinedTimeWarnsWithoutDroppingSelectionsThenDayTripSurvivesRecreation() {
        ActivityScenario.launch(PlanningActivity::class.java).use { scenario ->
            scenario.chooseDeparture()
            scenario.onActivity { activity ->
                activity.findViewById<RadioGroup>(R.id.time_choices).check(R.id.time_two)
                openSpots(activity)
                assertFalse(activity.findViewById<View>(R.id.arrange_route).isEnabled)
                SampleSpots.attractions.forEach { chooseStop(activity, it) }
                activity.findViewById<View>(R.id.arrange_route).performClick()
                assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.route_panel).visibility)
                assertTrue(activity.findViewById<TextView>(R.id.route_limit_warning).text.contains("超出可用時間"))
                assertTrue(activity.findViewById<View>(R.id.route_details).isShown)
                activity.findViewById<View>(R.id.planning_back).performClick()
                assertEquals(activity.getString(R.string.selected_count, 3),
                    activity.findViewById<TextView>(R.id.selected_count).text.toString())
                activity.findViewById<View>(R.id.planning_back).performClick()
                activity.findViewById<RadioGroup>(R.id.time_choices).check(R.id.time_day)
                activity.findViewById<View>(R.id.conditions_next).performClick()
                activity.findViewById<View>(R.id.arrange_route).performClick()
                assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.route_panel).visibility)
                assertEquals(4, rows(activity).childCount)
                assertFalse(activity.findViewById<TextView>(R.id.route_limit_warning).text.contains("超出可用時間"))
                assertTrue(activity.findViewById<View>(R.id.route_add_stops).isShown)
                assertTrue(activity.findViewById<View>(R.id.route_edit_conditions).isShown)
                assertTrue(activity.findViewById<View>(R.id.weather_load).isEnabled)
                assertEquals("", activity.findViewById<TextView>(R.id.weather_status).text.toString())
                activity.findViewById<View>(R.id.route_details).performClick()
                assertTrue(activity.findViewById<View>(R.id.route_navigation).isShown)
                assertTrue(activity.findViewById<View>(R.id.save_trip).isShown)
                assertTrue(activity.findViewById<View>(R.id.save_trip).isEnabled)
                activity.findViewById<View>(R.id.planning_back).performClick()
                assertTrue(activity.findViewById<View>(R.id.route_details).isShown)
            }
            scenario.recreate()
            scenario.onActivity { activity ->
                assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.route_panel).visibility)
                assertEquals(4, rows(activity).childCount)
                assertTrue(stopTitle(activity, 1).contains(SampleSpots.attractions.first().location.name))
                activity.findViewById<View>(R.id.planning_back).performClick()
                assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.spots_panel).visibility)
                assertEquals(activity.getString(R.string.selected_count, 3),
                    activity.findViewById<TextView>(R.id.selected_count).text.toString())
            }
        }
    }

    @Test fun stopMenusKeepReorderingAndNavigationAvailableForMultipleSegments() {
        ActivityScenario.launch(PlanningActivity::class.java).use { scenario ->
            scenario.chooseDeparture()
            scenario.onActivity { activity ->
                openSpots(activity)
                SampleSpots.attractions.forEach { chooseStop(activity, it) }
                activity.findViewById<View>(R.id.arrange_route).performClick()
            }
            openStopMenu(scenario, 1)
            onView(withText(R.string.travel_open_stop_map)).inRoot(isPlatformPopup()).perform(click())
            onView(withText(R.string.v2_maps_mode)).inRoot(isDialog()).check(matches(isDisplayed()))
            onView(withText(android.R.string.cancel)).inRoot(isDialog()).perform(click())
            openStopMenu(scenario, 1)
            onView(withText(R.string.v2_down)).inRoot(isPlatformPopup()).perform(click())
            // A tapped menu row acts after a short pressed-state delay, so wait for its result.
            await(scenario) { stopTitle(it, 2).contains(SampleSpots.attractions.first().location.name) }
            scenario.onActivity {
                it.findViewById<View>(R.id.route_details).performClick()
                val navigation = it.findViewById<View>(R.id.route_navigation)
                assertTrue(navigation.isShown)
                navigation.performClick()
            }
            onView(withText(R.string.v2_all_stops)).inRoot(isDialog()).check(matches(isDisplayed()))
            onView(withText(android.R.string.cancel)).inRoot(isDialog()).perform(click())
            scenario.onActivity { it.findViewById<View>(R.id.planning_back).performClick() }
            for ((index, row) in listOf(1, 3).withIndex()) {
                openStopMenu(scenario, row)
                onView(withText(R.string.v2_rest_here)).inRoot(isPlatformPopup()).perform(click())
                await(scenario) { rows(it).childCount == 5 + index }
            }
            var firstSegment = ""
            var secondSegment = ""
            scenario.onActivity {
                assertEquals(6, rows(it).childCount)
                firstSegment = it.getString(R.string.v2_map_segment, 1)
                secondSegment = it.getString(R.string.v2_map_segment, 2)
                it.findViewById<View>(R.id.route_details).performClick()
                val navigation = it.findViewById<View>(R.id.route_navigation)
                assertTrue(navigation.isShown)
                navigation.performClick()
            }
            onView(withText(firstSegment)).inRoot(isDialog()).check(matches(isDisplayed()))
            onView(withText(secondSegment)).inRoot(isDialog()).perform(click())
            onView(withText(R.string.v2_maps_mode)).inRoot(isDialog()).check(matches(isDisplayed()))
            onView(withText(android.R.string.cancel)).inRoot(isDialog()).perform(click())
        }
    }

    @Test fun failedAutomaticMapLoadKeepsItineraryAndCanRetry() {
        ActivityScenario.launch(PlanningActivity::class.java).use { scenario ->
            val requests = AtomicInteger()
            val firstTile = java.util.concurrent.atomic.AtomicReference<MapTile>()
            scenario.chooseDeparture()
            scenario.onActivity { activity ->
                openSpots(activity)
                // Without a road answer the map keeps its straight lines, and tile counts stay predictable.
                activity.findViewById<RouteMapView>(R.id.route_map).roadLoader = { throw IOException("No road route") }
                activity.findViewById<RouteMapView>(R.id.route_map).tileLoader = { tile ->
                    if (requests.incrementAndGet() > 1) throw IOException("Test network failure")
                    firstTile.set(tile)
                    Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
                }
                chooseStop(activity, SampleSpots.attractions.first())
                activity.findViewById<View>(R.id.arrange_route).performClick()
            }
            await(scenario) { it.findViewById<RouteMapView>(R.id.route_map).loadState == MapLoadState.FAILED }
            scenario.onActivity { activity ->
                assertEquals(2, requests.get())
                assertEquals(2, rows(activity).childCount)
                assertTrue(activity.findViewById<View>(R.id.load_route_map).isEnabled)
                activity.findViewById<RouteMapView>(R.id.route_map).tileLoader = { tile ->
                    assertNotEquals(firstTile.get(), tile)
                    requests.incrementAndGet()
                    Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
                }
                activity.findViewById<View>(R.id.load_route_map).performClick()
            }
            await(scenario) { it.findViewById<RouteMapView>(R.id.route_map).loadState == MapLoadState.READY }
            scenario.onActivity { activity ->
                assertFalse(activity.findViewById<View>(R.id.load_route_map).isShown)
                val completed = requests.get()
                activity.findViewById<RouteMapView>(R.id.route_map).loadVisibleTiles()
                assertEquals(completed, requests.get())
            }
        }
    }

    private fun await(scenario: ActivityScenario<PlanningActivity>, predicate: (PlanningActivity) -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 10_000
        var ready = false
        do {
            scenario.onActivity { ready = predicate(it) }
            if (!ready) SystemClock.sleep(50)
        } while (!ready && SystemClock.uptimeMillis() < deadline)
        assertTrue("Expected route/map state within 10 seconds", ready)
    }
}
