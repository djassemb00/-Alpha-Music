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
    /** When the file was added (MediaStore DATE_ADDED, ms), for sorting. */
    val dateAdded: Long = 0L,
    /** When the file last changed (DATE_MODIFIED, ms) — analysis cache key. */
    val dateModified: Long = 0L,
    /** Raw filename (DISPLAY_NAME) — input for the analysis engine. */
    val displayName: String = "",
    /** File size in bytes — quality and duplicate signals. */
    val sizeBytes: Long = 0L,
    /** Track number from MediaStore (0 when unknown). */
    val track: Int = 0,
    /** Reported or estimated bitrate in kbps (0 when unknown). */
    val bitrateKbps: Int = 0,
) {
    val mediaId: String get() = id.toString()
}

/**
 * A song from the online (live) catalog — streamed directly over HTTPS.
 */
data class LiveSong(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val artworkUrl: String?,
    val streamUrl: String,
    /** Audius user id of the artist — enables the artist page. */
    val artistId: String? = null,
    /** Audius play count, used by the "top played worldwide" section. */
    val playCount: Long = 0L,
    /** Whether Audius allows downloading this track (#14). */
    val isDownloadable: Boolean = true,
) {
    val mediaId: String get() = "live-$id"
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
