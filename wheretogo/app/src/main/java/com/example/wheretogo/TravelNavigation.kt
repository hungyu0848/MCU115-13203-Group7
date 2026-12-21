package com.example.wheretogo

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.widget.TextView
import androidx.annotation.IdRes

internal fun Activity.bindTravelNavigation(@IdRes current: Int, navigate: (Int) -> Unit) {
    for (id in listOf(R.id.nav_home, R.id.my_trips, R.id.open_profile)) {
        val tab = findViewById<TextView>(id)
        tab.isSelected = id == current
        if (tab.isSelected) tab.setTypeface(tab.typeface, Typeface.BOLD)
        tab.setOnClickListener { if (id != current) navigate(id) }
    }
}

internal fun Activity.returnToHome(openProfile: Boolean = false) {
    startActivity(Intent(this, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .putExtra(MainActivity.EXTRA_OPEN_PROFILE, openProfile))
}
