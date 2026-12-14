package com.djassemb00.alphamusic.data.util

/**
 * One location line of an M3U playlist together with its optional
 * `#EXTINF` metadata (duration in seconds, artist, title).
 */
data class M3uEntry(
    val path: String,
    val title: String?,
    val artist: String?,
    val durationSec: Long,
)

/**
 * Minimal M3U (extended M3U) reader/writer used by the playlist
 * import/export feature (#10). Tolerates missing `#EXTINF` lines,
 * CRLF endings and unknown comment directives.
 */
object M3u {

    const val HEADER = "#EXTM3U"

    /** Parses playlist text into ordered entries; comments are skipped. */
    fun parse(text: String): List<M3uEntry> {
        val entries = mutableListOf<M3uEntry>()
        var pendingTitle: String? = null
        var pendingArtist: String? = null
        var pendingDuration = -1L

        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach

            if (line.startsWith("#")) {
                if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                    val info = line.substring("#EXTINF:".length)
                    val comma = info.indexOf(',')
                    if (comma >= 0) {
                        pendingDuration = info.substring(0, comma).trim().toLongOrNull() ?: -1L
                        val who = info.substring(comma + 1).trim()
                        val separator = who.indexOf(" - ")
                        if (separator > 0) {
                            pendingArtist = who.substring(0, separator).trim()
                            pendingTitle = who.substring(separator + 3).trim()
                        } else {
                            pendingTitle = who.ifBlank { null }
                            pendingArtist = null
                        }
                    }
                }
                return@forEach
            }

            entries += M3uEntry(
                path = line,
                title = pendingTitle,
                artist = pendingArtist,
                durationSec = pendingDuration,
            )
            pendingTitle = null
            pendingArtist = null
            pendingDuration = -1L
        }
        return entries
    }

    /** Formats one `#EXTINF` + location pair for the export writer. */
    fun renderLine(durationMs: Long, artist: String, title: String, location: String): String {
        val who = artist.trim().ifBlank { title.trim().ifBlank { "Unknown" } }
        val label = if (title.isBlank() || title.equals(artist, ignoreCase = true)) {
            who
        } else {
            "$who - $title"
        }
        return "#EXTINF:${durationMs / 1000},$label\n$location"
    }
}
