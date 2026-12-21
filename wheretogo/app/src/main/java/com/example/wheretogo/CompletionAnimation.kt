package com.example.wheretogo

import android.animation.ValueAnimator
import android.os.Build
import android.provider.Settings
import android.view.View

internal fun View.playCompletionAnimation() {
    if (!isShown || !isAttachedToWindow) return
    val enabled = if (Build.VERSION.SDK_INT >= 26) ValueAnimator.areAnimatorsEnabled()
    else Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    if (!enabled) return

    cancelCompletionAnimation()
    alpha = 0.35f
    translationY = 6f * resources.displayMetrics.density
    animate().alpha(1f).translationY(0f).setDuration(260L).start()
}

internal fun View.cancelCompletionAnimation() {
    animate().cancel()
    alpha = 1f
    translationY = 0f
}
