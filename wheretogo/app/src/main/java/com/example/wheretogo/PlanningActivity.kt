package com.example.wheretogo

import android.view.KeyEvent
import androidx.core.view.updateLayoutParams
import androidx.core.view.doOnLayout
import androidx.appcompat.widget.TooltipCompat
import android.view.ViewGroup
import android.text.style.StyleSpan
import android.text.style.RelativeSizeSpan
import android.text.Spanned
import android.text.SpannableString
import android.graphics.Typeface
import android.content.ActivityNotFoundException
import android.content.Intent
import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.LocaleList
import android.os.SystemClock
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.widget.doAfterTextChanged
import androidx.core.view.isVisible
import androidx.appcompat.widget.PopupMenu
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class PlanningActivity : AppCompatActivity() {
    private val usage by lazy { PageUsage(this) }
    private lateinit var savedTrips: SavedTripViewModel
    private lateinit var onlineCatalog: OnlineCatalogViewModel
    private lateinit var placeSearch: PlaceSearchViewModel
    private lateinit var favorites: FavoriteSpotsViewModel
    private lateinit var rain: RainViewModel
    private lateinit var bundled: BundledAttractions
    private val favoritesMode get() =
        findViewById<RadioGroup>(R.id.spot_mode).checkedRadioButtonId == R.id.mode_favorites
    private val localSpots get() = if (::bundled.isInitialized) bundled.spots.value ?: PlanningCatalog.attractions
        else PlanningCatalog.attractions
    private val onlineSpots get() =
        (onlineCatalog.state.value as? OnlineCatalogViewModel.State.Ready)?.spots.orEmpty()
    private val catalogue = SpotCatalogue()
    private val allSpots get() = catalogue.merge(localSpots, onlineSpots)
    private val plannedBefore = mutableSetOf<String>()
    private val waitingCards = HashMap<LinearLayout, Runnable>()
    private var restoreRouteWhenLoaded = false
    private var departureTime: Long? = System.currentTimeMillis() / 60_000 * 60
    private var explicitDepartureTime = false
    private val handler = Handler(Looper.getMainLooper())
    private var locationRequest: CancellationSignal? = null
    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) findCurrentLocation() else showLocationUnavailable()
    }
    private val searchRefresh = Runnable {
        if (showingSpots) collectConditions(false)?.let { renderSpots(it) }
        else if (departureSearchOpen && ::weatherPanel.isInitialized) {
            departureQuery = findViewById<TextInputEditText>(R.id.departure_query).text.toString().trim()
            if (departureQuery.isNotBlank()) onlineCatalog.load()
            renderDepartureSearch()
        }
    }
    private val expandedSpotIds = mutableSetOf<String>()
    private val selectedOnline = linkedMapOf<String, LocalAttraction>()
    private var onlineQuery = ""
    private var departureQuery = ""
    private var departureSearchOpen = false
    // Set when the user tried to go on without a departure, until one is chosen.
    private var departureMissing = false
    private var onlineDeparture: Departure? = null
    private var accountId = -1L
    private val isGuest get() = accountId <= 0
    private var pendingSave = false
    private var pendingFavorite: String? = null
    private val signIn = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        finishSignIn(it.resultCode == RESULT_OK)
    }
    private var savedMode = false
    private var detailId = 0L
    private var savedInDraft = false
    private var currentRoute: TripRoute? = null
    private var titleOverride = ""
    private var editingSaved = false
    private var dirty = false
    private var legacyEstimate = false
    private var draftOrder = emptyList<LocalAttraction>()
    private var detailsOpenedAt = -DOUBLE_TAP_MILLIS

    companion object {
        private const val DOUBLE_TAP_MILLIS = 700L
        const val EXTRA_SAVED_TRIPS = "show_saved_trips"
        const val EXTRA_TRIP_ID = "saved_trip_id"
        internal const val EXTRA_FROM_PROFILE = "trips_from_profile"
    }
    private lateinit var weatherPanel: WeatherPanelController
    private var departureIndex = -1
    private var showingSpots = false
    private var showingRoute = false
    private var showStepHeader = true
    private var routeDetail = false
    private var showFixedActions = true
    private var showTravelNavigation = false
    private var compactKeyboardOpen = false
    private val selectedIds = mutableSetOf<String>()
    private val preferenceIds = mapOf(
        R.id.pref_nature to PlacePreference.NATURE, R.id.pref_history to PlacePreference.HISTORY,
        R.id.pref_food to PlacePreference.FOOD, R.id.pref_photo to PlacePreference.PHOTOGRAPHY,
        R.id.pref_outdoors to PlacePreference.OUTDOORS
    )

    private val preferenceNames = mapOf(
        R.id.pref_nature to R.string.pref_nature, R.id.pref_history to R.string.pref_history,
        R.id.pref_food to R.string.pref_food, R.id.pref_photo to R.string.pref_photo,
        R.id.pref_outdoors to R.string.pref_outdoors
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val active = SavedTripViewModel.activeAccountId(this)
        // A guest's draft carries over to the account they sign in with.
        accountId = savedInstanceState?.getLong("draft_account")?.takeIf { it > 0 } ?: active
        savedMode = intent.getBooleanExtra(EXTRA_SAVED_TRIPS, false)
        if (accountId != active || (savedMode && isGuest)) {
            finish()
            return
        }
        pendingSave = savedInstanceState?.getBoolean("pending_save") == true
        pendingFavorite = savedInstanceState?.getString("pending_favorite")
        detailId = if (savedMode) {
            savedInstanceState?.getLong("saved_detail") ?: intent.getLongExtra(EXTRA_TRIP_ID, 0L)
        } else 0L
        savedInDraft = savedInstanceState?.getBoolean("draft_saved") == true
        titleOverride = savedInstanceState?.getString("v2_trip_title").orEmpty()
        editingSaved = savedInstanceState?.getBoolean("v2_editing") == true
        dirty = savedInstanceState?.getBoolean("v2_dirty") == true
        enableTravelEdgeToEdge()
        setContentView(R.layout.activity_planning)
        weatherPanel = WeatherPanelController(this)
        savedTrips = ViewModelProvider(this)[SavedTripViewModel::class.java]
        onlineCatalog = ViewModelProvider(this)[OnlineCatalogViewModel::class.java]
        placeSearch = ViewModelProvider(this)[PlaceSearchViewModel::class.java]
        favorites = ViewModelProvider(this)[FavoriteSpotsViewModel::class.java]
        rain = ViewModelProvider(this)[RainViewModel::class.java]
        if (!isGuest) favorites.load(accountId)
        // Online-first: start the New Taipei catalogue download right away; built-in data stays as the fallback.
        if (!intent.getBooleanExtra(EXTRA_SAVED_TRIPS, false)) onlineCatalog.load()
        if (!savedMode || editingSaved) bundled = ViewModelProvider(this)[BundledAttractions::class.java]
        if (savedInstanceState?.containsKey("departure_time") == true) {
            departureTime = savedInstanceState.getLong("departure_time").takeIf { it >= 0 }
        }
        explicitDepartureTime = savedInstanceState?.getBoolean("departure_explicit") == true
        if (!explicitDepartureTime && !editingSaved) departureTime = suggestedDepartureTime()
        updateDepartureTime()
        findViewById<View>(R.id.trip_datetime).setOnClickListener { pickDepartureTime() }
        findViewById<View>(R.id.current_location).setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) findCurrentLocation()
            else locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        val departureQueryField = findViewById<TextInputEditText>(R.id.departure_query)
        configurePlaceSearch(departureQueryField, R.id.departure_search)
        configurePlaceSearch(findViewById(R.id.spot_query), R.id.spot_search)
        findViewById<View>(R.id.save_trip).setOnClickListener {
            // This button takes the place of the one that opens the details, so a double tap there lands here.
            if (SystemClock.elapsedRealtime() - detailsOpenedAt < DOUBLE_TAP_MILLIS) return@setOnClickListener
            val route = currentRoute ?: return@setOnClickListener
            if (isGuest) {
                askToSignIn(R.string.sign_in_to_save) { pendingSave = true }
                return@setOnClickListener
            }
            val title = effectiveTitle()
            val id = detailId
            if (!editingSaved) savedTrips.save(accountId, route, routeEstimateMethod(route), title)
            else if (id > 0) MaterialAlertDialogBuilder(this).setMessage(R.string.v2_replace)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    savedTrips.save(accountId, route, routeEstimateMethod(route), title, id)
                }.show()
        }
        findViewById<View>(R.id.rename_trip).setOnClickListener {
            editText(R.string.v2_rename, effectiveTitle(), false, R.string.v2_name_invalid,
                { it.isNotBlank() && it.length <= 80 }) {
                titleOverride = it
                markDirty()
                findViewById<TextView>(R.id.route_title).text = it
            }
        }
        findViewById<View>(R.id.edit_trip).setOnClickListener { startSavedEdit() }
        findViewById<View>(R.id.share_trip).setOnClickListener { currentRoute?.let(::previewTripText) }
        findViewById<View>(R.id.delete_trip).setOnClickListener {
            val id = detailId
            if (savedMode && id > 0) MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_trip)
                .setMessage(getString(R.string.delete_trip_confirmation, effectiveTitle()))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete_trip) { _, _ -> savedTrips.delete(accountId, id) }
                .show()
        }
        findViewById<View>(R.id.retry_saved_trips).setOnClickListener { savedTrips.load(accountId) }
        findViewById<View>(R.id.saved_trips_start).setOnClickListener {
            startActivity(Intent(this, PlanningActivity::class.java))
            finish()
        }
        if (savedMode) bindTravelNavigation(R.id.my_trips) { id ->
            if (id == R.id.nav_home) returnToHome()
            else if (intent.getBooleanExtra(EXTRA_FROM_PROFILE, false)) finish()
            else returnToHome(openProfile = true)
        }
        findViewById<View>(R.id.planning_insets).applyTravelInsets { keyboardVisible ->
            val compact = keyboardVisible && resources.configuration.screenHeightDp < 480
            if (compact != compactKeyboardOpen) {
                compactKeyboardOpen = compact
                updateChromeVisibility()
            }
        }
        setOptionalOpen(savedInstanceState?.getBoolean("optional_open") == true)
        findViewById<ChipGroup>(R.id.budget_choices).useTwoColumns()
        findViewById<ChipGroup>(R.id.preference_choices).useTwoColumns()
        styleTimeChoices()
        findViewById<RadioGroup>(R.id.time_choices).setOnCheckedChangeListener { _, _ ->
            if (!explicitDepartureTime && !editingSaved) {
                departureTime = suggestedDepartureTime()
                updateDepartureTime()
            }
        }
        findViewById<View>(R.id.optional_toggle).setOnClickListener {
            setOptionalOpen(!findViewById<View>(R.id.optional_panel).isVisible)
        }
        // The departure is always found by typing: tapping the field opens the search box in its place.
        val openSearch = View.OnClickListener {
            setDepartureSearchOpen(true)
            // Focus once the search box is laid out, so typing goes straight into it.
            departureQueryField.post {
                if (departureQueryField.isShown && departureQueryField.requestFocus()) {
                    getSystemService(InputMethodManager::class.java)
                        ?.showSoftInput(departureQueryField, InputMethodManager.SHOW_IMPLICIT)
                }
            }
        }
        findViewById<MaterialAutoCompleteTextView>(R.id.departure_choice).apply {
            isFocusable = false
            setOnClickListener(openSearch)
        }
        findViewById<TextInputLayout>(R.id.departure_layout).setEndIconOnClickListener(openSearch)
        findViewById<View>(R.id.departure_search_toggle).setOnClickListener {
            setDepartureSearchOpen(false)
            hideKeyboard()
        }
        findViewById<View>(R.id.departure_search).setOnClickListener {
            hideKeyboard()
            departureQuery = departureQueryField.text.toString().trim()
            if (departureQuery.isBlank()) renderDepartureSearch(R.string.online_keyword_required)
            else {
                onlineCatalog.load()
                placeSearch.search(departureQuery)
                renderDepartureSearch()
            }
        }
        findViewById<ChipGroup>(R.id.budget_choices).setOnCheckedStateChangeListener { _, checked ->
            findViewById<View>(R.id.custom_budget_layout).visibility =
                if (R.id.budget_custom in checked) View.VISIBLE else View.GONE
            findViewById<TextInputLayout>(R.id.custom_budget_layout).error = null
        }
        findViewById<MaterialButton>(R.id.conditions_next).setOnClickListener {
            if (!editingSaved && !explicitDepartureTime) {
                departureTime = suggestedDepartureTime()
                updateDepartureTime()
            }
            if (!editingSaved && explicitDepartureTime &&
                (departureTime ?: 0) < System.currentTimeMillis() / 60_000 * 60) {
                Toast.makeText(this, R.string.v2_date_past, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val conditions = collectConditions(true)
            if (conditions != null) {
                if (currentRoute != null && currentRoute?.conditions != conditions) markDirty()
                showSpots(conditions)
            }
        }
        findViewById<MaterialButton>(R.id.planning_back).setOnClickListener { goBack() }
        findViewById<View>(R.id.route_details).setOnClickListener {
            currentRoute?.let { routeDetail = true; showRoute(it) }
            detailsOpenedAt = SystemClock.elapsedRealtime()
        }
        findViewById<MaterialButton>(R.id.spot_search).setOnClickListener {
            hideKeyboard()
            collectConditions(false)?.let { renderSpots(it) }
        }
        findViewById<RadioGroup>(R.id.spot_mode).setOnCheckedChangeListener { _, _ ->
            if (showingSpots) {
                hideKeyboard()
                collectConditions(false)?.let(::renderSpots)
                if (favoritesMode && isGuest) askToSignIn(R.string.favorites_guest)
            }
        }
        findViewById<View>(R.id.online_search).setOnClickListener {
            hideKeyboard()
            onlineQuery = findViewById<TextInputEditText>(R.id.spot_query).text.toString().trim()
            val conditions = collectConditions(false) ?: return@setOnClickListener
            if (onlineQuery.isBlank()) {
                renderOnlineSpots(conditions, R.string.online_keyword_required)
            } else {
                ProjectRecords.usage(this, "online_search")
                onlineCatalog.load()
                renderOnlineSpots(conditions)
            }
        }
        findViewById<MaterialButton>(R.id.arrange_route).setOnClickListener {
            ProjectRecords.usage(this, "arrange_route")
            arrangeRoute()
        }
        findViewById<View>(R.id.auto_route).setOnClickListener {
            if (::bundled.isInitialized && bundled.spots.value == null) {
                showRouteError(getString(R.string.v2_catalog_loading))
                return@setOnClickListener
            }
            val conditions = collectConditions(true) ?: return@setOnClickListener
            val rainy = rainLikely(conditions)
            val route = RoutePlanner.automatic(conditions, allSpots, plannedBefore, rainy)
                ?: RoutePlanner.automatic(conditions, allSpots, rainy = rainy)
            if (route == null) showRouteError(getString(R.string.v2_auto_empty))
            else {
                ProjectRecords.usage(this, "auto_arrange_route")
                plannedBefore += route.stops.map { it.id }
                markDirty()
                selectedIds.clear()
                selectedIds.addAll(route.stops.map { it.id })
                selectedOnline.clear()
                val builtIn = localSpots.mapTo(HashSet()) { it.id }
                route.stops.filterNot { it.id in builtIn }.associateByTo(selectedOnline) { it.id }
                showRoute(route)
            }
        }
        val routeMap = findViewById<RouteMapView>(R.id.route_map)
        routeMap.onStateChanged = { state ->
            // Only a failed map needs words on screen; a loaded map speaks for itself.
            findViewById<TextView>(R.id.map_status).apply {
                setText(R.string.map_failed)
                isVisible = state == MapLoadState.FAILED
            }
            findViewById<MaterialButton>(R.id.load_route_map).apply {
                isVisible = state == MapLoadState.FAILED || state == MapLoadState.IDLE
                setText(if (state == MapLoadState.FAILED) R.string.map_retry else R.string.map_load)
            }
        }
        findViewById<MaterialButton>(R.id.load_route_map).setOnClickListener { routeMap.loadVisibleTiles() }
        findViewById<MaterialButton>(R.id.map_copyright).setOnClickListener {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.openstreetmap.org/copyright"))) }
            catch (_: ActivityNotFoundException) {
                Toast.makeText(this, R.string.browser_unavailable, Toast.LENGTH_SHORT).show()
            }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goBack()
        })
        if (savedMode && !editingSaved) showSavedList()
        else {
            usage.show("conditions")
            if (savedInstanceState != null) restoreDraft(savedInstanceState)
        }
        savedTrips.state.observe(this) { renderSavedState(it) }
        placeSearch.state.observe(this) {
            if ((!savedMode || editingSaved) && !showingRoute && !showingSpots && departureSearchOpen) renderDepartureSearch()
        }
        onlineCatalog.state.observe(this) {
            if (showingSpots) collectConditions(false)?.let { conditions ->
                renderOnlineSpots(conditions)
                renderSpots(conditions)
            }
            else if ((!savedMode || editingSaved) && !showingRoute && departureSearchOpen) renderDepartureSearch()
        }
        favorites.state.observe(this) { state ->
            if (state.failed) {
                Toast.makeText(this, R.string.error_storage, Toast.LENGTH_SHORT).show()
                favorites.clearFailure()
            } else if (showingSpots) collectConditions(false)?.let(::renderSpots)
        }
        rain.updates.observe(this) {
            if (showingSpots) collectConditions(false)?.takeIf(::rainLikely)?.let { conditions ->
                renderConditionsSummary(conditions)
                renderSpots(conditions)
            }
        }
        if (::bundled.isInitialized) observeBundled()
        if (savedMode && savedTrips.state.value?.records == null) savedTrips.load(accountId)
    }

    private fun observeBundled() {
        bundled.spots.observe(this) {
            if (restoreRouteWhenLoaded) {
                restoreRouteWhenLoaded = false
                arrangeRoute()
            } else if (showingRoute) currentRoute?.let { renderRestArea(it, routeDetail || (savedMode && !editingSaved)) }
            else if (showingSpots) collectConditions(false)?.let(::renderSpots)
            else if (departureSearchOpen) renderDepartureSearch()
        }
    }

    override fun onResume() {
        super.onResume()
        // Guests can plan; a signed-in draft can only continue in its own account.
        if (adoptSession()) usage.resume() else finish()
        if (showingRoute) findViewById<RouteMapView>(R.id.route_map).apply {
            if (loadState == MapLoadState.IDLE) loadVisibleTiles()
        }
    }

    private fun adoptSession(): Boolean {
        val active = SavedTripViewModel.activeAccountId(this)
        if (isGuest && active > 0) {
            accountId = active
            favorites.load(active)
        }
        return accountId == active
    }

    private fun askToSignIn(message: Int, remember: () -> Unit = {}) {
        MaterialAlertDialogBuilder(this).setMessage(message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.sign_in_or_register) { _, _ ->
                remember()
                signIn.launch(MainActivity.signInIntent(this))
            }.show()
    }

    /** Carries on with what the guest was doing when asked to sign in. */
    private fun finishSignIn(signedIn: Boolean) {
        val save = pendingSave
        val favorite = pendingFavorite
        pendingSave = false
        pendingFavorite = null
        if (!signedIn || !::favorites.isInitialized || !adoptSession() || isGuest) return
        favorite?.let { favorites.set(accountId, SavedTripCodec.decodeSpot(it), true) }
        if (save) findViewById<View>(R.id.save_trip).performClick()
    }

    override fun onPause() {
        usage.pause()
        super.onPause()
    }

    override fun onStop() {
        findViewById<View>(R.id.trip_save_status)?.cancelCompletionAnimation()
        locationRequest?.cancel()
        locationRequest = null
        findViewById<MaterialButton>(R.id.current_location)?.apply {
            isEnabled = true
            setText(R.string.v2_location)
        }
        if (::weatherPanel.isInitialized) {
            weatherPanel.cancel()
            findViewById<RouteMapView>(R.id.route_map).cancelLoading()
        }
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::weatherPanel.isInitialized) weatherPanel.close()
        findViewById<RouteMapView>(R.id.route_map)?.apply {
            onStateChanged = null
            onMarkerSelected = null
        }
        super.onDestroy()
    }

    private fun collectConditions(showErrors: Boolean): TripConditions? {
        val departure = onlineDeparture ?: PlanningCatalog.departures.getOrNull(departureIndex)
        if (departure == null) {
            if (showErrors) {
                departureMissing = true
                if (departureSearchOpen) {
                    // The field with the error is hidden behind the open search, so say it there.
                    hideKeyboard()
                    renderDepartureSearch()
                    findViewById<View>(R.id.planning_root).scrollTo(0, 0)
                } else {
                    findViewById<TextInputLayout>(R.id.departure_layout).error = getString(R.string.departure_error)
                    findViewById<View>(R.id.departure_choice).requestFocus()
                }
            }
            return null
        }
        val budget = when (findViewById<ChipGroup>(R.id.budget_choices).checkedChipId) {
            R.id.budget_300 -> 300
            R.id.budget_500 -> 500
            R.id.budget_1000 -> 1000
            else -> ConditionsInput.parseBudgetTwd(findViewById<TextInputEditText>(R.id.custom_budget).text.toString())
        }
        if (budget == null) {
            if (showErrors) {
                findViewById<TextInputLayout>(R.id.custom_budget_layout).error = getString(R.string.budget_error)
                findViewById<View>(R.id.custom_budget).requestFocus()
            }
            return null
        }
        val rawTransportCost = findViewById<TextInputEditText>(R.id.transport_cost).text.toString().trim()
        val transportCost = ConditionsInput.parseBudgetTwd(rawTransportCost)
        val rawMealCost = findViewById<TextInputEditText>(R.id.meal_cost).text.toString().trim()
        val mealCost = ConditionsInput.parseBudgetTwd(rawMealCost)
        val mealError = rawMealCost.isNotEmpty() && mealCost == null
        if (showErrors) {
            findViewById<TextInputLayout>(R.id.meal_cost_layout).error =
                if (mealError) getString(R.string.budget_error) else null
            if (mealError) {
                setOptionalOpen(true)
                findViewById<View>(R.id.meal_cost).requestFocus()
            }
        }
        if (mealError) return null
        val transportError = when {
            rawTransportCost.isNotEmpty() && transportCost == null -> R.string.budget_error
            else -> null
        }
        if (showErrors) {
            findViewById<TextInputLayout>(R.id.transport_cost_layout).error =
                transportError?.let { getString(it) }
            if (transportError != null) {
                setOptionalOpen(true)
                findViewById<View>(R.id.transport_cost).requestFocus()
            }
        }
        if (transportError != null) return null
        val time = when (findViewById<RadioGroup>(R.id.time_choices).checkedRadioButtonId) {
            R.id.time_two -> AvailableTime.TWO_HOURS
            R.id.time_day -> AvailableTime.ONE_DAY
            else -> AvailableTime.HALF_DAY
        }
        val preferences = preferenceIds.filterKeys { findViewById<Chip>(it).isChecked }.values.toSet()
        if (departureTime == null && !editingSaved) {
            if (showErrors) Toast.makeText(this, R.string.v2_date_missing, Toast.LENGTH_SHORT).show()
            return null
        }
        return TripConditions(departure, time, budget, preferences, transportCost, departureTime, mealCost)
    }

    private fun setBackLabel(label: Int) {
        findViewById<MaterialButton>(R.id.planning_back).apply {
            contentDescription = getString(label)
            TooltipCompat.setTooltipText(this, contentDescription)
        }
    }

    private fun ChipGroup.useTwoColumns() {
        doOnLayout {
            val columnWidth = (width - paddingStart - paddingEnd - chipSpacingHorizontal) / 2
            for (i in 0 until childCount) getChildAt(i).updateLayoutParams { this.width = columnWidth }
        }
    }

    private fun styleTimeChoices() {
        for (id in listOf(R.id.time_two, R.id.time_half, R.id.time_day)) {
            findViewById<TextView>(id).apply {
                val value = text.toString()
                val split = value.indexOf('\n')
                if (split < 0) return@apply
                text = SpannableString(value).apply {
                    setSpan(StyleSpan(Typeface.BOLD), 0, split, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    setSpan(RelativeSizeSpan(1.15f), 0, split, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
        }
    }

    private fun setOptionalOpen(open: Boolean) {
        findViewById<View>(R.id.optional_panel).isVisible = open
        findViewById<MaterialButton>(R.id.optional_toggle).setText(
            if (open) R.string.travel_optional_close else R.string.travel_optional_open)
    }

    private fun renderPlanningChrome(
        step: Int?, showSave: Boolean = false, showEdit: Boolean = false, showNavigation: Boolean = false,
        showDetails: Boolean = false
    ) {
        if (step != null) {
            findViewById<TextView>(R.id.route_step).setText(when (step) {
                1 -> R.string.planning_step
                2 -> R.string.spots_step
                else -> R.string.route_step
            })
            findViewById<TextView>(R.id.route_step_name).setText(when (step) {
                1 -> R.string.step_name_conditions
                2 -> R.string.step_name_spots
                else -> R.string.step_name_route
            })
            findViewById<ViewGroup>(R.id.planning_progress).apply {
                for (i in 0 until childCount) getChildAt(i).setBackgroundResource(
                    if (i < step) R.drawable.travel_step_bar_done else R.drawable.travel_step_bar)
            }
        }
        findViewById<TextView>(R.id.page_title).setText(when (step) {
            1 -> R.string.planning_title
            2 -> R.string.spots_title
            3 -> R.string.route_title
            else -> R.string.trip_detail_title
        })
        findViewById<View>(R.id.planning_subtitle).isVisible = step == 1
        findViewById<View>(R.id.conditions_next).isVisible = step == 1
        findViewById<View>(R.id.selected_count).isVisible = step == 2
        findViewById<View>(R.id.arrange_route).isVisible = step == 2
        findViewById<View>(R.id.save_trip).isVisible = showSave
        findViewById<View>(R.id.route_details).isVisible = showDetails
        findViewById<View>(R.id.edit_trip).isVisible = showEdit
        showStepHeader = step != null
        showFixedActions = step == 1 || step == 2 || showSave || showEdit || showDetails
        showTravelNavigation = showNavigation
        updateChromeVisibility()
    }

    private fun updateChromeVisibility() {
        findViewById<View>(R.id.planning_header).isVisible = !compactKeyboardOpen && !showTravelNavigation
        findViewById<View>(R.id.step_row).isVisible = showStepHeader && !compactKeyboardOpen
        findViewById<View>(R.id.planning_progress).isVisible = showStepHeader && !compactKeyboardOpen
        findViewById<View>(R.id.planning_actions).isVisible = showFixedActions && !compactKeyboardOpen
        findViewById<View>(R.id.travel_navigation).isVisible = showTravelNavigation
    }

    /**
     * Leaves now, unless the chosen time span would run past 21:00 today;
     * then it suggests 09:00 tomorrow so the stops are still open. In the small hours that is 09:00 today.
     */
    private fun suggestedDepartureTime(): Long {
        val now = System.currentTimeMillis() / 60_000 * 60
        val minutes = when (findViewById<RadioGroup>(R.id.time_choices).checkedRadioButtonId) {
            R.id.time_two -> 120
            R.id.time_day -> 480
            else -> 240
        }
        val day = Calendar.getInstance(TimeZone.getTimeZone("Asia/Taipei")).apply { timeInMillis = now * 1000 }
        val latestEnd = (day.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 21); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val early = day.get(Calendar.HOUR_OF_DAY) < 6
        if (!early && now + minutes * 60L <= latestEnd.timeInMillis / 1000) return now
        val morning = latestEnd.apply { if (!early) add(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 9) }
        return morning.timeInMillis / 1000
    }

    /** Official opening text often runs the weekdays together; put each weekday on its own line. */
    private fun readableHours(raw: String): String =
        raw.replace('：', ':').replace(Regex("(?<![~～、至-])\\s*(?=(週|周)[一二三四五六日]:)"), "\n").trim()
            .removePrefix("營業時間").trim()

    private fun updateDepartureTime() {
        findViewById<MaterialButton>(R.id.trip_datetime).text = departureTime?.let {
            getString(R.string.v2_date, TripClock.format(it))
        } ?: getString(R.string.v2_date_missing)
    }

    private fun pickDepartureTime(afterPick: (() -> Unit)? = null) {
        val now = System.currentTimeMillis() / 60_000 * 60
        val date = Calendar.getInstance(TimeZone.getTimeZone("Asia/Taipei")).apply {
            timeInMillis = (departureTime ?: now).coerceAtLeast(now) * 1000
        }
        DatePickerDialog(this, { _, year, month, day ->
            TimePickerDialog(this, { _, hour, minute ->
                date.clear()
                date.set(year, month, day, hour, minute)
                val chosen = date.timeInMillis / 1000
                if (chosen < System.currentTimeMillis() / 60_000 * 60) {
                    Toast.makeText(this, R.string.v2_date_past, Toast.LENGTH_SHORT).show()
                } else {
                    departureTime = chosen
                    explicitDepartureTime = true
                    if (editingSaved || currentRoute != null) markDirty()
                    updateDepartureTime()
                    afterPick?.invoke()
                }
            }, date.get(Calendar.HOUR_OF_DAY), date.get(Calendar.MINUTE), true).show()
        }, date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH)).show()
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun findCurrentLocation() {
        val manager = getSystemService(LocationManager::class.java)
        val provider = manager.getProviders(true).firstOrNull { it == "fused" }
            ?: manager.getProviders(true).firstOrNull { it == LocationManager.NETWORK_PROVIDER }
        if (provider == null) { showLocationUnavailable(); return }
        val button = findViewById<MaterialButton>(R.id.current_location)
        button.isEnabled = false
        button.setText(R.string.v2_locating)
        val request = CancellationSignal()
        locationRequest = request
        fun finishLocation() {
            locationRequest = null
            button.isEnabled = true
            button.setText(R.string.v2_location)
        }
        try {
            LocationManagerCompat.getCurrentLocation(manager, provider, request, ContextCompat.getMainExecutor(this)) { location ->
                if (locationRequest === request) {
                    finishLocation()
                    if (location == null) showLocationUnavailable()
                    else setDeparture(Departure(getString(R.string.v2_location), location.latitude, location.longitude))
                }
            }
            handler.postDelayed({
                if (locationRequest === request) {
                    request.cancel()
                    finishLocation()
                    showLocationUnavailable()
                }
            }, 10_000)
        } catch (_: RuntimeException) {
            request.cancel()
            finishLocation()
            showLocationUnavailable()
        }
    }

    private fun showLocationUnavailable() {
        Toast.makeText(this, R.string.v2_location_unavailable, Toast.LENGTH_LONG).show()
    }

    private fun setDeparture(value: Departure) {
        onlineDeparture = value
        departureMissing = false
        rain.load(value)
        departureIndex = -1
        findViewById<MaterialAutoCompleteTextView>(R.id.departure_choice).setText(value.name, false)
        findViewById<TextInputLayout>(R.id.departure_layout).error = null
        setDepartureSearchOpen(false)
    }

    private fun setDepartureSearchOpen(open: Boolean) {
        departureSearchOpen = open
        findViewById<View>(R.id.departure_search_panel).visibility = if (open) View.VISIBLE else View.GONE
        findViewById<View>(R.id.departure_layout).isVisible = !open
        // Invisible rather than gone, so the heading does not jump when the search opens.
        findViewById<View>(R.id.departure_search_toggle).visibility = if (open) View.VISIBLE else View.INVISIBLE
        if (open) renderDepartureSearch()
    }

    private fun configurePlaceSearch(field: TextInputEditText, searchButtonId: Int) {
        field.apply {
            imeHintLocales = LocaleList(Locale.TAIWAN, Locale.getDefault())
            doAfterTextChanged {
                // Inside apply, a bare "handler" is the field's own, null until it is attached.
                val screen = this@PlanningActivity
                screen.handler.removeCallbacks(searchRefresh)
                screen.handler.postDelayed(searchRefresh, 350)
            }
            setOnEditorActionListener { _, action, event ->
                // Look the buttons up on the screen, not inside this text field.
                val screen = this@PlanningActivity
                val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
                (action == EditorInfo.IME_ACTION_SEARCH || enter) && screen.findViewById<View>(searchButtonId).performClick()
            }
        }
    }

    private fun renderDepartureSearch(hint: Int? = null) {
        val state = onlineCatalog.state.value
        val places = placeSearch.state.value
        val found = (places as? PlaceSearchViewModel.State.Ready)?.takeIf { it.query == departureQuery }?.places.orEmpty()
        val onlineResults = if (state is OnlineCatalogViewModel.State.Ready) {
            OnlineAttractions.departures(state.spots, departureQuery)
        } else emptyList()
        val catalogue = (OnlineAttractions.departures(localSpots, departureQuery) + onlineResults)
            .map { PlaceResult(it.location, it.address) }
        val results = (found + catalogue).distinctBy { it.location.name }.take(15)
        val searching = places is PlaceSearchViewModel.State.Loading && places.query == departureQuery
        val failed = places is PlaceSearchViewModel.State.Failed && places.query == departureQuery
        val status = hint ?: when {
            // Built-in matches are listed at once, so say what the search itself is doing first.
            searching -> R.string.place_searching
            failed -> if (results.isEmpty()) R.string.departure_search_failed else R.string.departure_search_offline
            departureMissing && departureQuery.isBlank() -> R.string.departure_search_first
            departureMissing && results.isNotEmpty() -> R.string.departure_search_found
            departureQuery.isBlank() || results.isNotEmpty() -> null
            places is PlaceSearchViewModel.State.Ready && places.query == departureQuery -> R.string.departure_search_empty
            else -> null
        }
        val reminder = R.string.departure_search_found.takeIf { departureMissing && failed && results.isNotEmpty() }
        findViewById<TextView>(R.id.departure_search_status).apply {
            visibility = if (status == null) View.GONE else View.VISIBLE
            text = listOfNotNull(status, reminder).joinToString("\n") { getString(it) }
            setTextColor(getColor(if (departureMissing && !searching) R.color.travel_error else R.color.travel_secondary_text))
        }
        val list = findViewById<LinearLayout>(R.id.departure_results)
        list.removeAllViews()
        results.forEach { place ->
            val row = layoutInflater.inflate(R.layout.item_place_result, list, false)
            row.findViewById<TextView>(R.id.place_name).text = place.location.name
            row.findViewById<TextView>(R.id.place_address).apply {
                text = place.address
                isVisible = place.address.isNotBlank()
            }
            row.contentDescription = listOf(place.location.name, place.address).filter { it.isNotBlank() }.joinToString("，")
            row.setOnClickListener {
                hideKeyboard()
                setDeparture(place.location)
            }
            list.addView(row)
        }
    }

    private fun showSpots(conditions: TripConditions) {
        routeDetail = false
        onlineCatalog.load()
        usage.show("spots")
        hideKeyboard()
        weatherPanel.cancel()
        findViewById<RouteMapView>(R.id.route_map).cancelLoading()
        showingRoute = false
        findViewById<View>(R.id.route_panel).visibility = View.GONE
        showingSpots = true
        renderPlanningChrome(2)
        findViewById<View>(R.id.conditions_panel).visibility = View.GONE
        findViewById<View>(R.id.spots_panel).visibility = View.VISIBLE
        setBackLabel(R.string.back_conditions)
        rain.load(conditions.departure)
        renderConditionsSummary(conditions)
        renderSpots(conditions)
        renderOnlineSpots(conditions)
        findViewById<View>(R.id.planning_root).scrollTo(0, 0)
    }

    private fun rainLikely(conditions: TripConditions) = (rain.chance(conditions) ?: 0) >= RainViewModel.LIKELY

    private fun renderConditionsSummary(conditions: TripConditions) {
        findViewById<TextView>(R.id.conditions_summary).text = buildString {
            append(getString(R.string.conditions_summary,
                conditions.departure.name, duration(conditions.availableTime.minutes.toLong()), conditions.budgetTwd))
            // The suggested time can be tomorrow morning, so keep the date in sight.
            conditions.departureEpochSeconds?.let { append("\n").append(getString(R.string.v2_date, TripClock.format(it))) }
            conditions.transportCostTwd?.let { append("\n").append(getString(R.string.transport_cost_reserved, it)) }
            rain.chance(conditions)?.takeIf { it >= RainViewModel.LIKELY }
                ?.let { append("\n").append(getString(R.string.conditions_rain, it)) }
        }
    }

    /** Only while the larger online list is on its way or out of reach; planning works in the meantime. */
    private fun renderCatalogStatus() {
        val status = if (favoritesMode) null else when (onlineCatalog.state.value) {
            OnlineCatalogViewModel.State.Loading -> R.string.online_loading_more
            OnlineCatalogViewModel.State.Failed -> R.string.online_offline_fallback
            else -> null
        }
        findViewById<TextView>(R.id.catalog_source).apply {
            text = status?.let { getString(it) }.orEmpty()
            isVisible = status != null
        }
    }

    private fun renderSpots(conditions: TripConditions) {
        renderCatalogStatus()
        val query = findViewById<TextInputEditText>(R.id.spot_query).text.toString().trim()
        val spots = allSpots
        val recommended = if (favoritesMode) emptyList() else PlanningCatalog.recommend(conditions, query, spots, rainLikely(conditions))
        val results = if (query.isBlank()) recommended else (recommended + spots.filter {
            PlanningCatalog.matches(it, query) && PlanningCatalog.distanceKm(conditions.departure, it.location) > .05
        }).distinctBy { it.id }.sortedByDescending { it.location.name == query }
        val list = findViewById<LinearLayout>(R.id.spot_list)
        val empty = findViewById<TextView>(R.id.spots_empty)
        findViewById<TextView>(R.id.spots_heading).setText(
            if (favoritesMode) R.string.mode_favorites else R.string.local_catalog_label)
        findViewById<View>(R.id.auto_route).isVisible = !favoritesMode
        if (favoritesMode) {
            // Everything the user kept, even past the time or budget; the route page warns about those.
            val kept = favorites.state.value?.spots
            val shown = FavoriteSpots.arrange(kept.orEmpty(), spots, conditions.departure, query)
            empty.setText(when {
                isGuest -> R.string.favorites_guest
                kept.isNullOrEmpty() -> R.string.favorites_empty
                else -> R.string.favorites_no_match
            })
            empty.isVisible = (isGuest || kept != null) && shown.isEmpty()
            renderSpotCards(list, conditions, shown)
            renderCount()
            return
        }
        empty.setText(R.string.spots_empty)
        empty.isVisible = results.isEmpty()
        val cards = ((draftOrder.filterNot { it.isRest || it.id.startsWith(OnlineAttractions.PREFIX) } + localSpots +
            selectedOnline.values).filter { it.id in selectedIds } +
            results.take(35)).distinctBy { it.id }
        renderSpotCards(list, conditions, cards)
        renderCount()
    }

    private fun renderOnlineSpots(conditions: TripConditions, hint: Int? = null) {
        val state = onlineCatalog.state.value
        val results = if (state is OnlineCatalogViewModel.State.Ready) {
            OnlineAttractions.search(state.spots, onlineQuery, conditions.departure)
        } else emptyList()
        val status = hint ?: when {
            onlineQuery.isBlank() -> null
            state == OnlineCatalogViewModel.State.Loading -> R.string.online_loading
            state == OnlineCatalogViewModel.State.Failed -> R.string.online_failed
            state !is OnlineCatalogViewModel.State.Ready -> null
            results.isEmpty() -> R.string.online_empty
            else -> null
        }
        findViewById<TextView>(R.id.online_status).apply {
            visibility = if (status == null) View.GONE else View.VISIBLE
            text = status?.let { getString(it) }.orEmpty()
        }
        val list = findViewById<LinearLayout>(R.id.online_spot_list)
        renderSpotCards(list, conditions, (selectedOnline.values + results).distinctBy { it.id })
    }

    private fun renderSpotCards(list: LinearLayout, conditions: TripConditions, spots: List<LocalAttraction>) {
        waitingCards.remove(list)?.let(list::removeCallbacks)
        if (list.childCount > spots.size) list.removeViews(spots.size, list.childCount - spots.size)
        fun bind(from: Int, until: Int) {
            for (index in from until until.coerceAtMost(spots.size)) {
                val row = list.getChildAt(index) ?: layoutInflater.inflate(R.layout.item_local_attraction, list, false)
                    .also { list.addView(it) }
                bindSpotCard(row, conditions, spots[index])
            }
        }
        // Creating cards is slow, so the ones below the screen follow a few at a time.
        fun bindLater(from: Int) {
            if (from >= spots.size) return
            val job = Runnable {
                waitingCards.remove(list)
                bind(from, from + 3)
                bindLater(from + 3)
            }
            waitingCards[list] = job
            list.postDelayed(job, 16)
        }
        val first = list.childCount.coerceAtLeast(6)
        bind(0, first)
        bindLater(first)
    }

    private fun bindSpotCard(card: View, conditions: TripConditions, spot: LocalAttraction) {
        // Spots outside the built-in catalogue must be kept with the draft.
        val external = localSpots.none { it.id == spot.id }
        if (card.tag != spot.id) card.clearFocus()
        card.tag = spot.id
        val check = card.findViewById<MaterialCheckBox>(R.id.spot_checked)
        // Repeated row IDs must not overwrite each other during Android view-state restore.
        check.isSaveEnabled = false
        check.setOnCheckedChangeListener(null)
        check.text = spot.location.name
        check.isChecked = spot.id in selectedIds
        card.isActivated = check.isChecked
        check.setOnCheckedChangeListener { _, checked ->
            card.isActivated = checked
            if (checked) selectedIds.add(spot.id) else {
                selectedIds.remove(spot.id)
                draftOrder = draftOrder.filterNot { it.id == spot.id }
            }
            if (!checked) selectedOnline.remove(spot.id) else if (external) selectedOnline[spot.id] = spot
            markDirty()
            renderCount()
        }
        bindFavorite(card.findViewById(R.id.spot_favorite), spot)
        val distance = PlanningCatalog.distanceKm(conditions.departure, spot.location)
        val address = spot.address.ifBlank { getString(R.string.online_no_address) }
        val fee = when {
            !spot.feeKnown -> getString(R.string.spot_fee_unknown)
            spot.isPaid -> getString(R.string.spot_fee, spot.admissionTwd)
            else -> getString(R.string.route_fee_free)
        }
        card.findViewById<TextView>(R.id.spot_summary).text =
            listOf(address, preferenceIds.filterValues { it in spot.preferences }.keys
                .joinToString("・") { getString(preferenceNames.getValue(it)) },
                getString(R.string.spot_summary, distance, getString(
                    if (isEstimated(spot)) R.string.spot_stay_about else R.string.spot_stay, spot.visitMinutes), fee))
                .filter { it.isNotBlank() }.joinToString("\n")

        val details = card.findViewById<TextView>(R.id.spot_details)
        details.text = buildString {
            spot.details?.let {
                val hours = it.hours.takeIf { text -> text.isNotBlank() }?.let(::readableHours)
                    ?: getString(R.string.v2_hours_unknown)
                append(listOf(it.description, hours, it.feeNote?.let { note -> getString(R.string.spot_fee_note, note) }.orEmpty())
                    .filter { text -> text.isNotBlank() }.joinToString("\n"))
            }
        }
        details.isVisible = details.text.isNotBlank()
        val extra = card.findViewById<View>(R.id.spot_extra)
        val toggle = card.findViewById<MaterialButton>(R.id.spot_more)
        fun updateDisclosure() {
            val expanded = spot.id in expandedSpotIds
            extra.isVisible = expanded
            toggle.setText(if (expanded) R.string.spot_less else R.string.spot_more)
            toggle.contentDescription = getString(
                if (expanded) R.string.spot_less_for else R.string.spot_more_for,
                spot.location.name
            )
        }
        updateDisclosure()
        toggle.setOnClickListener {
            if (!expandedSpotIds.add(spot.id)) expandedSpotIds.remove(spot.id)
            updateDisclosure()
        }
        card.findViewById<MaterialButton>(R.id.spot_photos).setOnClickListener { openMapLink(ExternalMap.photos(spot)) }
        card.findViewById<MaterialButton>(R.id.spot_source).setOnClickListener {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(spot.sourceUrl))) }
            catch (_: ActivityNotFoundException) {
                Toast.makeText(this, R.string.browser_unavailable, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun isEstimated(spot: LocalAttraction) = spot.details?.estimatedStay != false

    private fun bindFavorite(button: MaterialButton, spot: LocalAttraction) {
        val kept = favorites.state.value?.spots
        val favorite = kept?.any { it.id == spot.id } == true
        button.isEnabled = isGuest || kept != null
        button.setIconResource(if (favorite) R.drawable.ic_favorite else R.drawable.ic_favorite_border)
        button.setIconTintResource(if (favorite) R.color.travel_accent else R.color.travel_secondary_text)
        button.contentDescription = getString(
            if (favorite) R.string.favorite_remove_for else R.string.favorite_add_for, spot.location.name)
        button.setOnClickListener {
            if (isGuest) {
                askToSignIn(R.string.favorites_guest) { pendingFavorite = SavedTripCodec.encodeSpot(spot) }
                return@setOnClickListener
            }
            favorites.set(accountId, spot, !favorite)
            // The card leaves the favourites list at once, so offer a way back from a mistaken tap.
            if (favorite && favoritesMode) Snackbar.make(findViewById(R.id.planning_insets),
                R.string.favorite_removed, Snackbar.LENGTH_LONG)
                .setAnchorView(R.id.planning_actions)
                .setActionTextColor(getColor(R.color.travel_secondary_container))
                .setAction(R.string.favorite_undo) { favorites.set(accountId, spot, true) }.show()
        }
    }

    private fun renderCount() {
        val canArrange = selectedIds.isNotEmpty() || draftOrder.any { it.isRest }
        findViewById<TextView>(R.id.selected_count).text = if (canArrange)
            getString(R.string.selected_count, selectedIds.size) else getString(R.string.spots_select_hint)
        findViewById<View>(R.id.arrange_route).isEnabled = canArrange
        // One main button at a time: once stops are picked by hand, arranging them is the next step.
        findViewById<View>(R.id.auto_route).isActivated = canArrange
        findViewById<View>(R.id.route_error).visibility = View.GONE
    }

    private fun arrangeRoute() {
        val conditions = collectConditions(false)
        if (conditions == null) { showConditions(); collectConditions(true); return }
        val selected = (draftOrder + localSpots + selectedOnline.values).distinctBy { it.id }
            .filter { it.id in selectedIds && !it.isRest }
        if (selected.size != selectedIds.size) {
            selectedIds.retainAll(selected.map { it.id }.toSet())
            renderCount()
            showRouteError(getString(R.string.route_selection_changed))
            return
        }
        val order = draftOrder.filter { it.isRest || it.id in selectedIds }
        val existing = order.mapTo(mutableSetOf()) { it.id }
        val withExistingRest = order + selected.filterNot { it.id in existing }
        val result = if (draftOrder.isEmpty()) RoutePlanner.arrange(conditions, selected)
            else RoutePlanner.inOrder(conditions, withExistingRest)
        when (result) {
            RouteResult.NoSelection -> showRouteError(getString(R.string.route_no_selection))
            // Only a first arrangement gets a meal; afterwards the user's own changes stay as they are.
            is RouteResult.Ready -> showRoute(if (draftOrder.isEmpty()) RoutePlanner.withMeal(result.route) else result.route)
            is RouteResult.ExceedsLimits -> showRoute(result.route)
        }
    }

    private fun showRouteError(message: String) {
        findViewById<TextView>(R.id.route_error).apply { text = message; visibility = View.VISIBLE }
        findViewById<View>(R.id.planning_root).scrollTo(0, 0)
    }

    private fun showRoute(route: TripRoute, savedMethod: String? = null) {
        usage.show(if (savedMode) "saved_trip_detail" else "route")
        hideKeyboard()
        currentRoute = route
        if (!savedMode || editingSaved) draftOrder = route.stops
        val arrivals = route.arrivals()
        weatherPanel.setStops(route.stops, arrivals)
        showingRoute = true
        showingSpots = false
        findViewById<View>(R.id.conditions_panel).visibility = View.GONE
        findViewById<View>(R.id.spots_panel).visibility = View.GONE
        findViewById<View>(R.id.route_panel).visibility = View.VISIBLE
        findViewById<View>(R.id.saved_trips_panel).visibility = View.GONE
        setBackLabel(if (savedMode) R.string.back_my_trips else R.string.back_spots)
        findViewById<TextView>(R.id.route_title).text = effectiveTitle()
        val canEdit = !savedMode || editingSaved
        val detail = routeDetail || !canEdit
        renderPlanningChrome(if (canEdit && !detail) 3 else null, showSave = canEdit && detail, showEdit = !canEdit,
            showDetails = canEdit && !detail)
        findViewById<View>(R.id.route_map_frame).updateLayoutParams {
            height = resources.getDimensionPixelSize(if (detail) R.dimen.travel_map_height_small else R.dimen.travel_map_height)
        }
        findViewById<View>(R.id.route_detail_top).isVisible = detail
        findViewById<View>(R.id.route_detail_bottom).isVisible = detail
        findViewById<TextView>(R.id.route_title).isVisible = true
        val backAt = route.backAt()?.let { TripClock.clock(it, requireNotNull(route.conditions.departureEpochSeconds)) }
        findViewById<TextView>(R.id.route_subtitle).apply {
            isVisible = !detail
            text = backAt?.let { getString(R.string.route_subtitle_back, route.stops.count { !it.isRest }, it) }
                ?: getString(R.string.route_subtitle, route.stops.count { !it.isRest })
        }
        findViewById<View>(R.id.delete_trip).visibility = if (savedMode && !editingSaved) View.VISIBLE else View.GONE
        findViewById<View>(R.id.rename_trip).visibility = if (canEdit) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.route_estimate_method).text = savedMethod ?: routeEstimateMethod(route)
        savedTrips.state.value?.let { renderRouteSaveState(it) }
        renderRestArea(route, detail)
        if (detail) renderOverview(route)
        renderRouteStops(route, arrivals, canEdit, detail)
        if (detail) weatherPanel.autoLoad()
        findViewById<View>(R.id.route_edit_controls).isVisible = canEdit && !detail
        findViewById<View>(R.id.route_add_stops).setOnClickListener {
            if (savedTrips.state.value?.busy != true) showSpots(route.conditions)
        }
        findViewById<View>(R.id.route_edit_conditions).setOnClickListener {
            if (savedTrips.state.value?.busy != true) showConditions()
        }
        val warnings = buildList {
            if (!legacyEstimate) {
                val time = route.totalMinutes - route.conditions.availableTime.minutes
                val cost = route.knownCostTwd - route.conditions.budgetTwd
                if (time > 0) add(getString(R.string.v2_warning_time, duration(time)))
                if (cost > 0) add(getString(R.string.v2_warning_budget, cost))
            }
            route.stops.forEachIndexed { index, stop ->
                when (val visit = TripClock.visit(stop, arrivals.getOrNull(index))) {
                    null -> Unit
                    TripClock.Visit.Closed -> add(getString(R.string.v2_warning_closed, stop.location.name))
                    is TripClock.Visit.OpensLater -> add(getString(R.string.v2_warning_opens_later,
                        stop.location.name, visit.minute / 60, visit.minute % 60))
                    is TripClock.Visit.ClosesEarly -> add(getString(R.string.v2_warning_closes_early,
                        stop.location.name, visit.minute / 60, visit.minute % 60))
                }
            }
        }.joinToString("\n")
        findViewById<TextView>(R.id.route_limit_warning).apply {
            text = warnings
            isVisible = warnings.isNotEmpty()
        }
        findViewById<View>(R.id.route_navigation).setOnClickListener { showNavigationOptions(route, arrivals) }
        findViewById<View>(R.id.route_end).isVisible = detail && backAt != null
        findViewById<TextView>(R.id.route_return).text =
            backAt?.let { getString(R.string.route_return, it, route.conditions.departure.name) }
        findViewById<View>(R.id.route_end_leg).apply {
            // Trips saved by older versions count the ride home in the travel time of the stops.
            isVisible = route.returnMinutes > 0
            bindLeg(route.returnMinutes, route.stops.last().location, route.conditions.departure)
        }
        val unknownHours = route.stops.count { !it.isRest && it.openingWindows.isEmpty() }
        findViewById<TextView>(R.id.route_hours_note).apply {
            text = getString(R.string.route_hours_note, unknownHours)
            isVisible = unknownHours > 0
        }
        findViewById<RouteMapView>(R.id.route_map).apply {
            onMarkerSelected = { indices ->
                val sections = indices.map { index ->
                    val spot = route.stops.getOrNull(index - 1)
                    if (spot == null) getString(R.string.route_start, route.conditions.departure.name)
                    else buildString {
                        append(getString(R.string.v2_pass, index, spot.location.name, spot.visitMinutes))
                        if (spot.address.isNotBlank()) append("\n").append(spot.address)
                        spot.details?.description?.takeIf { it.isNotBlank() }?.let { append("\n").append(it) }
                        arrivals.getOrNull(index - 1)?.let { time ->
                            val start = route.conditions.departureEpochSeconds ?: time
                            append("\n").append(getString(R.string.v2_arrival, TripClock.clock(time, start),
                                TripClock.clock(time + spot.visitMinutes * 60L, start)))
                        }
                    }
                }
                MaterialAlertDialogBuilder(this@PlanningActivity).setTitle(R.string.route_map_label)
                    .setMessage(sections.joinToString("\n\n"))
                    .setPositiveButton(android.R.string.ok, null).show()
            }
            setRoute(route)
        }
        findViewById<View>(R.id.planning_root).scrollTo(0, 0)
    }

    private fun renderOverview(route: TripRoute) {
        val leaving = route.conditions.departureEpochSeconds
        findViewById<TextView>(R.id.route_date).text = leaving?.let {
            SimpleDateFormat(getString(R.string.route_date_pattern), Locale.TAIWAN)
                .apply { timeZone = TimeZone.getTimeZone("Asia/Taipei") }.format(Date(it * 1000))
        } ?: getString(R.string.v2_date_missing)
        findViewById<View>(R.id.route_times).isVisible = leaving != null
        if (leaving != null) {
            findViewById<TextView>(R.id.route_start_time).text = TripClock.clock(leaving, leaving)
            findViewById<TextView>(R.id.route_end_time).text = route.backAt()?.let { TripClock.format(it).drop(11) }
            findViewById<TextView>(R.id.route_duration).text = getString(R.string.route_about, duration(route.totalMinutes))
        }
        findViewById<TextView>(R.id.route_stat_stops).text =
            getString(R.string.route_stat_stops_value, route.stops.count { !it.isRest })
        findViewById<TextView>(R.id.route_stat_travel).text = duration(route.travelMinutes + route.returnMinutes)
        findViewById<TextView>(R.id.route_stat_stay).text = duration(route.visitMinutes)
        val budget = route.conditions.budgetTwd
        findViewById<TextView>(R.id.route_cost).text = getString(R.string.route_cost_of_budget, route.knownCostTwd, budget)
        findViewById<LinearProgressIndicator>(R.id.route_cost_bar).apply {
            isVisible = budget > 0
            if (budget > 0) progress = (route.knownCostTwd * 100 / budget).coerceAtMost(100).toInt()
            setIndicatorColor(getColor(if (route.knownCostTwd > budget) R.color.travel_warning else R.color.travel_primary))
        }
        findViewById<TextView>(R.id.route_cost_title).setText(
            if (onlyTickets(route)) R.string.route_cost_title_tickets else R.string.route_cost_title)
        val unknownFees = route.stops.count { !it.feeKnown }
        findViewById<TextView>(R.id.route_cost_details).text = listOfNotNull(
            getString(R.string.route_cost_admission, route.admissionTwd),
            route.conditions.transportCostTwd?.let { getString(R.string.route_cost_transport, it) },
            route.conditions.mealCostTwd?.let { getString(R.string.route_cost_meal, it) }).joinToString("・") +
            if (unknownFees > 0) "\n" + getString(R.string.route_cost_unknown, unknownFees) else ""
    }

    private fun onlyTickets(route: TripRoute) =
        route.conditions.transportCostTwd == null && route.conditions.mealCostTwd == null

    private fun View.bindLeg(minutes: Long, from: Departure, to: Departure) {
        findViewById<TextView>(R.id.route_leg_text).text = getString(R.string.route_leg, duration(minutes),
            TravelEstimate.roadKm(PlanningCatalog.distanceKm(from, to)))
    }

    private fun renderRouteStops(route: TripRoute, arrivals: List<Long>, canEdit: Boolean, detail: Boolean) {
        val list = findViewById<LinearLayout>(R.id.route_stop_list)
        list.removeAllViews()
        val departure = layoutInflater.inflate(R.layout.item_route_stop, list, false)
        departure.findViewById<TextView>(R.id.route_stop_title).text = route.conditions.departure.name
        departure.contentDescription = getString(R.string.travel_route_departure, route.conditions.departure.name)
        departure.findViewById<TextView>(R.id.route_stop_badge).apply {
            setText(R.string.route_start_badge)
            isActivated = true
            setTextColor(getColor(R.color.travel_surface))
        }
        departure.findViewById<View>(R.id.route_stop_tag).isVisible = true
        departure.findViewById<View>(R.id.route_stop_line).apply {
            isVisible = true
            updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = resources.getDimensionPixelSize(R.dimen.travel_space_large) }
        }
        departure.findViewById<View>(R.id.route_stop_actions).isVisible = false
        list.addView(departure)
        route.stops.forEachIndexed { index, stop ->
            val row = layoutInflater.inflate(R.layout.item_route_stop, list, false)
            val title = if (stop.isRest) R.string.travel_route_rest_title else R.string.travel_route_stop_title
            row.findViewById<TextView>(R.id.route_stop_badge).text = (index + 1).toString()
            row.findViewById<TextView>(R.id.route_stop_title).text =
                if (stop.isRest) getString(R.string.travel_route_rest_name, stop.location.name) else stop.location.name
            row.contentDescription = getString(title, index + 1, stop.location.name)
            row.findViewById<View>(R.id.route_stop_line).apply {
                isVisible = true
                // Only the details go on with the way back; here the line ends behind the last number.
                if (!detail && index == route.stops.lastIndex) updateLayoutParams {
                    height = resources.getDimensionPixelSize(R.dimen.travel_space_large)
                }
            }
            if (detail) renderStopDetails(row, route, index, arrivals)
            row.findViewById<View>(R.id.route_stop_actions).apply {
                contentDescription = getString(R.string.travel_stop_actions_for, stop.location.name)
                setOnClickListener { showStopMenu(this, route, index, canEdit) }
            }
            list.addView(row)
        }
    }

    private fun renderStopDetails(row: View, route: TripRoute, index: Int, arrivals: List<Long>) {
        val stop = route.stops[index]
        row.findViewById<View>(R.id.route_stop_leg).apply {
            isVisible = route.timings.size == route.stops.size
            route.timings.getOrNull(index)?.let {
                bindLeg(it.travelMinutes, route.stops.getOrNull(index - 1)?.location ?: route.conditions.departure, stop.location)
            }
        }
        row.findViewById<View>(R.id.route_stop_card).apply {
            setBackgroundResource(R.drawable.travel_card)
            setPaddingRelative(resources.getDimensionPixelSize(R.dimen.travel_space_medium), 0, 0, 0)
        }
        val arrival = arrivals.getOrNull(index)
        row.findViewById<TextView>(R.id.route_stop_time).apply {
            isVisible = arrival != null
            if (arrival != null) {
                val start = route.conditions.departureEpochSeconds ?: arrival
                text = getString(R.string.v2_arrival, TripClock.clock(arrival, start),
                    TripClock.clock(arrival + stop.visitMinutes * 60L, start))
            }
        }
        row.findViewById<View>(R.id.route_stop_chips).isVisible = true
        row.findViewById<TextView>(R.id.route_stop_stay).text = getString(when {
            stop.isRest -> R.string.route_rest_short
            stop.details?.mealMinutes != null -> R.string.route_stay_meal
            isEstimated(stop) -> R.string.route_stay_about
            else -> R.string.route_stay_short
        }, duration(stop.visitMinutes.toLong()))
        row.findViewById<TextView>(R.id.route_stop_fee).apply {
            isVisible = !stop.isRest
            text = when {
                !stop.feeKnown -> getString(R.string.route_fee_unknown)
                stop.isPaid -> getString(R.string.route_fee_paid, stop.admissionTwd)
                else -> getString(R.string.route_fee_free)
            }
            setBackgroundResource(if (stop.feeKnown) R.drawable.travel_chip else R.drawable.travel_chip_muted)
            setTextColor(getColor(if (stop.isPaid) R.color.travel_primary
                else if (stop.feeKnown) R.color.travel_text else R.color.travel_secondary_text))
        }
        val hours = arrival?.takeUnless { stop.isRest }?.let { TripClock.hoursOn(stop, it) }?.let { today ->
            if (today.isEmpty()) getString(R.string.route_open_all_day)
            else getString(R.string.route_open_today, today.joinToString("、"))
        }
        row.findViewById<TextView>(R.id.route_stop_details).apply {
            text = listOfNotNull(stop.address.ifBlank { null }, hours).joinToString("\n")
            isVisible = text.isNotBlank()
        }
    }

    private fun showNavigationOptions(route: TripRoute, arrivals: List<Long>) {
        val next = arrivals.indexOfFirst { it >= System.currentTimeMillis() / 1000 }
        val nextStop = if (arrivals.isEmpty()) route.stops.firstOrNull() else route.stops.getOrNull(next)
        val segments = ExternalMap.itinerary(route.conditions.departure, route.stops.map { it.location })
        val destinations = buildList {
            nextStop?.let {
                add(getString(R.string.travel_next_destination, it.location.name) to ExternalMap.navigate(it.location))
            }
            segments.forEachIndexed { index, url ->
                val label = if (segments.size == 1) getString(R.string.v2_all_stops) else
                    getString(R.string.v2_map_segment, index + 1)
                add(label to url)
            }
            route.stops.forEach { stop ->
                add(getString(R.string.route_open_external_map, stop.location.name) to ExternalMap.navigate(stop.location))
            }
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.travel_navigation_options)
            .setItems(destinations.map { it.first }.toTypedArray()) { _, which ->
                openGoogleMaps(destinations[which].second)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun openGoogleMaps(url: String) {
        MaterialAlertDialogBuilder(this).setMessage(R.string.v2_maps_mode)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                openMapLink(url)
            }.show()
    }

    /** Google Maps when installed, otherwise the browser. */
    private fun openMapLink(url: String) {
        val link = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        try {
            startActivity(Intent(link).setPackage("com.google.android.apps.maps"))
        } catch (_: ActivityNotFoundException) {
            try { startActivity(link) } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, R.string.route_external_map_unavailable, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun renderRestArea(route: TripRoute, detail: Boolean) {
        val added = route.stops.firstOrNull { it.isRest }
        val canEdit = !savedMode || editingSaved
        val suggestion = if (added == null && canEdit) RestArea.suggest(route, allSpots) else null
        val proposed = suggestion?.stops?.firstOrNull { it.isRest }
        val controls = findViewById<View>(R.id.rest_controls)
        controls.visibility = if (!detail && (added != null || proposed != null)) View.VISIBLE else View.GONE
        if (controls.visibility == View.GONE) return
        findViewById<TextView>(R.id.rest_hint).text = if (suggestion != null && proposed != null) {
            getString(R.string.rest_suggestion, proposed.location.name, proposed.visitMinutes, duration(suggestion.totalMinutes))
        } else getString(R.string.rest_included, requireNotNull(added).location.name)
        findViewById<MaterialButton>(R.id.rest_toggle).apply {
            visibility = if (canEdit) View.VISIBLE else View.GONE
            setText(if (added != null) R.string.rest_remove else R.string.rest_add)
            setOnClickListener {
                if (savedTrips.state.value?.busy == true) return@setOnClickListener
                if (added != null) updateOrder(route, route.stops.filterNot { it.id == added.id })
                else if (suggestion != null) updateOrder(route, suggestion.stops)
            }
        }
    }

    private fun routeEstimateMethod(route: TripRoute): String {
        val method = getString(R.string.route_estimate_note)
        return if (route.stops.any { !it.feeKnown }) {
            method + "\n" + getString(R.string.online_budget_note)
        } else method
    }

    private fun effectiveTitle(): String = titleOverride.ifBlank {
        currentRoute?.let { TripTitle.suggest(it.stops, it.conditions.availableTime) } ?: getString(R.string.v2_name_default)
    }

    private fun previewTripText(stored: TripRoute) {
        val route = if (legacyEstimate) resolved(RoutePlanner.inOrder(stored.conditions, stored.stops)) ?: return
            else stored
        val text = buildList {
            add(effectiveTitle())
            add(getString(R.string.route_start, route.conditions.departure.name))
            add(route.conditions.departureEpochSeconds?.let { getString(R.string.v2_date, TripClock.format(it)) }
                ?: getString(R.string.v2_date_missing))
            route.stops.forEachIndexed { index, spot ->
                add(getString(R.string.v2_pass, index + 1, spot.location.name, spot.visitMinutes) +
                    if (spot.details?.mealMinutes != null) getString(R.string.route_meal_suffix) else "")
            }
            route.backAt()?.let {
                add(getString(R.string.route_return,
                    TripClock.clock(it, requireNotNull(route.conditions.departureEpochSeconds)), route.conditions.departure.name))
            }
            add(getString(R.string.v2_share_minutes, duration(route.totalMinutes)))
            add(getString(R.string.v2_share_budget, route.conditions.budgetTwd))
            add(getString(if (onlyTickets(route)) R.string.v2_total_tickets else R.string.v2_total_cost, route.knownCostTwd))
        }.joinToString("\n")
        MaterialAlertDialogBuilder(this).setTitle(R.string.v2_share_preview).setMessage(text)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.v2_share) { _, _ ->
                val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                try {
                    startActivity(Intent.createChooser(share, getString(R.string.v2_share)))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(this, R.string.v2_share_unavailable, Toast.LENGTH_SHORT).show()
                }
            }.show()
    }

    private fun markDirty() {
        val reset = savedInDraft
        savedInDraft = false
        dirty = true
        if (reset) savedTrips.resetSave()
    }

    private fun editText(title: Int, initial: String, numeric: Boolean, error: Int,
                         valid: (String) -> Boolean, onValue: (String) -> Unit) {
        val field = TextInputEditText(this).apply {
            setText(initial)
            inputType = if (numeric) android.text.InputType.TYPE_CLASS_NUMBER else android.text.InputType.TYPE_CLASS_TEXT
            setSingleLine()
            setSelection(text?.length ?: 0)
        }
        val dialog = MaterialAlertDialogBuilder(this).setTitle(title).setView(field)
            .setNegativeButton(android.R.string.cancel, null).setPositiveButton(android.R.string.ok, null).create()
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val value = field.text.toString().trim()
                if (!valid(value)) field.error = getString(error)
                else {
                    onValue(value)
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }

    private fun showStopMenu(anchor: View, route: TripRoute, index: Int, canEdit: Boolean) {
        val spot = route.stops[index]
        val menu = PopupMenu(this, anchor)
        fun addAction(label: Int, enabled: Boolean = true, action: () -> Unit) {
            menu.menu.add(label).apply {
                isEnabled = enabled
                setOnMenuItemClickListener {
                    if (savedTrips.state.value?.busy != true) action()
                    true
                }
            }
        }
        addAction(R.string.spot_photos) { openMapLink(ExternalMap.photos(spot)) }
        addAction(R.string.travel_open_stop_map) { openGoogleMaps(ExternalMap.navigate(spot.location)) }
        if (!canEdit) {
            menu.show()
            return
        }
        fun move(offset: Int) {
            val stops = route.stops.toMutableList()
            stops.add(index + offset, stops.removeAt(index))
            updateOrder(route, stops)
        }
        addAction(R.string.v2_up, index > 0) { move(-1) }
        addAction(R.string.v2_down, index < route.stops.lastIndex) { move(1) }
        addAction(R.string.v2_stay) {
            editText(R.string.v2_stay, spot.visitMinutes.toString(), true, R.string.v2_stay_invalid,
                { it.toIntOrNull()?.let { minutes -> minutes in 0..480 } == true }) { value ->
                updateOrder(route, route.stops.toMutableList().apply {
                    this[index] = spot.copy(visitMinutes = value.toInt(),
                        details = spot.details?.copy(estimatedStay = false, mealMinutes = null))
                })
            }
        }
        if (!spot.isRest && route.stops.none { it.id == "rest:" + spot.id }) {
            addAction(R.string.v2_rest_here) {
                val stops = route.stops.toMutableList()
                // A pause at an already selected stop has no second admission charge.
                stops.add(index + 1, spot.copy(id = "rest:" + spot.id, visitMinutes = 20,
                    admissionTwd = 0, feeKnown = true, details = spot.details?.copy(mealMinutes = null)))
                updateOrder(route, stops)
            }
        }
        addAction(R.string.v2_remove, route.stops.size > 1) {
            updateOrder(route, route.stops.filterNot { it.id == spot.id })
        }
        menu.show()
    }

    private fun updateOrder(route: TripRoute, stops: List<LocalAttraction>) {
        val calculated = resolved(RoutePlanner.inOrder(route.conditions, stops)) ?: return
        markDirty()
        draftOrder = stops
        selectedIds.clear()
        selectedIds.addAll(stops.filterNot { it.isRest }.map { it.id })
        selectedOnline.keys.retainAll(selectedIds)
        val root = findViewById<View>(R.id.planning_root)
        val y = root.scrollY
        showRoute(calculated)
        root.post { root.scrollTo(0, y) }
    }

    private fun resolved(result: RouteResult): TripRoute? = when (result) {
        is RouteResult.Ready -> result.route
        is RouteResult.ExceedsLimits -> result.route
        RouteResult.NoSelection -> null
    }

    private fun startSavedEdit() {
        val route = currentRoute ?: return
        if (!::bundled.isInitialized) {
            bundled = ViewModelProvider(this)[BundledAttractions::class.java]
            observeBundled()
        }
        editingSaved = true
        legacyEstimate = false
        dirty = false
        savedInDraft = false
        savedTrips.resetSave()
        setDeparture(route.conditions.departure)
        findViewById<RadioGroup>(R.id.time_choices).check(when (route.conditions.availableTime) {
            AvailableTime.TWO_HOURS -> R.id.time_two
            AvailableTime.HALF_DAY -> R.id.time_half
            AvailableTime.ONE_DAY -> R.id.time_day
        })
        // Reusing an old trip: a departure that has passed moves to the next sensible time.
        val past = route.conditions.departureEpochSeconds?.let { it < System.currentTimeMillis() / 60_000 * 60 } == true
        val conditions = if (past) route.conditions.copy(departureEpochSeconds = suggestedDepartureTime()) else route.conditions
        if (past) {
            markDirty()
            Toast.makeText(this, R.string.v2_date_moved, Toast.LENGTH_LONG).show()
        }
        departureTime = conditions.departureEpochSeconds
        explicitDepartureTime = departureTime != null
        updateDepartureTime()
        findViewById<ChipGroup>(R.id.budget_choices).check(R.id.budget_custom)
        findViewById<TextInputEditText>(R.id.custom_budget).setText(conditions.budgetTwd.toString())
        findViewById<TextInputEditText>(R.id.transport_cost).setText(conditions.transportCostTwd?.toString().orEmpty())
        findViewById<TextInputEditText>(R.id.meal_cost).setText(conditions.mealCostTwd?.toString().orEmpty())
        preferenceIds.forEach { (id, preference) -> findViewById<Chip>(id).isChecked = preference in conditions.preferences }
        draftOrder = route.stops
        selectedIds.clear()
        selectedIds.addAll(route.stops.filterNot { it.isRest }.map { it.id })
        selectedOnline.clear()
        route.stops.filter { it.id.startsWith(OnlineAttractions.PREFIX) }.associateByTo(selectedOnline) { it.id }
        resolved(RoutePlanner.inOrder(conditions, route.stops))?.let(::showRoute)
    }

    private fun showSavedList() {
        routeDetail = false
        usage.show("saved_trips")
        weatherPanel.cancel()
        findViewById<RouteMapView>(R.id.route_map).cancelLoading()
        showingRoute = false
        showingSpots = false
        renderPlanningChrome(null, showNavigation = true)
        findViewById<View>(R.id.conditions_panel).visibility = View.GONE
        findViewById<View>(R.id.spots_panel).visibility = View.GONE
        findViewById<View>(R.id.route_panel).visibility = View.GONE
        findViewById<View>(R.id.saved_trips_panel).visibility = View.VISIBLE
        setBackLabel(R.string.back_home)
        findViewById<View>(R.id.planning_root).scrollTo(0, 0)
    }

    private fun openSavedTrip(record: SavedTripRecord) {
        detailId = record.id
        val snapshot = record.snapshot
        titleOverride = snapshot.title
        legacyEstimate = !snapshot.outboundOnly
        val estimate = snapshot.estimate
        val timings = if (legacyEstimate) emptyList() else snapshot.legTravelMinutes?.let { legs ->
            snapshot.stops.zip(legs).map { (stop, leg) -> StopTiming(leg, stop.visitMinutes.toLong()) }
        } ?:
            resolved(RoutePlanner.inOrder(snapshot.conditions, snapshot.stops))?.timings.orEmpty()
        showRoute(TripRoute(snapshot.conditions, snapshot.stops, estimate.straightDistanceKm,
            estimate.travelMinutes, estimate.visitMinutes, estimate.admissionTwd, timings,
            if (legacyEstimate) 0 else TravelEstimate.returnMinutes(snapshot.conditions.departure, snapshot.stops)),
            estimate.methodDescription)
    }

    private fun renderSavedState(state: SavedTripViewModel.State) {
        if (accountId != SavedTripViewModel.activeAccountId(this) || state.message == R.string.trip_session_ended) {
            finish()
            return
        }
        if (!savedMode || editingSaved) {
            renderRouteSaveState(state)
            return
        }
        val records = state.records
        val detail = state.detail?.takeIf { it.id == detailId }
        if (detail != null) {
            if (!showingRoute) openSavedTrip(detail)
            renderRouteSaveState(state)
            return
        }
        if (detailId > 0 && records != null && !state.busy && state.detailRequest != detailId) {
            savedTrips.read(accountId, detailId)
            return
        }
        if (showingRoute) {
            detailId = 0
            showSavedList()
        }
        if (!state.busy && state.detailRequest == detailId) detailId = 0
        val status = when {
            state.busy -> R.string.processing
            state.message != null -> state.message
            records?.isEmpty() == true -> R.string.saved_trips_empty
            else -> null
        }
        findViewById<TextView>(R.id.saved_trips_status).text = status?.let { getString(it) }.orEmpty()
        findViewById<View>(R.id.retry_saved_trips).visibility =
            if (state.message == R.string.error_storage) View.VISIBLE else View.GONE
        findViewById<View>(R.id.saved_trips_start).isVisible = records?.isEmpty() == true && !state.busy
        findViewById<LinearLayout>(R.id.saved_trips_list).showTripCards(records.orEmpty(), !state.busy) { id ->
            detailId = id
            savedTrips.read(accountId, id)
        }
    }

    private fun renderRouteSaveState(state: SavedTripViewModel.State) {
        if (state.saved) {
            savedInDraft = true
            dirty = false
        }
        findViewById<MaterialButton>(R.id.save_trip).apply {
            isEnabled = !state.busy && !savedInDraft
            setText(if (savedInDraft) R.string.trip_saved_button else R.string.save_trip)
            setIconResource(if (savedInDraft) R.drawable.ic_check else R.drawable.ic_bookmark)
        }
        findViewById<View>(R.id.delete_trip).isEnabled = !state.busy
        findViewById<View>(R.id.edit_trip).isEnabled = !state.busy
        findViewById<View>(R.id.rename_trip).isEnabled = !state.busy
        val status = when {
            state.busy -> R.string.processing
            state.message != null -> state.message
            savedInDraft -> R.string.trip_saved
            else -> null
        }
        findViewById<TextView>(R.id.trip_save_status).apply {
            text = status?.let { getString(it) }.orEmpty()
            visibility = if (status == null) View.GONE else View.VISIBLE
            if (state.saved && isShown && savedTrips.takeSaveAnimation()) {
                playCompletionAnimation()
                showSavedMessage()
            }
        }
    }

    /** The status line can be off screen, so saving also answers at the bottom, next to the button. */
    private fun showSavedMessage() {
        Snackbar.make(findViewById(R.id.planning_insets), R.string.trip_saved_message, 7_000)
            .setAnchorView(R.id.planning_actions)
            .setActionTextColor(getColor(R.color.travel_secondary_container))
            .setAction(R.string.trip_saved_open) {
                startActivity(Intent(this, PlanningActivity::class.java).putExtra(EXTRA_SAVED_TRIPS, true))
                finish()
            }.show()
    }

    private fun goBack() {
        if (savedTrips.state.value?.busy == true) return
        hideKeyboard()
        if (showingRoute && routeDetail && (!savedMode || editingSaved)) {
            routeDetail = false
            currentRoute?.let { showRoute(it) }
            return
        }
        if (savedMode) {
            if (editingSaved && showingSpots) {
                showConditions()
                return
            }
            if (showingRoute || editingSaved) exitWithDraft {
                detailId = 0
                editingSaved = false
                dirty = false
                savedTrips.resetSave()
                showSavedList()
                savedTrips.state.value?.let { renderSavedState(it) }
            } else finish()
            return
        }
        if (showingRoute) {
            // A saved trip stays saved until something changes; markDirty() allows saving again.
            if (!savedInDraft) savedTrips.resetSave()
            val conditions = collectConditions(false)
            if (conditions != null) showSpots(conditions) else showConditions()
            return
        }
        if (!showingSpots) { exitWithDraft { finish() }; return }
        showConditions()
    }

    private fun exitWithDraft(exit: () -> Unit) {
        if (currentRoute != null && !showingSpots && !showingRoute &&
            collectConditions(false) != currentRoute?.conditions) dirty = true
        if (!dirty) exit()
        else MaterialAlertDialogBuilder(this).setMessage(R.string.v2_unsaved)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.v2_discard) { _, _ -> exit() }.show()
    }

    private fun showConditions() {
        routeDetail = false
        usage.show("conditions")
        weatherPanel.cancel()
        findViewById<RouteMapView>(R.id.route_map).cancelLoading()
        showingRoute = false
        showingSpots = false
        renderPlanningChrome(1)
        findViewById<View>(R.id.route_panel).visibility = View.GONE
        findViewById<View>(R.id.spots_panel).visibility = View.GONE
        findViewById<View>(R.id.saved_trips_panel).visibility = View.GONE
        findViewById<View>(R.id.conditions_panel).visibility = View.VISIBLE
        if (departureSearchOpen) renderDepartureSearch()
        setBackLabel(if (editingSaved) R.string.back_my_trips else R.string.back_home)
        findViewById<View>(R.id.planning_root).scrollTo(0, 0)
    }

    private fun hideKeyboard() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(findViewById<View>(R.id.planning_root).windowToken, 0)
        currentFocus?.clearFocus()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("route_detail", routeDetail)
        outState.putBoolean("optional_open", findViewById<View>(R.id.optional_panel)?.isVisible == true)
        if (!::weatherPanel.isInitialized) {
            super.onSaveInstanceState(outState)
            return
        }
        outState.putLong("draft_account", accountId)
        outState.putBoolean("pending_save", pendingSave)
        outState.putString("pending_favorite", pendingFavorite)
        outState.putLong("saved_detail", detailId)
        outState.putBoolean("draft_saved", savedInDraft)
        outState.putBoolean("v2_dirty", dirty)
        outState.putBoolean("v2_editing", editingSaved)
        outState.putString("v2_trip_title", titleOverride)
        currentRoute?.let { route ->
            if ((!savedMode || editingSaved) && draftOrder.isNotEmpty()) {
                val estimate = SavedRouteEstimate(route.straightDistanceKm, route.travelMinutes,
                    route.visitMinutes, route.admissionTwd, routeEstimateMethod(route))
                outState.putString("v2_draft_spots", SavedTripCodec.encode(SavedTripSnapshot(
                    route.conditions, draftOrder, estimate, outboundOnly = true)))
            }
        }
        outState.putString("online_query", onlineQuery)
        outState.putString("departure_query_submitted", departureQuery)
        outState.putBoolean("departure_search_open", departureSearchOpen)
        onlineDeparture?.let { departure ->
            outState.putBundle("online_departure", Bundle().apply {
                putString("name", departure.name)
                putDouble("lat", departure.latitude)
                putDouble("lon", departure.longitude)
            })
        }
        outState.putBundle("selected_online", Bundle().apply {
            selectedOnline.forEach { (id, spot) ->
                putString(id, SavedTripCodec.encodeSpot(spot))
            }
        })
        outState.putInt("departure", departureIndex)
        outState.putLong("departure_time", departureTime ?: -1)
        outState.putBoolean("departure_explicit", explicitDepartureTime)
        outState.putString("meal_cost", findViewById<TextInputEditText>(R.id.meal_cost).text.toString())
        outState.putInt("time", findViewById<RadioGroup>(R.id.time_choices).checkedRadioButtonId)
        outState.putInt("budget", findViewById<ChipGroup>(R.id.budget_choices).checkedChipId)
        outState.putString("custom", findViewById<TextInputEditText>(R.id.custom_budget).text.toString())
        outState.putString("transport_cost", findViewById<TextInputEditText>(R.id.transport_cost).text.toString())
        outState.putIntArray("preferences", preferenceIds.keys.filter { findViewById<Chip>(it).isChecked }.toIntArray())
        outState.putStringArrayList("selected", ArrayList(selectedIds))
        outState.putStringArrayList("expanded_spots", ArrayList(expandedSpotIds))
        outState.putBoolean("spots", showingSpots)
        outState.putBoolean("favorites_mode", favoritesMode)
        outState.putBoolean("route", showingRoute)
        outState.putString("query", findViewById<TextInputEditText>(R.id.spot_query).text.toString())
        super.onSaveInstanceState(outState)
    }

    private fun restoreDraft(state: Bundle) {
        routeDetail = state.getBoolean("route_detail")
        state.getString("v2_draft_spots")?.let { payload ->
            runCatching { SavedTripCodec.decode(payload) }.getOrNull()?.let { snapshot ->
                draftOrder = snapshot.stops
                currentRoute = resolved(RoutePlanner.inOrder(snapshot.conditions, draftOrder))
            }
        }
        onlineQuery = state.getString("online_query", "")
        departureQuery = state.getString("departure_query_submitted", "")
        state.getBundle("online_departure")?.let { stored ->
            stored.getString("name")?.let { name ->
                onlineDeparture = Departure(name, stored.getDouble("lat"), stored.getDouble("lon"))
            }
        }
        setDepartureSearchOpen(state.getBoolean("departure_search_open"))
        state.getBundle("selected_online")?.let { spots ->
            spots.keySet().forEach { id ->
                val payload = spots.getString(id) ?: return@forEach
                runCatching { SavedTripCodec.decodeSpot(payload) }.getOrNull()?.let { selectedOnline[id] = it }
            }
        }
        departureIndex = state.getInt("departure", -1)
        val departure = onlineDeparture ?: PlanningCatalog.departures.getOrNull(departureIndex)
        if (departure != null) {
            findViewById<MaterialAutoCompleteTextView>(R.id.departure_choice)
                .setText(departure.name, false)
        }
        findViewById<RadioGroup>(R.id.time_choices).check(state.getInt("time", R.id.time_half))
        findViewById<ChipGroup>(R.id.budget_choices).check(state.getInt("budget", R.id.budget_500))
        findViewById<TextInputEditText>(R.id.custom_budget).setText(state.getString("custom", ""))
        findViewById<TextInputEditText>(R.id.transport_cost).setText(state.getString("transport_cost", ""))
        findViewById<TextInputEditText>(R.id.meal_cost).setText(state.getString("meal_cost", ""))
        state.getIntArray("preferences")?.filter { it in preferenceIds }?.forEach { findViewById<Chip>(it).isChecked = true }
        selectedIds.addAll(state.getStringArrayList("selected").orEmpty())
        expandedSpotIds.addAll(state.getStringArrayList("expanded_spots").orEmpty())
        findViewById<TextInputEditText>(R.id.spot_query).setText(state.getString("query", ""))
        if (state.getBoolean("favorites_mode")) findViewById<RadioGroup>(R.id.spot_mode).check(R.id.mode_favorites)
        val missingBuiltIn = selectedIds.any { id -> id.startsWith("tw:") && draftOrder.none { it.id == id } }
        if (state.getBoolean("route") && missingBuiltIn && bundled.spots.value == null) {
            restoreRouteWhenLoaded = true
            collectConditions(false)?.let { showSpots(it) }
        } else if (state.getBoolean("route")) arrangeRoute()
        else if (state.getBoolean("spots")) collectConditions(false)?.let { showSpots(it) }
    }
}
