package com.example.wheretogo

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

internal fun View.applyTravelInsets(onKeyboardVisibility: (Boolean) -> Unit = {}) {
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
        view.updatePadding(left = bars.left, top = bars.top, right = bars.right,
            bottom = maxOf(bars.bottom, keyboard.bottom))
        onKeyboardVisibility(insets.isVisible(WindowInsetsCompat.Type.ime()))
        insets
    }
    ViewCompat.requestApplyInsets(this)
}
