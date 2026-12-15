package com.djassemb00.alphamusic.data.repository

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

/** One timed lyric line parsed from an LRC file. */
data class LyricLine(val timeMs: Long, val text: String)

/**
 * Lyrics for a song: [lines] when synced (timed) lyrics exist,
 * otherwise plain text in [plain]. [manual] marks lyrics the user
 * pasted themselves — they are never overwritten by network results.
 */
data class Lyrics(
    val lines: List<LyricLine>,
    val plain: String?,
    val manual: Boolean = false,
) {
    val isSynced: Boolean get() = lines.isNotEmpty()
}

/**
 * Lyrics lookup with three layers of enrichment:
 *
 * 1. **lrclib.net** (primary, synced) with smarter matching: titles are
 *    cleaned of "Official Video"/feat./parentheticals and search results
 *    are scored by title + duration closeness.
 * 2. **lyrics.ovh** (fallback, plain) when lrclib finds nothing.
 * 3. **Permanent on-disk cache** plus **manual lyrics** the user can
 *    paste from the player — both survive restarts and work offline.
 */
class LyricsRepository(context: Context) {

    private val cacheFile = File(context.applicationContext.filesDir, "lyrics_cache.json")

    /** mediaId -> cached entry (manual + fetched), persisted to disk. */
    private val cache = LinkedHashMap<String, CacheEntry>()

    init {
        runCatching {
            if (cacheFile.exists()) {
                val root = JSONObject(cacheFile.readText())
                for (key in root.keys()) {
                    val o = root.getJSONObject(key)
                    val lines = o.optJSONArray("l")?.let { array ->
                        (0 until array.length()).map { i ->
                            val line = array.getJSONObject(i)
                            LyricLine(line.optLong("t"), line.optString("x"))
                        }
                    }.orEmpty()
                    cache[key] = CacheEntry(
                        lines = lines,
                        plain = o.optString("p").takeIf { it.isNotBlank() },
                        manual = o.optBoolean("m", false),
                    )
                }
            }
        }
    }

    suspend fun lyricsFor(
        mediaId: String,
        title: String,
        artist: String,
        durationMs: Long,
    ): Lyrics? {
        synchronized(cache) { cache[mediaId] }?.let { return it.toLyrics() }
        val result = withContext(Dispatchers.IO) { fetch(title, artist, durationMs) }
        if (result != null) {
            store(mediaId, CacheEntry(result.lines, result.plain, manual = false))
        }
        return result
    }

    /**
     * Saves lyrics typed by the user for [mediaId]; LRC timestamps are
     * detected and kept, otherwise the text is stored as plain lyrics.
     * Never overwritten by later network lookups.
     */
    suspend fun saveManual(mediaId: String, text: String): Lyrics = withContext(Dispatchers.IO) {
        val lyrics = parseManual(text)
        store(
            mediaId,
            CacheEntry(lyrics.lines, lyrics.plain, manual = true),
        )
        lyrics
    }

    // ------------------------------------------------------------- fetch

    private fun fetch(title: String, artist: String, durationMs: Long): Lyrics? {
        val cleanTitle = cleanQuery(title)
        val cleanArtist = cleanQuery(artist)
        if (cleanTitle.isEmpty()) return null
        val durationSec = if (durationMs > 0) (durationMs / 1000).toInt() else null

        // 1) Exact lookups: cleaned strings first, then the raw ones when
        //    they differ (lrclib's /api/get is strict about spelling).
        val titleVariants = listOf(cleanTitle, title.trim()).filter { it.isNotEmpty() }.distinct()
        val artistVariants = listOf(cleanArtist, artist.trim()).filter { it.isNotEmpty() }.distinct()
        for (t in titleVariants) {
            for (a in artistVariants) {
                runCatching {
                    val url = buildString {
                        append("https://lrclib.net/api/get?artist_name=")
                        append(URLEncoder.encode(a, "UTF-8"))
                        append("&track_name=")
                        append(URLEncoder.encode(t, "UTF-8"))
                        durationSec?.let { append("&duration=$it") }
                    }
                    httpGet(url)?.let { body -> parse(body)?.let { return it } }
                }
            }
        }

        // 2) Free-text search with title + duration scoring.
        val queries = listOf("$cleanTitle $cleanArtist".trim(), cleanTitle, title.trim())
            .filter { it.isNotEmpty() }
            .distinct()
        for (query in queries) {
            searchBestMatch(query, cleanTitle, durationMs)?.let { return it }
        }

        // 3) Fallback source: lyrics.ovh (plain text, keyless).
        if (artist.isNotBlank()) {
            runCatching {
                val a = URLEncoder.encode(artist.trim(), "UTF-8").replace("+", "%20")
                val t = URLEncoder.encode(cleanTitle, "UTF-8").replace("+", "%20")
                httpGet("https://api.lyrics.ovh/v1/$a/$t")?.let { body ->
                    parseOvh(body)?.let { return it }
                }
            }
        }
        return null
    }

    /**
     * One lrclib search pass, scoring every result by normalized title
     * match and how close its duration is to the real song.
     */
    private fun searchBestMatch(
        query: String,
        wantedTitle: String,
        durationMs: Long,
    ): Lyrics? = runCatching {
        val q = URLEncoder.encode(query, "UTF-8")
        val body = httpGet("https://lrclib.net/api/search?q=$q") ?: return null
        val results = JSONObject(body).getJSONArray("results")
        val wanted = cleanQuery(wantedTitle)
        val wantedSec = durationMs / 1000
        var best: Lyrics? = null
        var bestScore = 0
        var firstWithLyrics: Lyrics? = null
        for (i in 0 until results.length()) {
            val track = results.getJSONObject(i)
            if (track.optString("syncedLyrics").isBlank() &&
                track.optString("plainLyrics").isBlank()
            ) {
                continue
            }
            val candidate = parse(track.toString()) ?: continue
            if (firstWithLyrics == null) firstWithLyrics = candidate

            var score = 0
            val trackTitle = cleanQuery(track.optString("title"))
            when {
                trackTitle.isEmpty() -> Unit
                trackTitle == wanted -> score += 6
                wanted.isNotEmpty() &&
                    (trackTitle.contains(wanted) || wanted.contains(trackTitle)) -> score += 4
            }
            val duration = track.optLong("duration", -1L)
            if (wantedSec > 0 && duration > 0) {
                val diff = abs(duration - wantedSec)
                score += when {
                    diff <= 2 -> 4
                    diff <= 5 -> 3
                    diff <= 10 -> 1
                    else -> 0
                }
            }
            if (score > bestScore) {
                bestScore = score
                best = candidate
            }
        }
        if (bestScore >= 4) best else firstWithLyrics
    }.getOrNull()

    // ------------------------------------------------------------ parsing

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

    // ------------------------------------------------------ disk storage

    private data class CacheEntry(
        val lines: List<LyricLine>,
        val plain: String?,
        val manual: Boolean,
    ) {
        fun toLyrics(): Lyrics = Lyrics(lines, plain, manual)
    }

    private fun store(mediaId: String, entry: CacheEntry) {
        synchronized(cache) {
            cache[mediaId] = entry
            while (cache.size > MAX_ENTRIES) {
                val eldest = cache.keys.firstOrNull() ?: break
                cache.remove(eldest)
            }
            runCatching {
                val root = JSONObject()
                for ((key, value) in cache) {
                    val o = JSONObject()
                    if (value.plain != null) o.put("p", value.plain)
                    if (value.lines.isNotEmpty()) {
                        val array = JSONArray()
                        for (line in value.lines) {
                            array.put(JSONObject().put("t", line.timeMs).put("x", line.text))
                        }
                        o.put("l", array)
                    }
                    o.put("m", value.manual)
                    root.put(key, o)
                }
                cacheFile.writeText(root.toString())
            }
        }
    }

    companion object {
        private const val MAX_ENTRIES = 400
        private val TIME_TAG = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

        /** Parses a `{lyrics:"…"}` response from lyrics.ovh; for tests. */
        internal fun parseOvh(body: String): Lyrics? {
            val text = JSONObject(body).optString("lyrics").takeIf { it.isNotBlank() }
                ?: return null
            return Lyrics(emptyList(), text)
        }

        /**
         * Strips noise from a title/artist before matching: parentheticals,
         * feat. credits, "official video/audio" markers and punctuation.
         * For tests.
         */
        internal fun cleanQuery(text: String): String = text
            .replace(Regex("""\[[^\[\]]*\]"""), " ")
            .replace(Regex("""\([^()]*\)"""), " ")
            .replace(Regex("""\b(?:feat|ft|featuring|with)\.?\s+.*$"""), " ")
            .replace(
                Regex("""\b(?:official\s+(?:video|audio|lyric\s+video)|lyric\s+video|lyrics?|audio|remix|live)\b"""),
                " ",
            )
            .replace(Regex("""[-–—|:,.'"!?]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .lowercase()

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

        /** Turns pasted text into [Lyrics], keeping LRC tags if present. */
        fun parseManual(text: String): Lyrics {
            val trimmed = text.trim()
            val lines = parseLrc(trimmed)
            return if (lines.isNotEmpty()) {
                Lyrics(lines, null, manual = true)
            } else {
                Lyrics(emptyList(), trimmed, manual = true)
            }
        }
    }
}
