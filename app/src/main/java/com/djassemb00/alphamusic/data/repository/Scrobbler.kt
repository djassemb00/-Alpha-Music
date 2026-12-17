package com.djassemb00.alphamusic.data.repository

import android.util.Log
import com.djassemb00.alphamusic.playback.PlaybackUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * ListenBrainz scrobbler (R34).
 *
 * Sends `playing_now` when a new track starts and submits a `single`
 * scrobble for the previous track once it reached ≥50% of its duration
 * or ≥4 minutes — the usual scrobbler heuristic. Everything is
 * fire-and-forget on the IO dispatcher: scrobbling must never disturb
 * playback, and any network/API failure is logged and dropped.
 *
 * The token is mirrored from the settings by the playback service; with
 * a blank token the object is completely inert.
 */
object Scrobbler : CoroutineScope by CoroutineScope(SupervisorJob() + Dispatchers.IO) {

    private const val TAG = "Scrobbler"
    private const val API = "https://api.listenbrainz.org/1"
    private const val MIN_MS = 240_000L
    private const val SEP = "\u0001"

    @Volatile
    var token: String = ""

    private var lastKey: String? = null
    private var lastDurationMs: Long = 0L
    private var maxPosMs: Long = 0L

    /**
     * Called from [com.djassemb00.alphamusic.playback.PlayerController] on every
     * state emission (song change, position tick, disconnect).
     */
    @Synchronized
    fun observe(state: PlaybackUiState) {
        val title = state.title
        val artist = state.artist.orEmpty()
        if (title.isNullOrBlank()) {
            flush()
            lastKey = null
            maxPosMs = 0L
            lastDurationMs = 0L
            return
        }
        val key = artist + SEP + title
        if (key != lastKey) {
            flush()
            lastKey = key
            maxPosMs = state.positionMs.coerceAtLeast(0L)
            lastDurationMs = state.durationMs
            if (token.isNotBlank() || LibreFm.sessionKey.isNotBlank()) {
                submit(track = title, artist = artist, listenedAt = null)
            }
        } else if (state.positionMs > maxPosMs) {
            maxPosMs = state.positionMs
        }
    }

    /** Submits the previous track if it qualified; resets the window. */
    private fun flush() {
        val key = lastKey ?: return
        val qualifies = maxPosMs >= MIN_MS ||
            (lastDurationMs > 0 && maxPosMs * 2 >= lastDurationMs)
        if (qualifies && (token.isNotBlank() || LibreFm.sessionKey.isNotBlank())) {
            val artist = key.substringBefore(SEP)
            val title = key.substringAfter(SEP, "")
            if (title.isNotBlank()) {
                submit(
                    track = title,
                    artist = artist,
                    listenedAt = System.currentTimeMillis() / 1000L,
                )
            }
        }
        maxPosMs = 0L
        lastDurationMs = 0L
    }

    /** Fire-and-forget POST; [listenedAt] null → playing_now, else a scrobble. */
    private fun submit(track: String, artist: String, listenedAt: Long?) {
        if (LibreFm.sessionKey.isNotBlank()) {
            launch {
                try {
                    LibreFm.submit(track, artist, listenedAt)
                } catch (e: Throwable) {
                    Log.w(TAG, "libre.fm failed: ${e.message}")
                }
            }
        }
        val tk = token
        if (tk.isBlank()) return
        launch {
            try {
                val metadata = JSONObject()
                    .put("track_name", track)
                    .put("artist_name", artist)
                val listen = JSONObject().put("track_metadata", metadata)
                if (listenedAt != null) listen.put("listened_at", listenedAt)
                val body = JSONObject()
                    .put("listen_type", if (listenedAt == null) "playing_now" else "single")
                    .put("listen", listen)
                val path = if (listenedAt == null) "/playing-now" else "/listens"
                val connection = URL(API + path).openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                connection.doOutput = true
                connection.setRequestProperty("Authorization", "Token $tk")
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("User-Agent", "AlphaMusic/1.0")
                try {
                    connection.outputStream.use {
                        it.write(body.toString().toByteArray(Charsets.UTF_8))
                    }
                    val code = connection.responseCode
                    if (code !in 200..299) {
                        Log.w(TAG, "ListenBrainz HTTP $code for $track")
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (e: Throwable) {
                Log.w(TAG, "scrobble failed: ${e.message}")
            }
        }
    }
}
