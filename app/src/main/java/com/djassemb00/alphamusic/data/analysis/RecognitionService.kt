package com.djassemb00.alphamusic.data.analysis

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** One parsed iTunes search candidate (R20). */
data class RecognitionCandidate(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val genre: String = "",
    val artworkUrl: String = "",
    val durationMs: Long = 0L,
)

/** Confidence tier for a scored candidate. */
enum class RecognitionTier { HIGH, MEDIUM, LOW }

/**
 * Keyless metadata recognition via the iTunes Search API (R20).
 * Scoring and JSON parsing are pure so unit tests never touch the
 * network; [search] is the only HTTP entry point.
 */
object RecognitionService {

    /** Scores ≥9 are safe for one-tap batch rename; 6–8 need review. */
    const val HIGH_THRESHOLD = 9
    const val MED_THRESHOLD = 6

    private const val ENDPOINT = "https://itunes.apple.com/search"
    private const val USER_AGENT = "AlphaMusic/1.0"

    fun tierFor(score: Int): RecognitionTier = when {
        score >= HIGH_THRESHOLD -> RecognitionTier.HIGH
        score >= MED_THRESHOLD -> RecognitionTier.MEDIUM
        else -> RecognitionTier.LOW
    }

    /**
     * Deferral rule (R20): look a song up only when we are online and no
     * result has been stored yet for the current file.
     */
    fun needsRecognition(recognizedAt: Long, isOnline: Boolean): Boolean =
        isOnline && recognizedAt == 0L

    /**
     * Network gate for lookups (R23): online, and Wi-Fi-only mode also
     * blocks recognition on metered (mobile-data) networks.
     */
    fun recognitionAllowed(
        isOnline: Boolean,
        wifiOnly: Boolean,
        isMetered: Boolean,
    ): Boolean = isOnline && (!wifiOnly || !isMetered)

    /** Builds the lookup term: cleaned title first, artist when known. */
    fun buildQuery(title: String, artist: String): String {
        val t = SongAnalyzer.normalize(title)
        val a = SongAnalyzer.normalize(artist)
        return listOf(t, a).filter { it.isNotBlank() }.joinToString(" ").trim()
    }

    /**
     * Scores one candidate against the local song: exact title +6,
     * contained title +4, matching artist +3, duration ±2s +4 / ±5s +3 /
     * ±10s +1, shared genre +1 (max 14).
     */
    fun scoreMatch(
        title: String,
        artist: String,
        durationMs: Long,
        genres: List<String>,
        candidate: RecognitionCandidate,
    ): Int {
        var score = 0
        val qTitle = SongAnalyzer.normalize(title)
        val cTitle = SongAnalyzer.normalize(candidate.title)
        if (qTitle.isNotBlank() && cTitle.isNotBlank()) {
            when {
                qTitle == cTitle -> score += 6
                cTitle.contains(qTitle) || qTitle.contains(cTitle) -> score += 4
            }
        }
        val qArtist = SongAnalyzer.normalize(artist)
        val cArtist = SongAnalyzer.normalize(candidate.artist)
        if (qArtist.isNotBlank() && cArtist.isNotBlank() &&
            (qArtist == cArtist || cArtist.contains(qArtist) || qArtist.contains(cArtist))
        ) {
            score += 3
        }
        if (durationMs > 0 && candidate.durationMs > 0) {
            val delta = kotlin.math.abs(durationMs - candidate.durationMs) / 1000
            score += when {
                delta <= 2 -> 4
                delta <= 5 -> 3
                delta <= 10 -> 1
                else -> 0
            }
        }
        if (genres.isNotEmpty() && candidate.genre.isNotBlank()) {
            val g = SongAnalyzer.normalize(candidate.genre)
            if (g.isNotBlank() && genres.any {
                    val local = SongAnalyzer.normalize(it)
                    local.isNotBlank() && (local.contains(g) || g.contains(local))
                }
            ) {
                score += 1
            }
        }
        return score
    }

    /**
     * Extracts flat fields from the iTunes JSON envelope with a small
     * purpose-built scanner (no org.json — keeps tests on the plain JVM).
     */
    fun parseResults(json: String): List<RecognitionCandidate> {
        val key = json.indexOf("\"results\"")
        if (key < 0) return emptyList()
        val arrayStart = json.indexOf('[', key)
        if (arrayStart < 0) return emptyList()
        var depth = 0
        var arrayEnd = -1
        var inString = false
        var escaped = false
        for (i in arrayStart until json.length) {
            val ch = json[i]
            when {
                escaped -> escaped = false
                ch == '\\' -> escaped = true
                ch == '"' -> inString = !inString
                !inString && ch == '[' -> depth++
                !inString && ch == ']' -> {
                    depth--
                    if (depth == 0) {
                        arrayEnd = i
                        break
                    }
                }
            }
        }
        if (arrayEnd < 0) return emptyList()
        val body = json.substring(arrayStart + 1, arrayEnd)
        val objects = mutableListOf<String>()
        depth = 0
        var start = -1
        inString = false
        escaped = false
        for (i in body.indices) {
            val ch = body[i]
            when {
                escaped -> escaped = false
                ch == '\\' -> escaped = true
                ch == '"' -> inString = !inString
                !inString && ch == '{' -> {
                    if (depth == 0) start = i
                    depth++
                }
                !inString && ch == '}' -> {
                    depth--
                    if (depth == 0 && start >= 0) {
                        objects.add(body.substring(start, i + 1))
                        start = -1
                    }
                }
            }
        }
        return objects.mapNotNull { parseObject(it) }
    }

    /** HTTP search; empty list on any failure (offline, rate limit, parse). */
    fun search(term: String, limit: Int = 10): List<RecognitionCandidate> {
        if (term.isBlank()) return emptyList()
        return runCatching {
            val url = URL(
                "$ENDPOINT?term=${URLEncoder.encode(term, "UTF-8")}" +
                    "&entity=song&limit=$limit",
            )
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 5_000
            conn.readTimeout = 8_000
            conn.setRequestProperty("User-Agent", USER_AGENT)
            try {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    parseResults(reader.readText())
                }
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    // --- tiny JSON helpers (flat iTunes fields only) -----------------------

    private fun parseObject(obj: String): RecognitionCandidate? {
        val title = stringField(obj, "trackName")?.takeIf { it.isNotBlank() }
            ?: return null
        return RecognitionCandidate(
            title = title,
            artist = stringField(obj, "artistName").orEmpty(),
            album = stringField(obj, "collectionName").orEmpty(),
            genre = stringField(obj, "primaryGenreName").orEmpty(),
            artworkUrl = stringField(obj, "artworkUrl100").orEmpty(),
            durationMs = longField(obj, "trackTimeMillis"),
        )
    }

    private fun stringField(obj: String, name: String): String? {
        val needle = "\"$name\":"
        val idx = obj.indexOf(needle)
        if (idx < 0) return null
        var i = idx + needle.length
        if (i >= obj.length || obj[i] != '"') return null
        i++
        val sb = StringBuilder()
        var escaped = false
        while (i < obj.length) {
            val ch = obj[i]
            when {
                escaped -> {
                    sb.append(
                        when (ch) {
                            'n' -> '\n'
                            't' -> '\t'
                            'r' -> '\r'
                            else -> ch
                        },
                    )
                    escaped = false
                }
                ch == '\\' -> escaped = true
                ch == '"' -> break
                else -> sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    private fun longField(obj: String, name: String): Long {
        val needle = "\"$name\":"
        val idx = obj.indexOf(needle)
        if (idx < 0) return 0L
        var i = idx + needle.length
        val sb = StringBuilder()
        while (i < obj.length && (obj[i].isDigit() || (sb.isEmpty() && obj[i] == '-'))) {
            sb.append(obj[i])
            i++
        }
        return sb.toString().toLongOrNull() ?: 0L
    }
}
