package com.djassemb00.alphamusic.data.model

import android.net.Uri

/**
 * A single audio file found on the device (via MediaStore).
 */
data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uri: Uri,
    val artworkUri: Uri?,
    /** Genre tags from MediaStore, used by the mood filter chips. */
    val genres: List<String> = emptyList(),
) {
    val mediaId: String get() = id.toString()
}

/**
 * An internet radio / stream station.
 */
data class Stream(
    val id: Long,
    val name: String,
    val url: String,
    val isPreset: Boolean,
)
