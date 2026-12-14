package com.djassemb00.alphamusic.data.repository

import com.djassemb00.alphamusic.data.model.LiveSong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Online song catalog (Audius) for live/internet playback.
 *
 * No API key required — only an `app_name` identifier. The repository
 * falls back between several public discovery providers on failure.
 */
class LiveMusicRepository {

    /** Trending songs, shown when no search query is entered. */
    suspend fun trending(): List<LiveSong> = withContext(Dispatchers.IO) {
        fetch("/v1/tracks/trending?app_name=$APP_NAME&limit=30")
    }

    /** Full-text search over the catalog. */
    suspend fun search(query: String): List<LiveSong> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        fetch("/v1/tracks/search?query=$encoded&app_name=$APP_NAME&limit=30")
    }

    /** All public tracks by one Audius artist (artist page). */
    suspend fun artistTracks(artistId: String): List<LiveSong> = withContext(Dispatchers.IO) {
        fetch("/v1/users/$artistId/tracks?app_name=$APP_NAME&limit=50")
    }

    private fun fetch(path: String): List<LiveSong> {
        var lastError: Exception? = null
        for (host in HOSTS) {
            try {
                val connection = URL(host + path).openConnection() as HttpURLConnection
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                connection.setRequestProperty("User-Agent", "AlphaMusic/1.0")
                try {
                    val code = connection.responseCode
                    if (code !in 200..299) throw IllegalStateException("HTTP $code")
                    val body = connection.inputStream.bufferedReader().readText()
                    return parse(body, host)
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Live music service unreachable")
    }

    /** Parses a `{data:[…]}` catalog response; internal for unit tests. */
    internal fun parse(body: String, host: String): List<LiveSong> {
        val data = JSONObject(body).getJSONArray("data")
        val songs = ArrayList<LiveSong>(data.length())
        for (i in 0 until data.length()) {
            val track = data.getJSONObject(i)
            if (!track.optBoolean("is_streamable", true)) continue
            val title = track.optString("title").trim()
            if (title.isEmpty()) continue
            val artwork = track.optJSONObject("artwork")
            val artworkUrl = artwork?.optString("480x480")?.takeIf { it.isNotBlank() }
                ?: artwork?.optString("150x150")?.takeIf { it.isNotBlank() }
            val id = track.getString("id")
            songs += LiveSong(
                id = id,
                title = title,
                artist = track.optJSONObject("user")?.optString("name")
                    .orEmpty()
                    .ifBlank { "—" },
                durationMs = track.optLong("duration", 0L) * 1000L,
                artworkUrl = artworkUrl,
                streamUrl = "$host/v1/tracks/$id/stream?app_name=$APP_NAME",
                artistId = track.optJSONObject("user")?.optString("id")
                    ?.takeIf { it.isNotBlank() },
                playCount = track.optLong("play_count", 0L),
                isDownloadable = track.optBoolean("is_downloadable", true),
            )
        }
        return songs
    }

    companion object {
        private const val APP_NAME = "AlphaMusic"
        private val HOSTS = listOf(
            "https://discoveryprovider.audius.co",
            "https://discoveryprovider2.audius.co",
            "https://discoveryprovider3.audius.co",
        )
    }
}
