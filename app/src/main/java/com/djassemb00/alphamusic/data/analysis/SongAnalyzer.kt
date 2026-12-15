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

    // --- duplicate grouping (R22) ------------------------------------------

    /** Quality-bearing row used by the duplicate grouping (R22). */
    data class DupKey(
        val id: Long,
        val title: String,
        val artist: String,
        val durationMs: Long,
        val sizeBytes: Long,
        val bitrateKbps: Int,
    )

    /**
     * Groups near-duplicates with two key families (R22): the same
     * normalized title+artist whose durations sit within ±1 second
     * (superset of the old strict match), and byte twins sharing the
     * exact size+duration (re-tagged copies with different titles).
     * Overlapping hits merge through union-find; only clusters with more
     * than one member are returned, each with ids ascending.
     */
    fun groupDuplicateIds(rows: List<DupKey>): List<List<Long>> {
        if (rows.size < 2) return emptyList()
        val parent = LinkedHashMap<Long, Long>()
        rows.forEach { parent[it.id] = it.id }
        fun find(x: Long): Long {
            var root = x
            while (parent[root] != root) root = parent[root]!!
            return root
        }
        fun union(a: Long, b: Long) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[ra] = rb
        }
        // Family 1: normalized title+artist chains within ±1 second.
        rows.groupBy { "${normalize(it.title)}|${normalize(it.artist)}" }
            .values
            .filter { it.size > 1 }
            .forEach { bucket ->
                for (i in bucket.indices) {
                    for (j in i + 1 until bucket.size) {
                        val delta = kotlin.math.abs(
                            bucket[i].durationMs - bucket[j].durationMs,
                        )
                        if (delta <= 1000) union(bucket[i].id, bucket[j].id)
                    }
                }
            }
        // Family 2: byte twins (exact size + duration).
        rows.filter { it.sizeBytes > 0 }
            .groupBy { "${it.sizeBytes}|${it.durationMs}" }
            .values
            .filter { it.size > 1 }
            .forEach { bucket ->
                for (i in 1 until bucket.size) union(bucket[0].id, bucket[i].id)
            }
        return rows.groupBy { find(it.id) }
            .values
            .filter { it.size > 1 }
            .map { cluster -> cluster.map { it.id }.sorted() }
            .sortedBy { it.first() }
    }

    /**
     * Keeper policy (R22): highest bitrate, then largest file, then the
     * lowest MediaStore id — so the best-quality copy survives cleanup.
     */
    fun pickKeeperId(group: List<DupKey>): Long {
        if (group.isEmpty()) return 0L
        return group.sortedWith(
            compareByDescending<DupKey> { it.bitrateKbps }
                .thenByDescending { it.sizeBytes }
                .thenBy { it.id },
        ).first().id
    }
}
