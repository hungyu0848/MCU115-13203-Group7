package com.example.wheretogo.auth

import android.os.SystemClock
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.wheretogo.MainActivity
import com.example.wheretogo.R
import com.example.wheretogo.SavedTripViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the real submit listener without changing account data or saved sessions. */
@RunWith(AndroidJUnit4::class)
class AuthFormClickTest {
    @Test fun loginSubmitReadsSiblingInputsWithoutCrashing() = checkEmptySubmission(false)

    @Test fun registrationSubmitReadsSiblingInputsWithoutCrashing() = checkEmptySubmission(true)

    private fun checkEmptySubmission(register: Boolean) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue("Keep the existing signed-in session; run this test while signed out",
            SavedTripViewModel.activeAccountId(context) <= 0)
        ActivityScenario.launch<MainActivity>(MainActivity.signInIntent(context)).use { scenario ->
            val deadline = SystemClock.uptimeMillis() + 10_000
            var ready = false
            do {
                scenario.onActivity {
                    ready = it.findViewById<View>(R.id.progress)?.visibility == View.GONE
                }
                if (!ready) SystemClock.sleep(50)
            } while (!ready && SystemClock.uptimeMillis() < deadline)
            assertTrue("Initial account lookup did not finish within 10 seconds", ready)

            scenario.onActivity { activity ->
                if (register) activity.findViewById<View>(R.id.switch_page).performClick()
                assertEquals(activity.getString(if (register) R.string.register_title else R.string.login_title),
                    activity.findViewById<TextView>(R.id.form_title).text.toString())

                // Before the receiver fix, this click throws an NPE before validation runs.
                activity.findViewById<View>(R.id.submit).performClick()
                val message = activity.findViewById<TextView>(R.id.message)
                assertEquals(View.VISIBLE, message.visibility)
                assertEquals(activity.getString(R.string.error_account), message.text.toString())
            }
        }
    }
}
