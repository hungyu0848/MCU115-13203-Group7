package com.example.wheretogo

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.textfield.TextInputEditText
import java.util.UUID

internal class ProfileFeedbackModel(private val app: Application) : AndroidViewModel(app) {
    data class State(val requestId: String? = null, val message: Int? = null, val savedRequestId: String? = null)

    val state = MutableLiveData(State())
    private val handler = Handler(Looper.getMainLooper())
    private var animatedRequestId: String? = null
    private val delayed = Runnable {
        val pending = state.value ?: return@Runnable
        if (pending.requestId != null) state.value = pending.copy(message = R.string.feedback_waiting)
    }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val requestId = state.value?.requestId ?: return
            if (intent.getStringExtra(FeedbackService.EXTRA_REQUEST) != requestId) return
            handler.removeCallbacks(delayed)
            val saved = intent.getBooleanExtra(FeedbackService.EXTRA_SAVED, false)
            state.value = if (saved) State(message = R.string.feedback_saved, savedRequestId = requestId)
            else State(message = R.string.error_storage)
        }
    }

    init {
        ContextCompat.registerReceiver(app, receiver, IntentFilter(FeedbackService.ACTION_COMPLETE),
            ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun save(feedback: String) {
        if (state.value?.requestId != null) return
        val requestId = UUID.randomUUID().toString()
        state.value = State(requestId)
        try {
            app.startService(Intent(app, FeedbackService::class.java)
                .putExtra(FeedbackService.EXTRA_REQUEST, requestId)
                .putExtra(FeedbackService.EXTRA_TEXT, feedback))
            handler.postDelayed(delayed, 20_000)
        } catch (_: IllegalStateException) {
            state.value = State(message = R.string.error_storage)
        }
    }

    fun takeSaveAnimation(requestId: String): Boolean {
        if (animatedRequestId == requestId) return false
        animatedRequestId = requestId
        return true
    }

    override fun onCleared() {
        handler.removeCallbacks(delayed)
        app.unregisterReceiver(receiver)
    }
}

class ProfileActivity : AppCompatActivity() {
    private val usage by lazy { PageUsage(this) }
    private var accountId = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        accountId = intent.getLongExtra(EXTRA_ACCOUNT_ID, -1L)
        if (!hasSession()) {
            finish()
            return
        }
        enableTravelEdgeToEdge()
        setContentView(R.layout.activity_profile)
        val navigation = findViewById<View>(R.id.travel_navigation)
        findViewById<View>(R.id.profile_root).applyTravelInsets { navigation.isVisible = !it }
        bindTravelNavigation(R.id.open_profile) { id ->
            when (id) {
                R.id.nav_home -> finish()
                R.id.my_trips -> startActivity(Intent(this, PlanningActivity::class.java)
                    .putExtra(PlanningActivity.EXTRA_SAVED_TRIPS, true)
                    .putExtra(PlanningActivity.EXTRA_FROM_PROFILE, true))
            }
        }
        usage.show("profile")
        val accountName = intent.getStringExtra(EXTRA_ACCOUNT).orEmpty()
        findViewById<TextView>(R.id.profile_account).apply {
            text = accountName
            contentDescription = getString(R.string.signed_in_account, accountName)
        }
        findViewById<View>(R.id.profile_trips).setOnClickListener {
            startActivity(Intent(this, PlanningActivity::class.java)
                .putExtra(PlanningActivity.EXTRA_SAVED_TRIPS, true)
                .putExtra(PlanningActivity.EXTRA_FROM_PROFILE, true))
        }
        val feedbackPanel = findViewById<View>(R.id.feedback_panel)
        val aboutPanel = findViewById<View>(R.id.about_panel)
        val usagePanel = findViewById<View>(R.id.usage_panel)
        usagePanel.isVisible = savedInstanceState?.getBoolean("usage_open") == true
        findViewById<View>(R.id.profile_usage).setOnClickListener {
            usagePanel.isVisible = !usagePanel.isVisible
            if (usagePanel.isVisible) loadUsage()
        }
        if (usagePanel.isVisible) loadUsage()
        feedbackPanel.isVisible = savedInstanceState?.getBoolean("feedback_open") == true
        aboutPanel.isVisible = savedInstanceState?.getBoolean("about_open") == true
        findViewById<View>(R.id.profile_feedback).setOnClickListener { feedbackPanel.isVisible = !feedbackPanel.isVisible }
        findViewById<View>(R.id.profile_about_row).setOnClickListener { aboutPanel.isVisible = !aboutPanel.isVisible }
        findViewById<TextView>(R.id.profile_version).text = getString(R.string.profile_version,
            packageManager.getPackageInfo(packageName, 0).versionName.orEmpty())
        findViewById<View>(R.id.profile_logout).setOnClickListener {
            if (hasSession()) setResult(RESULT_OK)
            finish()
        }
        val model = ViewModelProvider(this)[ProfileFeedbackModel::class.java]
        val feedback = findViewById<TextInputEditText>(R.id.feedback_text)
        val status = findViewById<TextView>(R.id.feedback_status)
        val save = findViewById<View>(R.id.feedback_save)
        model.state.observe(this) { state ->
            val busy = state.requestId != null
            save.isEnabled = !busy
            status.text = when {
                state.message != null -> getString(state.message)
                busy -> getString(R.string.processing)
                else -> ""
            }
            val completed = state.savedRequestId
            if (completed != null && model.takeSaveAnimation(completed)) status.playCompletionAnimation()
        }
        val address = getString(R.string.feedback_email_address)
        // Without an address the note only stays here, and the page says so.
        findViewById<View>(R.id.feedback_help).isVisible = address.isBlank()
        findViewById<View>(R.id.feedback_email).apply {
            isVisible = address.isNotBlank()
            setOnClickListener {
                val draft = feedback.text.toString().trim()
                if (draft.isEmpty()) feedback.error = getString(R.string.feedback_required) else sendEmail(address, draft)
            }
        }
        save.setOnClickListener {
            val draft = feedback.text.toString().trim()
            if (draft.isEmpty()) feedback.error = getString(R.string.feedback_required)
            else if (hasSession()) model.save(draft)
        }
    }

    private fun loadUsage() = ProjectRecords.summary(this) { summary ->
        runOnUiThread { if (!isDestroyed && summary != null) showUsage(summary) }
    }

    private fun showUsage(summary: UsageSummary) {
        fun show(id: Int, text: String) { findViewById<TextView>(id).text = text }
        show(R.id.usage_planned, getString(R.string.usage_planned_value, summary.planned, summary.automatic))
        show(R.id.usage_saved, getString(R.string.usage_times, summary.saved))
        show(R.id.usage_favorites, getString(R.string.usage_times, summary.favorites))
        show(R.id.usage_time, duration(summary.minutes))
        show(R.id.usage_page, getString(summary.longestPage?.let(PAGE_NAMES::get) ?: R.string.usage_none))
    }

    private fun sendEmail(address: String, draft: String) {
        val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_EMAIL, arrayOf(address))
            .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.feedback_email_subject)).putExtra(Intent.EXTRA_TEXT, draft)
        try { startActivity(mail) } catch (_: ActivityNotFoundException) {
            findViewById<TextView>(R.id.feedback_status).setText(R.string.feedback_email_unavailable)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("usage_open", findViewById<View>(R.id.usage_panel)?.isVisible == true)
        outState.putBoolean("feedback_open", findViewById<View>(R.id.feedback_panel)?.isVisible == true)
        outState.putBoolean("about_open", findViewById<View>(R.id.about_panel)?.isVisible == true)
    }

    override fun onResume() {
        super.onResume()
        if (hasSession()) usage.resume() else finish()
    }

    override fun onPause() {
        usage.pause()
        super.onPause()
    }

    override fun onStop() {
        findViewById<View>(R.id.feedback_status)?.cancelCompletionAnimation()
        super.onStop()
    }

    private fun hasSession() = accountId > 0 && accountId == SavedTripViewModel.activeAccountId(this)

    companion object {
        private val PAGE_NAMES = mapOf("home" to R.string.page_home, "login" to R.string.page_login,
            "register" to R.string.page_register, "conditions" to R.string.page_conditions,
            "spots" to R.string.page_spots, "route" to R.string.page_route,
            "saved_trips" to R.string.page_saved_trips, "saved_trip_detail" to R.string.page_saved_trip_detail,
            "weather" to R.string.page_weather, "profile" to R.string.page_profile)
        const val EXTRA_ACCOUNT = "profile_account_label"
        const val EXTRA_ACCOUNT_ID = "profile_account_id"
    }
}
