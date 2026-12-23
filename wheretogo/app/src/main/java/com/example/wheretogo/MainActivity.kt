package com.example.wheretogo

import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.content.Context
import android.content.Intent
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.TooltipCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.doOnPreDraw
import androidx.core.widget.NestedScrollView
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModelProvider
import com.example.wheretogo.auth.AccountRules
import com.example.wheretogo.auth.AuthPage
import com.example.wheretogo.auth.AuthState
import com.example.wheretogo.auth.AuthViewModel
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

class MainActivity : AppCompatActivity() {
    private lateinit var model: AuthViewModel
    private var shownPage: AuthPage? = null
    private var pendingHomeHeading: View? = null
    private val usage by lazy { PageUsage(this) }
    private val recentTrips by lazy {
        ViewModelProvider(this)[SavedTripViewModel::class.java].also { trips ->
            trips.state.observe(this) { state -> renderRecentTrips(state) }
        }
    }
    private val profileResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) model.logout()
    }

    /** Set when this screen was opened only to sign in; it closes with a result afterwards. */
    private val signInOnly by lazy { intent.getBooleanExtra(EXTRA_SIGN_IN, false) }
    private var shownAccount: String? = null
    private var afterSignIn = 0
    private val signInResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != RESULT_OK) afterSignIn = 0
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableTravelEdgeToEdge()
        model = ViewModelProvider(this)[AuthViewModel::class.java]
        afterSignIn = savedInstanceState?.getInt("after_sign_in") ?: 0
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val state = model.state.value ?: return
                if (state.busy) return
                if (state.page == AuthPage.REGISTER) model.navigate(AuthPage.LOGIN)
                else finish()
            }
        })
        model.state.observe(this) { render(it) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openRequestedProfile()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("after_sign_in", afterSignIn)
    }

    private fun render(state: AuthState) {
        if (state.account != null && model.takeRegistered()) {
            Toast.makeText(this, R.string.registration_signed_in, Toast.LENGTH_LONG).show()
        }
        if (signInOnly && state.page == AuthPage.SESSION) {
            if (state.busy) return
            if (state.account == null) model.navigate(AuthPage.LOGIN)
            else {
                setResult(RESULT_OK)
                finish()
            }
            return
        }
        if (shownPage != state.page) {
            shownPage = state.page
            pendingHomeHeading = null
            usage.show(when (state.page) {
                AuthPage.LOGIN -> "login"
                AuthPage.REGISTER -> "register"
                AuthPage.SESSION -> "home"
            })
            setContentView(if (state.page == AuthPage.SESSION) R.layout.activity_session else R.layout.activity_main)
            findViewById<View>(R.id.main).applyTravelInsets(padTop = state.page == AuthPage.SESSION)
            // The forms start with a photo behind the status bar.
            useDarkStatusIcons(state.page == AuthPage.SESSION)
            if (state.page == AuthPage.SESSION) {
                focusHomeHeading()
                findViewById<MaterialButton>(R.id.header_profile).apply {
                    TooltipCompat.setTooltipText(this, getString(R.string.profile_title))
                    setOnClickListener { openProfile() }
                }
                findViewById<View>(R.id.shortcut_trips).setOnClickListener { openTrips() }
                findViewById<View>(R.id.shortcut_weather).setOnClickListener { openWeather() }
                recentTrips.loadRecent(SavedTripViewModel.activeAccountId(this))
                findViewById<MaterialButton>(R.id.start_planning).setOnClickListener {
                    ProjectRecords.usage(this, "start_planning")
                    // A double tap must not open two plans.
                    startActivity(Intent(this, PlanningActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))
                }
                bindTravelNavigation(R.id.nav_home) { id ->
                    when (id) {
                        R.id.my_trips -> openTrips()
                        R.id.open_profile -> openProfile()
                    }
                }
            } else configureForm(state.page)
        }
        findViewById<TextView>(R.id.message).apply {
            text = state.message?.let { getString(it) }.orEmpty()
            visibility = if (state.message == null) View.GONE else View.VISIBLE
        }
        findViewById<View>(R.id.progress).visibility = if (state.busy) View.VISIBLE else View.GONE
        if (state.page == AuthPage.SESSION) {
            findViewById<View>(R.id.header_profile).isEnabled = !state.busy
            findViewById<View>(R.id.shortcut_trips).isEnabled = !state.busy
            findViewById<View>(R.id.shortcut_weather).isEnabled = !state.busy
            findViewById<View>(R.id.start_planning).isEnabled = !state.busy
            findViewById<View>(R.id.my_trips).isEnabled = !state.busy
            findViewById<View>(R.id.open_profile).isEnabled = !state.busy
            if (!state.busy && shownAccount != state.account) {
                shownAccount = state.account
                recentTrips.loadRecent(SavedTripViewModel.activeAccountId(this))
                recentTrips.state.value?.let(::renderRecentTrips)
            }
            if (!state.busy && state.account != null) when (afterSignIn.also { afterSignIn = 0 }) {
                R.id.my_trips -> openTrips()
                R.id.open_profile -> openProfile()
            }
            openRequestedProfile()
        } else {
            listOf(R.id.account, R.id.password, R.id.confirmation, R.id.submit, R.id.switch_page, R.id.skip_sign_in).forEach {
                findViewById<View>(it).isEnabled = !state.busy
            }
            findViewById<TextInputLayout>(R.id.password_layout).isEnabled = !state.busy
            findViewById<TextInputLayout>(R.id.confirmation_layout).isEnabled = !state.busy
        }
    }

    override fun onResume() {
        super.onResume()
        usage.resume()
        if (shownPage == AuthPage.SESSION) {
            recentTrips.loadRecent(SavedTripViewModel.activeAccountId(this))
            model.refresh()
        }
    }

    /** Shows the latest saved trip under the "我的行程" row; nothing when there are none. */
    private fun renderRecentTrips(state: SavedTripViewModel.State) {
        val list = findViewById<android.widget.LinearLayout>(R.id.home_recent_trips) ?: return
        val records = ownTrips(state).take(1)
        list.visibility = if (records.isEmpty()) View.GONE else View.VISIBLE
        list.showTripCards(records, !state.busy) { id -> openTrips(id) }
    }

    /** Never shows another account's trips, or any to a guest. */
    private fun ownTrips(state: SavedTripViewModel.State?): List<SavedTripRecord> {
        val active = SavedTripViewModel.activeAccountId(this)
        return state?.records.orEmpty().filter { it.accountId == active }
    }

    private fun signInFor(destination: Int) {
        afterSignIn = destination
        signInResult.launch(signInIntent(this))
    }

    override fun onPause() {
        usage.pause()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) requestHomeHeadingFocus()
    }

    private fun focusHomeHeading() {
        val heading = findViewById<View>(R.id.home_title)
        ViewCompat.setScreenReaderFocusable(heading, true)
        if (!getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled) return

        heading.isFocusableInTouchMode = true
        heading.requestFocus()
        pendingHomeHeading = heading
        requestHomeHeadingFocus()
    }

    private fun requestHomeHeadingFocus() {
        val heading = pendingHomeHeading ?: return
        if (!heading.hasWindowFocus()) return
        pendingHomeHeading = null

        heading.doOnPreDraw {
            heading.post {
                if (heading.isShown && heading.hasWindowFocus()) {
                    heading.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
                }
            }
        }
    }

    /** Opens the weather page on the latest saved trip's first stop when there is one. */
    private fun openWeather() {
        val target = ownTrips(recentTrips.state.value).firstOrNull()?.snapshot?.stops?.firstOrNull { !it.isRest }?.location
        val intent = Intent(this, WeatherActivity::class.java)
        if (target != null) intent.putExtra(WeatherActivity.EXTRA_NAME, target.name)
            .putExtra(WeatherActivity.EXTRA_LATITUDE, target.latitude)
            .putExtra(WeatherActivity.EXTRA_LONGITUDE, target.longitude)
        startActivity(intent)
    }

    private fun openTrips(tripId: Long = 0) {
        val state = model.state.value
        if (state?.busy == true) return
        if (state?.account == null) {
            signInFor(R.id.my_trips)
            return
        }
        startActivity(Intent(this, PlanningActivity::class.java)
            .putExtra(PlanningActivity.EXTRA_SAVED_TRIPS, true)
            .putExtra(PlanningActivity.EXTRA_TRIP_ID, tripId))
    }

    private fun openRequestedProfile() {
        val state = model.state.value ?: return
        if (state.page != AuthPage.SESSION || state.busy || state.account == null ||
            !intent.getBooleanExtra(EXTRA_OPEN_PROFILE, false)) return
        intent.removeExtra(EXTRA_OPEN_PROFILE)
        openProfile()
    }

    private fun openProfile() {
        if (model.state.value?.account == null) {
            signInFor(R.id.open_profile)
            return
        }
        profileResult.launch(Intent(this, ProfileActivity::class.java)
            .putExtra(ProfileActivity.EXTRA_ACCOUNT, model.state.value?.account)
            .putExtra(ProfileActivity.EXTRA_ACCOUNT_ID, SavedTripViewModel.activeAccountId(this)))
    }

    companion object {
        internal const val EXTRA_OPEN_PROFILE = "open_profile_tab"
        private const val EXTRA_SIGN_IN = "sign_in_only"

        /** Finishes with RESULT_OK once someone is signed in. */
        internal fun signInIntent(context: Context) =
            Intent(context, MainActivity::class.java).putExtra(EXTRA_SIGN_IN, true)
    }

    private fun useDarkStatusIcons(dark: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = dark
    }

    private fun configureForm(page: AuthPage) {
        val register = page == AuthPage.REGISTER
        // With the keyboard open the photo can scroll away and leave the light page behind the icons.
        val photo = resources.getDimensionPixelSize(R.dimen.travel_auth_hero_height) -
            resources.getDimensionPixelSize(R.dimen.travel_hero_fade_height)
        findViewById<NestedScrollView>(R.id.main).setOnScrollChangeListener(
            NestedScrollView.OnScrollChangeListener { _, _, scrollY, _, _ -> useDarkStatusIcons(scrollY > photo) })
        findViewById<TextView>(R.id.form_title).setText(if (register) R.string.register_title else R.string.login_title)
        findViewById<TextView>(R.id.form_subtitle).setText(if (register) R.string.register_subtitle else R.string.login_subtitle)
        findViewById<View>(R.id.confirmation_layout).visibility = if (register) View.VISIBLE else View.GONE
        findViewById<View>(R.id.confirmation_label).visibility = if (register) View.VISIBLE else View.GONE
        findViewById<TextInputLayout>(R.id.account_layout).helperText =
            if (register) getString(R.string.account_hint) else null
        findViewById<TextInputLayout>(R.id.password_layout).helperText =
            if (register) getString(R.string.password_hint) else null
        val accountField = findViewById<TextInputEditText>(R.id.account)
        val passwordField = findViewById<TextInputEditText>(R.id.password)
        val confirmationField = findViewById<TextInputEditText>(R.id.confirmation)
        val accountLayout = findViewById<TextInputLayout>(R.id.account_layout)
        val passwordLayout = findViewById<TextInputLayout>(R.id.password_layout)
        val confirmationLayout = findViewById<TextInputLayout>(R.id.confirmation_layout)
        fun validateConfirmation() {
            val secret = passwordField.text ?: return
            val repeated = confirmationField.text ?: return
            val matches = secret.length == repeated.length && secret.indices.all { secret[it] == repeated[it] }
            confirmationLayout.error = if (register && repeated.isNotEmpty() && !matches)
                getString(R.string.error_confirmation) else null
        }
        accountField.doAfterTextChanged { input ->
            val value = input.toString()
            accountLayout.error = if (value.isNotEmpty() && !AccountRules.validAccount(value))
                getString(R.string.error_account) else null
        }
        passwordField.doAfterTextChanged { input ->
            val length = input?.length ?: 0
            passwordLayout.error = if (length != 0 && length !in 8..64) getString(R.string.error_password) else null
            validateConfirmation()
        }
        confirmationField.doAfterTextChanged { validateConfirmation() }
        findViewById<MaterialButton>(R.id.submit).apply {
            setText(if (register) R.string.register else R.string.login)
            setOnClickListener {
                val account = this@MainActivity.findViewById<TextInputEditText>(R.id.account).text.toString()
                val password = this@MainActivity.findViewById<TextInputEditText>(R.id.password)
                val confirmation = this@MainActivity.findViewById<TextInputEditText>(R.id.confirmation)
                val secret = password.text?.let { text -> CharArray(text.length) { text[it] } } ?: charArrayOf()
                val repeated = confirmation.text?.let { text -> CharArray(text.length) { text[it] } } ?: charArrayOf()
                password.text?.clear()
                confirmation.text?.clear()
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                    .hideSoftInputFromWindow(windowToken, 0)
                model.submit(account, secret, repeated)
            }
        }
        findViewById<View>(R.id.skip_sign_in).setOnClickListener { finish() }
        findViewById<MaterialButton>(R.id.switch_page).apply {
            val prefix = getString(if (register) R.string.go_login_prefix else R.string.go_register_prefix)
            val action = getString(if (register) R.string.go_login_action else R.string.go_register_action)
            text = SpannableString(prefix + action).apply {
                setSpan(ForegroundColorSpan(getColor(R.color.travel_secondary_text)), 0, prefix.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            contentDescription = getString(if (register) R.string.go_login else R.string.go_register)
            setOnClickListener { model.navigate(if (register) AuthPage.LOGIN else AuthPage.REGISTER) }
        }
    }
}
