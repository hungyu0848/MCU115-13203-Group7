package com.example.wheretogo

import android.graphics.Color
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

internal fun ComponentActivity.enableTravelEdgeToEdge() {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, getColor(R.color.travel_background))
    )
}

internal fun View.applyTravelInsets(padTop: Boolean = true, onKeyboardVisibility: (Boolean) -> Unit = {}) {
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
        view.updatePadding(left = bars.left, top = if (padTop) bars.top else 0, right = bars.right,
            bottom = maxOf(bars.bottom, keyboard.bottom))
        onKeyboardVisibility(insets.isVisible(WindowInsetsCompat.Type.ime()))
        insets
    }
    ViewCompat.requestApplyInsets(this)
}
