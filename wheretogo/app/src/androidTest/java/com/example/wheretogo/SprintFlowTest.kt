package com.example.wheretogo

import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.textfield.TextInputEditText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SprintFlowTest {
    @Test fun registrationToSavedTripAndConfirmedRemoval() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue("Run against the isolated QA package", context.packageName == "com.example.wheretogo.qa")
        assumeTrue("Keep any existing session", SavedTripViewModel.activeAccountId(context) <= 0)
        val account = "qa_" + UUID.randomUUID().toString().replace("-", "").take(10)
        val password = "Qa_" + UUID.randomUUID()
        val spot = SampleSpots.attractions.first()
        useSampleSpots()
        ActivityScenario.launch(MainActivity::class.java).use { home ->
            await(home, "guest home page") {
                it.visible(R.id.start_planning) && it.findViewById<View>(R.id.start_planning).isEnabled
            }
        }
        ActivityScenario.launch(PlanningActivity::class.java).use { planning ->
            planning.chooseDeparture()
            planning.onActivity { activity ->
                activity.findViewById<View>(R.id.conditions_next).performClick()
                activity.findViewById<TextInputEditText>(R.id.spot_query).setText(spot.location.name)
                activity.findViewById<View>(R.id.spot_search).performClick()
                val list = activity.findViewById<LinearLayout>(R.id.spot_list)
                val firstSpot = (0 until list.childCount).map(list::getChildAt).single { it.tag == spot.id }
                firstSpot.findViewById<MaterialCheckBox>(R.id.spot_checked).isChecked = true
                activity.findViewById<View>(R.id.arrange_route).performClick()
                assertTrue(activity.visible(R.id.route_panel))
            }
            planning.onActivity { activity ->
                val stops = activity.findViewById<LinearLayout>(R.id.route_stop_list)
                val actions = stops.getChildAt(1).findViewById<View>(R.id.route_stop_actions)
                val scroll = activity.findViewById<NestedScrollView>(R.id.planning_root)
                val bounds = Rect(0, 0, actions.width, actions.height)
                scroll.offsetDescendantRectToMyCoords(actions, bounds)
                scroll.scrollTo(0, (bounds.top - actions.height).coerceAtLeast(0))
                assertTrue(actions.performClick())
            }
            onView(withText(R.string.v2_rest_here)).inRoot(isPlatformPopup()).perform(click())
            // A tapped menu row acts after a short pressed-state delay, so wait for its result.
            await(planning, "rest stop added") {
                it.hasText(R.id.rest_hint, R.string.rest_included, spot.location.name)
            }
            planning.onActivity { activity ->
                activity.findViewById<View>(R.id.route_details).performClick()
                assertTrue(activity.visible(R.id.save_trip))
                assertTrue(activity.visible(R.id.route_return))
            }
            // Saving ignores the second half of a double tap on the button that opens the details.
            SystemClock.sleep(1_000)
            planning.onActivity { it.findViewById<View>(R.id.save_trip).performClick() }
            // A guest is asked to sign in; the plan stays and is saved afterwards.
            onView(withText(R.string.sign_in_or_register)).inRoot(isDialog()).perform(click())
            awaitSignIn("sign-in form") { it.visible(R.id.submit) && it.findViewById<View>(R.id.submit).isEnabled }
            onSignIn { it.findViewById<View>(R.id.switch_page).performClick() }
            onSignIn {
                it.enter(R.id.account, account)
                it.enter(R.id.password, password)
                it.enter(R.id.confirmation, password)
                it.findViewById<View>(R.id.submit).performClick()
            }
            // Signing up signs in as well and carries on with saving the trip.
            val registering = SystemClock.elapsedRealtime()
            await(planning, "registration and login", timeoutMillis = 90_000) { SavedTripViewModel.activeAccountId(it) > 0 }
            Log.i("SprintFlowTest", "registration completed in ${SystemClock.elapsedRealtime() - registering} ms")
            await(planning, "saved trip confirmation") { it.hasText(R.id.trip_save_status, R.string.trip_saved) }
            planning.onActivity { assertTrue(it.hasText(R.id.save_trip, R.string.trip_saved_button)) }
        }
        ActivityScenario.launch(MainActivity::class.java).use { home ->
            home.recreate()
            await(home, "restored session with the saved trip") { it.visible(R.id.home_recent_trips) }
            home.onActivity { assertTrue(it.findViewById<View>(R.id.nav_home).isSelected) }
        }
        val saved = Intent(context, PlanningActivity::class.java).putExtra(PlanningActivity.EXTRA_SAVED_TRIPS, true)
        ActivityScenario.launch<PlanningActivity>(saved).use { trips ->
            await(trips, "saved trip row") { it.findViewById<LinearLayout>(R.id.saved_trips_list).childCount == 1 }
            trips.onActivity { assertTrue(it.findViewById<View>(R.id.my_trips).isSelected) }
            trips.onActivity { it.findViewById<LinearLayout>(R.id.saved_trips_list).getChildAt(0).performClick() }
            await(trips, "saved details from the provider") {
                it.findViewById<TextView>(R.id.route_title).text.toString() ==
                    TripTitle.suggest(listOf(spot), AvailableTime.HALF_DAY)
            }
            trips.recreate()
            await(trips, "restored detail and rest stop") {
                it.visible(R.id.route_panel) &&
                    it.findViewById<LinearLayout>(R.id.route_stop_list).getChildAt(2)
                        ?.findViewById<TextView>(R.id.route_stop_title)?.text?.toString() ==
                        it.getString(R.string.travel_route_rest_name, spot.location.name)
            }
            trips.onActivity { it.findViewById<View>(R.id.delete_trip).performClick() }
            onView(withId(android.R.id.button2)).inRoot(isDialog()).perform(click())
            trips.onActivity {
                assertTrue(it.visible(R.id.route_panel))
                it.findViewById<View>(R.id.delete_trip).performClick()
            }
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click())
            await(trips, "confirmed deletion from the QA account") { it.hasText(R.id.saved_trips_status, R.string.trip_deleted) }
            trips.onActivity { assertEquals(0, it.findViewById<LinearLayout>(R.id.saved_trips_list).childCount) }
        }
        val profile = Intent(context, ProfileActivity::class.java)
            .putExtra(ProfileActivity.EXTRA_ACCOUNT_ID, SavedTripViewModel.activeAccountId(context))
            .putExtra(ProfileActivity.EXTRA_ACCOUNT, account)
        ActivityScenario.launch<ProfileActivity>(profile).use { screen ->
            screen.onActivity {
                assertTrue(it.findViewById<View>(R.id.open_profile).isSelected)
                it.enter(R.id.feedback_text, "Isolated QA feedback")
                it.findViewById<View>(R.id.feedback_save).performClick()
            }
            await(screen, "feedback saved by service and acknowledged by receiver") {
                it.hasText(R.id.feedback_status, R.string.feedback_saved)
            }
        }
    }

    private fun AppCompatActivity.visible(id: Int) = findViewById<View>(id)?.isShown == true

    private fun AppCompatActivity.enter(id: Int, value: String) {
        findViewById<TextInputEditText>(id).setText(value)
    }

    private fun AppCompatActivity.hasText(id: Int, text: Int, vararg args: Any) =
        findViewById<TextView>(id)?.text?.toString() == getString(text, *args)

    /** The sign-in screen that planning opened on top of itself. */
    private fun onSignIn(action: (MainActivity) -> Unit): Boolean {
        var found = false
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<MainActivity>().firstOrNull()?.let { action(it); found = true }
        }
        return found
    }

    private fun awaitSignIn(operation: String, check: (MainActivity) -> Boolean) {
        val started = SystemClock.elapsedRealtime()
        // Authentication on the QA emulator can exceed the ordinary UI timeout.
        do {
            var ready = false
            var error: String? = null
            onSignIn { activity ->
                ready = check(activity)
                val status = activity.findViewById<TextView>(R.id.message)
                if (!ready && status?.isShown == true && !status.text.isNullOrBlank()) error = status.text.toString()
            }
            if (ready) {
                Log.i("SprintFlowTest", "$operation completed in ${SystemClock.elapsedRealtime() - started} ms")
                return
            }
            error?.let { throw AssertionError("$operation returned an error: $it") }
            SystemClock.sleep(75)
        } while (SystemClock.elapsedRealtime() - started < 90_000)
        throw AssertionError("Timed out waiting for $operation")
    }

    private fun <A : AppCompatActivity> await(
        scenario: ActivityScenario<A>,
        description: String,
        timeoutMillis: Long = 25_000,
        check: (A) -> Boolean
    ) {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        do {
            var ready = false
            scenario.onActivity { ready = check(it) }
            if (ready) return
            SystemClock.sleep(75)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Timed out waiting for $description")
    }
}
