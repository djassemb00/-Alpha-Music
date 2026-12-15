package com.djassemb00.alphamusic.data.repository

import com.djassemb00.alphamusic.data.model.LiveSong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** One searchable item from the Internet Archive audio collection. */
data class ArchiveTrack(
    val identifier: String,
    val title: String,
    val artist: String,
)

/**
 * Internet Archive (archive.org) — millions of freely available audio
 * items, keyless. Search resolves each item to a real file URL through
 * the metadata endpoint so results plug straight into the existing live
 * playback / favorites / playlist pipeline as [LiveSong]s.
 */
class ArchiveRepository {

    /** Most-downloaded free MP3 items — shown for a blank query. */
    suspend fun popular(): List<LiveSong> = withContext(Dispatchers.IO) {
        val query = URLEncoder.encode(
            "mediatype:(audio) AND format:(\"VBR MP3\" OR \"128Kbps MP3\")",
            "UTF-8",
        )
        resolveAll(searchRaw("$query&sort%5B%5D=downloads+desc"))
    }

    /** Text search over titles/artists of audio items, resolved for playback. */
    suspend fun search(query: String): List<LiveSong> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(
            "((title:(\"$query\") OR creator:(\"$query\")) AND mediatype:(audio))",
            "UTF-8",
        )
        resolveAll(searchRaw(q))
    }

    private fun searchRaw(encodedQuery: String): List<ArchiveTrack> {
        val url = "https://archive.org/advancedsearch.php" +
            "?q=$encodedQuery" +
            "&fl%5B%5D=identifier&fl%5B%5D=title&fl%5B%5D=creator" +
            "&rows=20&page=1&output=json"
        return parseSearch(get(url))
    }

    /** Resolves every search hit in parallel (one metadata call each). */
    private suspend fun resolveAll(tracks: List<ArchiveTrack>): List<LiveSong> =
        coroutineScope {
            tracks
                .map { track ->
                    async(Dispatchers.IO) {
                        runCatching { resolve(track) }.getOrNull()
                    }
                }
                .awaitAll()
                .filterNotNull()
        }

    /** Fetches one item's metadata and turns it into a playable song. */
    suspend fun resolve(track: ArchiveTrack): LiveSong = withContext(Dispatchers.IO) {
        val body = get("https://archive.org/metadata/${track.identifier}")
        toLiveSong(track, body)
            ?: error("No playable file in ${track.identifier}")
    }

    /** Parses an `advancedsearch.php` response; internal for unit tests. */
    internal fun parseSearch(body: String): List<ArchiveTrack> {
        val response = JSONObject(body).optJSONObject("response") ?: return emptyList()
        val docs = response.optJSONArray("docs") ?: return emptyList()
        val tracks = ArrayList<ArchiveTrack>(docs.length())
        for (i in 0 until docs.length()) {
            val doc = docs.getJSONObject(i)
            val identifier = doc.optString("identifier").trim()
            if (identifier.isEmpty()) continue
            tracks += ArchiveTrack(
                identifier = identifier,
                title = firstString(doc.opt("title")) ?: identifier,
                artist = firstString(doc.opt("creator")) ?: "Archive",
            )
        }
        return tracks
    }

    /**
     * Picks the best audio file from an `archive.org/metadata` payload
     * (MP3 preferred) and builds the playable song; internal for tests.
     */
    internal fun toLiveSong(track: ArchiveTrack, metadataBody: String): LiveSong? {
        val root = JSONObject(metadataBody)
        val files = root.optJSONArray("files") ?: return null
        var best: JSONObject? = null
        var bestRank = -1
        for (i in 0 until files.length()) {
            val file = files.getJSONObject(i)
            val name = file.optString("name")
            if (name.isEmpty()) continue
            val format = file.optString("format")
            val rank = when {
                format.contains("MP3", ignoreCase = true) -> 3
                format.contains("Ogg", ignoreCase = true) -> 2
                format.contains("Flac", ignoreCase = true) -> 1
                else -> -1
            }
            if (rank > bestRank) {
                bestRank = rank
                best = file
            }
        }
        val audio = best ?: return null
        val metadata = root.optJSONObject("metadata")
        val title = track.title.ifBlank {
            firstString(metadata?.opt("title")) ?: track.identifier
        }
        val artist = track.artist.ifBlank {
            firstString(metadata?.opt("creator")) ?: "Archive"
        }
        val seconds = audio.optString("length").toDoubleOrNull() ?: 0.0
        val fileName = audio.optString("name")
        return LiveSong(
            id = "arc-${track.identifier}",
            title = title,
            artist = artist,
            durationMs = (seconds * 1000).toLong(),
            artworkUrl = "https://archive.org/services/img/${track.identifier}",
            streamUrl = "https://archive.org/download/${track.identifier}/" +
                URLEncoder.encode(fileName, "UTF-8").replace("+", "%20"),
        )
    }

    /** archive.org fields are sometimes strings, sometimes arrays. */
    private fun firstString(value: Any?): String? = when (value) {
        is String -> value.trim().takeIf { it.isNotEmpty() }
        is JSONArray -> (0 until value.length())
            .mapNotNull { value.optString(it).trim().takeIf { s -> s.isNotEmpty() } }
            .firstOrNull()
        else -> null
    }

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 8_000
        connection.readTimeout = 12_000
        connection.setRequestProperty("User-Agent", "AlphaMusic/1.0")
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return connection.inputStream.bufferedReader().readText()
        } finally {
            connection.disconnect()
        }
    }
}
