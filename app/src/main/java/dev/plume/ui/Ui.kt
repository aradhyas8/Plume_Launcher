package dev.plume.ui

import android.content.Context

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()
