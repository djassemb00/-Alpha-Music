package com.djassemb00.alphamusic.util

import java.util.Locale

/** Compact play-count label: `999`, `12.4K`, `3.1M`… ("" when <= 0). */
fun formatPlayCount(count: Long): String {
    if (count <= 0) return ""
    fun trim(value: Double): String {
        val s = String.format(Locale.US, "%.1f", value)
        return if (s.endsWith(".0")) s.dropLast(2) else s
    }
    return when {
        count < 1_000 -> count.toString()
        count < 1_000_000 -> trim(count / 1_000.0) + "K"
        else -> trim(count / 1_000_000.0) + "M"
    }
}

/** Formats milliseconds as `m:ss` or `h:mm:ss`. */
fun formatTime(positionMs: Long, durationMs: Long = positionMs): String {
    val totalSeconds = (if (positionMs < 0) 0L else positionMs) / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
