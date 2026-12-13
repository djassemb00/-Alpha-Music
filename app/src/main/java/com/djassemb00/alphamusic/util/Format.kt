package com.djassemb00.alphamusic.util

import java.util.Locale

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
