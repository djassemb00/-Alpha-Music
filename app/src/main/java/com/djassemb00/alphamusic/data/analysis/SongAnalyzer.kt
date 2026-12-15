package com.djassemb00.alphamusic.data.analysis

/**
 * Pure analysis helpers for local music files: messy filename parsing,
 * title/artist normalization, bitrate estimation and a cheap content
 * fingerprint used for duplicate detection (R19). Everything here is
 * side-effect free so the unit tests can drive it directly.
 */
object SongAnalyzer {

    /** Pieces recovered from a raw filename (extension already removed). */
    data class ParsedName(
        val trackNo: Int = 0,
        val artist: String = "",
        val title: String = "",
    )

    private val EXTENSION = Regex("""\.[a-z0-9]{2,5}$""", RegexOption.IGNORE_CASE)
    private val LEADING_TRACK = Regex("""^\s*(\d{1,3})[\s._-]+""")
    private val BRACKET_TRACK = Regex("""^\[(\d{1,3})\]""")
    private val YEAR_TAG = Regex("""\[(?:19|20)\d{2}\]""")
    private val FEAT = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+""", RegexOption.IGNORE_CASE)
    private val BRACKETS = Regex("""\[[^\[\]]*\]|\([^()]*\)""")
    private val SYMBOLS = Regex("""[^\p{L}\p{N}\s]+""")
    private val SPACES = Regex("""\s+""")

    /**
     * Splits a messy name like "01 - Artist - Title (Official Video).mp3"
     * into track number, artist and title. One segment means title only;
     * three or more keep the rest joined as the title.
     */
    fun parseFilename(raw: String): ParsedName {
        var name = raw.trim().replace(EXTENSION, "").replace('_', ' ').trim()
        var track = 0
        BRACKET_TRACK.find(name)?.let { m ->
            track = m.groupValues[1].toInt()
            name = name.removeRange(m.range).trim()
        }
        LEADING_TRACK.find(name)?.let { m ->
            if (track == 0) track = m.groupValues[1].toInt()
            name = name.removeRange(m.range).trim()
        }
        name = YEAR_TAG.replace(name, " ")
            .replace(BRACKETS, " ")
            .trim(' ', '-', '.', '_')
        name = SPACES.replace(name, " ").trim()
        val segments = name.split(Regex("""\s+-\s+"""))
        return when {
            segments.size >= 3 -> ParsedName(
                trackNo = track,
                artist = segments.first().trim(),
                title = segments.drop(1).joinToString(" - ").trim(),
            )
            segments.size == 2 -> ParsedName(
                trackNo = track,
                artist = segments[0].trim(),
                title = segments[1].trim(),
            )
            else -> ParsedName(trackNo = track, title = name)
        }
    }

    /**
     * Normalizes text for match keys: drops bracket groups and standalone
     * feat/ft tokens, strips symbols, collapses spaces and lowercases.
     * Mirrors the lyrics cleanQuery rules (R13) with Arabic kept intact.
     */
    fun normalize(text: String): String {
        var s = " ${text.trim()} "
        s = BRACKETS.replace(s, " ")
        s = FEAT.replace(s, " ")
        s = SYMBOLS.replace(s, " ")
        s = SPACES.replace(s, " ")
        return s.trim().lowercase()
    }

    /** kbps estimate from raw size and duration (0 when unknown). */
    fun estimateBitrateKbps(sizeBytes: Long, durationMs: Long): Int =
        if (sizeBytes > 0 && durationMs > 0) {
            ((sizeBytes * 8) / durationMs).toInt().coerceAtLeast(1)
        } else {
            0
        }

    /** Stable cheap fingerprint for duplicate detection (SHA-1, 40 hex). */
    fun fingerprint(sizeBytes: Long, durationMs: Long, normalizedTitle: String): String {
        val payload = "$sizeBytes|$durationMs|${normalizedTitle.trim().lowercase()}"
        val digest = java.security.MessageDigest.getInstance("SHA-1")
        return digest.digest(payload.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> String.format(java.util.Locale.ROOT, "%02x", byte) }
    }
}
