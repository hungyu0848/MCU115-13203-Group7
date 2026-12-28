package com.mlkit.example.internal

import android.content.Intent

/** 入口畫面上的一個選項：標題、說明，以及點選後要開啟的畫面。 */
data class Choice(val title: String, val description: String, val launchIntent: Intent)
