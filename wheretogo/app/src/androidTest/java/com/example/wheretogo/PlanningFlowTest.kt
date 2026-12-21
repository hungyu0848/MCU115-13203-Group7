package com.example.wheretogo

import android.app.Activity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.onData
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.chip.Chip
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.hamcrest.Matchers.equalTo

/** Run with an existing QA session; does not create accounts, log out, or clear data. */
@RunWith(AndroidJUnit4::class)
class PlanningFlowTest {
    @Before fun requireExistingSession() {
        QaSessionGuard.requireExisting()
    }

    @Test fun actualDepartureDropdownSelectionReachesRecommendations() {
        ActivityScenario.launch(PlanningActivity::class.java).use { scenario ->
            awaitFocusedActivity(PlanningActivity::class.java)
            onView(withId(R.id.departure_choice)).perform(click())
            onData(equalTo(PlanningCatalog.departures.first().name)).inRoot(isPlatformPopup()).perform(click())
            scenario.onActivity { activity ->
                activity.findViewById<View>(R.id.conditions_next).performClick()
                assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.spots_panel).visibility)
                assertTrue(activity.findViewById<TextView>(R.id.conditions_summary).text
                    .startsWith(PlanningCatalog.departures.first().name))
            }
        }
    }

    @Test fun missingDepartureAndInvalidCustomBudgetStayOnConditions() {
        ActivityScenario.launch(PlanningActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.findViewById<View>(R.id.conditions_next).performClick()
                assertEquals(activity.getString(R.string.departure_error),
                    activity.findViewById<TextInputLayout>(R.id.departure_layout).error.toString())
                val departure = activity.findViewById<MaterialAutoCompleteTextView>(R.id.departure_choice)
                departure.setText(PlanningCatalog.departures[0].name, false)
                requireNotNull(departure.onItemClickListener).onItemClick(null, null, 0, 0)
                activity.findViewById<Chip>(R.id.budget_custom).performClick()
                activity.findViewById<TextInputEditText>(R.id.custom_budget).setText("")
                activity.findViewById<View>(R.id.conditions_next).performClick()
                assertEquals(activity.getString(R.string.budget_error),
                    activity.findViewById<TextInputLayout>(R.id.custom_budget_layout).error.toString())
                assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.conditions_panel).visibility)
                activity.findViewById<TextInputEditText>(R.id.custom_budget).setText("0")
                activity.findViewById<View>(R.id.conditions_next).performClick()
                assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.spots_panel).visibility)
            }
        }
    }

    @Test fun rotationAndSearchRetainSelectionAndReturningKeepsConditions() {
        ActivityScenario.launch(PlanningActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val departure = activity.findViewById<MaterialAutoCompleteTextView>(R.id.departure_choice)
                departure.setText(PlanningCatalog.departures[0].name, false)
                requireNotNull(departure.onItemClickListener).onItemClick(null, null, 0, 0)
                activity.findViewById<RadioGroup>(R.id.time_choices).check(R.id.time_day)
                activity.findViewById<Chip>(R.id.budget_custom).performClick()
                activity.findViewById<TextInputEditText>(R.id.custom_budget).setText("750")
                activity.findViewById<Chip>(R.id.pref_photo).isChecked = true
                activity.findViewById<View>(R.id.conditions_next).performClick()
                val list = activity.findViewById<LinearLayout>(R.id.spot_list)
                assertTrue(list.childCount >= 2)
                list.getChildAt(0).findViewById<MaterialCheckBox>(R.id.spot_checked).isChecked = true
            }
            scenario.recreate()
            scenario.onActivity { activity ->
                assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.spots_panel).visibility)
                assertEquals(activity.getString(R.string.selected_count, 1),
                    activity.findViewById<TextView>(R.id.selected_count).text.toString())
                assertTrue(activity.findViewById<LinearLayout>(R.id.spot_list).getChildAt(0)
                    .findViewById<MaterialCheckBox>(R.id.spot_checked).isChecked)
                activity.findViewById<TextInputEditText>(R.id.spot_query).setText("不存在")
                activity.findViewById<View>(R.id.spot_search).performClick()
                assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.spots_empty).visibility)
                activity.findViewById<View>(R.id.planning_back).performClick()
                assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.conditions_panel).visibility)
                assertEquals("750", activity.findViewById<TextInputEditText>(R.id.custom_budget).text.toString())
                assertTrue(activity.findViewById<Chip>(R.id.pref_photo).isChecked)
                assertEquals(R.id.time_day, activity.findViewById<RadioGroup>(R.id.time_choices).checkedRadioButtonId)
            }
        }
    }

    @Test fun chineseImeSearchAndSpotDisclosure() {
        ActivityScenario.launch(PlanningActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.findViewById<View>(R.id.departure_search_toggle).performClick()
                val keyword = PlanningCatalog.attractions.first().location.name
                val departureQuery = activity.findViewById<TextInputEditText>(R.id.departure_query)
                assertTrue(departureQuery.imeHintLocales?.toLanguageTags()?.contains("zh-TW") == true)
                val departureInput = requireNotNull(departureQuery.onCreateInputConnection(EditorInfo()))
                assertTrue(departureInput.setComposingText(keyword.take(2), 1))
                assertTrue(departureInput.commitText(keyword, 1))
                assertEquals(keyword, departureQuery.text.toString())
                activity.findViewById<View>(R.id.departure_search_toggle).performClick()

                val departure = activity.findViewById<MaterialAutoCompleteTextView>(R.id.departure_choice)
                departure.setText(PlanningCatalog.departures[0].name, false)
                requireNotNull(departure.onItemClickListener).onItemClick(null, null, 0, 0)
                activity.findViewById<View>(R.id.conditions_next).performClick()
                val spotQuery = activity.findViewById<TextInputEditText>(R.id.spot_query)
                assertTrue(spotQuery.requestFocus())
                val info = EditorInfo()
                val spotInput = requireNotNull(spotQuery.onCreateInputConnection(info))
                assertTrue(info.hintLocales?.toLanguageTags()?.contains("zh-TW") == true)
                assertEquals(EditorInfo.IME_ACTION_SEARCH, info.imeOptions and EditorInfo.IME_MASK_ACTION)
                assertTrue(spotInput.setComposingText(keyword.take(2), 1))
                assertTrue(spotInput.commitText(keyword, 1))
                assertEquals(keyword, spotQuery.text.toString())
                assertTrue(spotInput.performEditorAction(EditorInfo.IME_ACTION_SEARCH))

                val list = activity.findViewById<LinearLayout>(R.id.spot_list)
                val row = (0 until list.childCount).map(list::getChildAt)
                    .first { it.findViewById<MaterialCheckBox>(R.id.spot_checked).text.toString() == keyword }
                val extra = row.findViewById<View>(R.id.spot_extra)
                val more = row.findViewById<View>(R.id.spot_more)
                assertEquals(View.GONE, extra.visibility)
                assertTrue(more.performClick())
                assertEquals(View.VISIBLE, extra.visibility)
                assertTrue(row.findViewById<View>(R.id.spot_source).isShown)
                assertTrue(more.performClick())
                assertEquals(View.GONE, extra.visibility)
                row.findViewById<MaterialCheckBox>(R.id.spot_checked).isChecked = true
                assertTrue(activity.findViewById<View>(R.id.arrange_route).isEnabled)
            }
        }
    }

    @Test fun homepageOpensPlanningAndBackReturnsHome() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val deadline = android.os.SystemClock.uptimeMillis() + 10_000
            var ready = false
            do {
                scenario.onActivity { ready = it.findViewById<View>(R.id.start_planning) != null }
                if (!ready) android.os.SystemClock.sleep(50)
            } while (!ready && android.os.SystemClock.uptimeMillis() < deadline)
            assertTrue("Existing session did not load", ready)
            awaitFocusedActivity(MainActivity::class.java)
            scenario.onActivity { it.findViewById<View>(R.id.start_planning).performClick() }
            awaitFocusedActivity(PlanningActivity::class.java)
            onView(withId(R.id.departure_choice)).check(matches(isDisplayed()))
            pressBack()
            awaitFocusedActivity(MainActivity::class.java)
            onView(withId(R.id.start_planning)).check(matches(isDisplayed()))
        }
    }

    private fun awaitFocusedActivity(type: Class<out Activity>) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val deadline = android.os.SystemClock.uptimeMillis() + 20_000
        var focused = false
        do {
            instrumentation.runOnMainSync {
                focused = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .any { type.isInstance(it) && it.hasWindowFocus() }
            }
            if (!focused) android.os.SystemClock.sleep(50)
        } while (!focused && android.os.SystemClock.uptimeMillis() < deadline)
        assertTrue("${type.simpleName} did not gain window focus within 20 seconds", focused)
    }
}
