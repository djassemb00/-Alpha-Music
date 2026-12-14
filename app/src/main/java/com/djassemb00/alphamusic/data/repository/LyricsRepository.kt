package com.djassemb00.alphamusic.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** One timed lyric line parsed from an LRC file. */
data class LyricLine(val timeMs: Long, val text: String)

/**
 * Lyrics for a song: [lines] when synced (timed) lyrics exist,
 * otherwise plain text in [plain].
 */
data class Lyrics(
    val lines: List<LyricLine>,
    val plain: String?,
) {
    val isSynced: Boolean get() = lines.isNotEmpty()
}

/**
 * Lyrics lookup via lrclib.net — a free, open lyrics API that needs
 * no API key. Results are cached per media id for the process lifetime.
 */
class LyricsRepository {

    private val cache = LinkedHashMap<String, Lyrics?>()

    suspend fun lyricsFor(
        mediaId: String,
        title: String,
        artist: String,
        durationMs: Long,
    ): Lyrics? {
        synchronized(cache) { cache[mediaId] }?.let { return it }
        val result = withContext(Dispatchers.IO) { fetch(title, artist, durationMs) }
        synchronized(cache) { cache[mediaId] = result }
        return result
    }

    private fun fetch(title: String, artist: String, durationMs: Long): Lyrics? {
        if (title.isBlank()) return null

        // 1) Exact lookup by artist + title (duration helps disambiguate).
        runCatching {
            val durationSec = if (durationMs > 0) (durationMs / 1000).toInt() else null
            val url = buildString {
                append("https://lrclib.net/api/get?artist_name=")
                append(URLEncoder.encode(artist.trim(), "UTF-8"))
                append("&track_name=")
                append(URLEncoder.encode(title.trim(), "UTF-8"))
                durationSec?.let { append("&duration=$it") }
            }
            httpGet(url)?.let { return parse(it) }
        }

        // 2) Fallback: free-text search — "title artist" first, then the
        // title alone, preferring a result whose title matches the song.
        val queries = listOf("$title $artist".trim(), title.trim())
            .distinct()
            .filter { it.isNotEmpty() }
        for (query in queries) {
            searchBestMatch(query, title)?.let { return it }
        }
        return null
    }

    /**
     * One lrclib search pass: returns the first result whose title matches
     * [wantedTitle], otherwise the first result that has any lyrics.
     */
    private fun searchBestMatch(query: String, wantedTitle: String): Lyrics? = runCatching {
        val q = URLEncoder.encode(query, "UTF-8")
        val body = httpGet("https://lrclib.net/api/search?q=$q") ?: return null
        val results = JSONObject(body).getJSONArray("results")
        val wanted = wantedTitle.trim().lowercase()
        var firstWithLyrics: Lyrics? = null
        for (i in 0 until results.length()) {
            val track = results.getJSONObject(i)
            if (track.optString("syncedLyrics").isBlank() &&
                track.optString("plainLyrics").isBlank()
            ) {
                continue
            }
            val candidate = parse(track.toString()) ?: continue
            val trackTitle = track.optString("title").trim().lowercase()
            val matches = wanted.isNotEmpty() &&
                (trackTitle == wanted ||
                    trackTitle.contains(wanted) ||
                    wanted.contains(trackTitle))
            if (matches) return candidate
            if (firstWithLyrics == null) firstWithLyrics = candidate
        }
        firstWithLyrics
    }.getOrNull()

    private fun httpGet(url: String): String? {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        connection.setRequestProperty("User-Agent", "AlphaMusic/1.0")
        try {
            if (connection.responseCode !in 200..299) return null
            return connection.inputStream.bufferedReader().readText()
        } finally {
            connection.disconnect()
        }
    }

    private fun parse(body: String): Lyrics? {
        val json = JSONObject(body)
        val synced = json.optString("syncedLyrics").takeIf { it.isNotBlank() }
        val plain = json.optString("plainLyrics").takeIf { it.isNotBlank() }
        val lines = synced?.let(::parseLrc).orEmpty()
        return when {
            lines.isNotEmpty() -> Lyrics(lines, plain)
            plain != null -> Lyrics(emptyList(), plain)
            else -> null
        }
    }

    companion object {
        private val TIME_TAG = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?\]""")

        /** Parses LRC content into time-sorted lines (metadata tags skipped). */
        fun parseLrc(lrc: String): List<LyricLine> = lrc.lineSequence()
            .mapNotNull { raw ->
                val match = TIME_TAG.find(raw) ?: return@mapNotNull null
                val minutes = match.groupValues[1].toLong()
                val seconds = match.groupValues[2].toLong()
                val fraction = match.groupValues[3]
                val millis = when {
                    fraction.isEmpty() -> 0L
                    fraction.length == 2 -> fraction.toLong() * 10L
                    else -> fraction.padEnd(3, '0').toLong()
                }
                val text = raw.substring(match.range.last + 1).trim()
                LyricLine(minutes * 60_000L + seconds * 1_000L + millis, text)
            }
            .sortedBy { it.timeMs }
            .toList()
    }
}
