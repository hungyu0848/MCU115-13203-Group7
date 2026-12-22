package com.example.wheretogo

import android.content.Context

/** "45 分鐘", "2 小時" or "2 小時 28 分". */
internal fun Context.duration(minutes: Long): String = when {
    minutes < 60 -> getString(R.string.duration_minutes, minutes)
    minutes % 60 == 0L -> getString(R.string.duration_hours, minutes / 60)
    else -> getString(R.string.duration_hours_minutes, minutes / 60, minutes % 60)
}
