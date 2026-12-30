package com.agon.app.ui

import java.text.DateFormat
import java.util.Date
import java.util.Locale

fun splitBytes(bytes: Long): Pair<String, String> {
    if (bytes < 1024) return bytes.coerceAtLeast(0).toString() to "B"
    var value = bytes.toDouble()
    var unit = -1
    while (value >= 1000 && unit < 3) {
        value /= 1024
        unit++
    }
    val digits = if (value >= 100 || unit == 0) 0 else 1
    return String.format(Locale.getDefault(), "%.${digits}f", value) to listOf("KB", "MB", "GB", "TB")[unit]
}

fun formatBytes(bytes: Long): String = if (bytes < 0) "unknown size" else splitBytes(bytes).let { "${it.first} ${it.second}" }

fun formatSpeed(bytes: Long): String = "${formatBytes(bytes.coerceAtLeast(0))}/s"

fun formatDuration(seconds: Long): String = when {
    seconds < 0 -> "Unknown"
    seconds < 60 -> "$seconds s"
    seconds < 3600 -> "${seconds / 60} min" + if (seconds < 600) " ${seconds % 60} s" else ""
    seconds < 86_400 -> "${seconds / 3600} h ${seconds % 3600 / 60} min"
    else -> "${seconds / 86_400} d ${seconds % 86_400 / 3600} h"
}

fun formatDate(millis: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
