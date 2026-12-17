package com.djassemb00.alphamusic.data.repository

import android.content.Context
import android.util.Log
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale

/** A subscribed or discovered podcast feed. */
data class Podcast(
    val feedUrl: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
)

/** One downloadable/streamable podcast episode. */
data class PodcastEpisode(
    val title: String,
    val audioUrl: String,
    val podcastTitle: String,
    val publishedAt: Long,
    val durationMs: Long,
    val artworkUrl: String?,
)

/**
 * R38 — podcasts without any backend: discovery through the public iTunes
 * Search API (no key) and playback straight from the publisher's RSS feed
 * (Atom/RSS enclosure). Subscriptions persist in SharedPreferences.
 */
class PodcastRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _subscriptions = MutableStateFlow(loadSubscriptions())
    val subscriptions: StateFlow<List<Podcast>> = _subscriptions.asStateFlow()

    /** Parsed episodes keyed by feed URL; filled by [refresh]. */
    private val _episodes = MutableStateFlow<Map<String, List<PodcastEpisode>>>(emptyMap())
    val episodes: StateFlow<Map<String, List<PodcastEpisode>>> = _episodes.asStateFlow()

    // -------------------------------------------------------- subscriptions

    fun subscribe(podcast: Podcast) {
        val current = _subscriptions.value
        if (current.any { it.feedUrl == podcast.feedUrl }) return
        val updated = current + podcast
        _subscriptions.value = updated
        saveSubscriptions(updated)
    }

    fun unsubscribe(feedUrl: String) {
        val updated = _subscriptions.value.filterNot { it.feedUrl == feedUrl }
        _subscriptions.value = updated
        saveSubscriptions(updated)
        _episodes.value = _episodes.value - feedUrl
    }

    fun isSubscribed(feedUrl: String): Boolean =
        _subscriptions.value.any { it.feedUrl == feedUrl }

    // ------------------------------------------------------------ discovery

    /** iTunes Search (public, keyless). Blank/failed query → empty list. */
    suspend fun search(term: String): List<Podcast> = withContext(Dispatchers.IO) {
        val q = term.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val path = "/search?media=podcast&limit=25&term=" +
            URLEncoder.encode(q, "UTF-8")
        val body = httpGet(HOST + path) ?: return@withContext emptyList()
        parseSearch(body)
    }

    // --------------------------------------------------------------- feeds

    /** Fetches + parses the feed, caches episodes, returns them. */
    suspend fun refresh(feedUrl: String): List<PodcastEpisode> =
        withContext(Dispatchers.IO) {
            val body = httpGet(feedUrl) ?: return@withContext emptyList()
            val parsed = parseRss(body, feedUrl)
            if (parsed != null) {
                _episodes.value = _episodes.value + (feedUrl to parsed.second)
                val known = _subscriptions.value.any { it.feedUrl == feedUrl }
                if (!known) {
                    val updated = _subscriptions.value + parsed.first
                    _subscriptions.value = updated
                    saveSubscriptions(updated)
                }
            }
            _episodes.value[feedUrl].orEmpty()
        }

    // ------------------------------------------------------------ internals

    private fun httpGet(url: String): String? {
        return try {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("User-Agent", "AlphaMusic/1.0 (podcasts)")
            try {
                val code = connection.responseCode
                if (code !in 200..299) return null
                connection.inputStream.bufferedReader().readText()
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            Log.w(TAG, "podcast fetch failed: ${e.message}")
            null
        }
    }

    /** iTunes search payload → podcasts (entries without feed skipped). */
    internal fun parseSearch(body: String): List<Podcast> {
        return try {
            val json = JSONObject(body)
            val results = json.optJSONArray("results") ?: return emptyList()
            (0 until results.length()).mapNotNull { i ->
                val o = results.getJSONObject(i)
                val feed = o.optString("feedUrl").trim()
                if (feed.isEmpty()) return@mapNotNull null
                Podcast(
                    feedUrl = feed,
                    title = o.optString("collectionName").ifBlank { o.optString("trackName") },
                    artist = o.optString("artistName").ifBlank { "Podcast" },
                    artworkUrl = o.optString("artworkUrl600")
                        .ifBlank { o.optString("artworkUrl160") }
                        .ifBlank { null },
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "itunes parse failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * Single-pass RSS/Atom-ish parse: channel metadata + every `item`
     * with an audio `enclosure`. Returns podcast + episodes, or null when
     * the XML is not a feed.
     */
    internal fun parseRss(body: String, feedUrl: String): Pair<Podcast, List<PodcastEpisode>>? =
        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            parser.setInput(StringReader(body))

            var podcastTitle = ""
            var podcastArtist = ""
            var podcastArt: String? = null
            var inItem = false
            var itemTitle = ""
            var itemAudio = ""
            var itemArt: String? = null
            var itemPub = 0L
            var itemDur = 0L
            var sawChannel = false
            val episodes = ArrayList<PodcastEpisode>()

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name) {
                        "channel" -> sawChannel = true
                        "item" -> {
                            inItem = true
                            itemTitle = ""; itemAudio = ""; itemArt = null
                            itemPub = 0L; itemDur = 0L
                        }
                        "title" -> {
                            val text = parser.nextText().trim()
                            if (inItem) {
                                if (itemTitle.isEmpty()) itemTitle = text
                            } else if (podcastTitle.isEmpty()) {
                                podcastTitle = text
                            }
                        }
                        "enclosure" -> {
                            if (inItem) {
                                val url = parser.getAttributeValue(null, "url")
                                if (!url.isNullOrBlank()) itemAudio = url
                            }
                        }
                        "link" -> {
                            // RSS: link inside item may be the audio when no enclosure.
                            if (inItem && itemAudio.isEmpty()) {
                                val text = parser.nextText().trim()
                                if (text.startsWith("http") && looksAudio(text)) {
                                    itemAudio = text
                                }
                            }
                        }
                        "pubDate" -> if (inItem) {
                            itemPub = parseDate(parser.nextText())
                        }
                        "duration" -> if (inItem) {
                            itemDur = parseDuration(parser.nextText())
                        }
                        "image" -> {
                            // <image><url>…</url></image> or itunes:image href=…
                            if (!inItem) {
                                val href = parser.getAttributeValue(null, "href")
                                if (!href.isNullOrBlank()) {
                                    podcastArt = podcastArt ?: href
                                }
                            } else {
                                val href = parser.getAttributeValue(null, "href")
                                if (!href.isNullOrBlank()) itemArt = itemArt ?: href
                            }
                        }
                        "url" -> if (!inItem) {
                            val text = parser.nextText().trim()
                            if (text.startsWith("http") && podcastArt == null) {
                                podcastArt = text
                            }
                        }
                        "author" -> if (!inItem && podcastArtist.isEmpty()) {
                            podcastArtist = parser.nextText().trim()
                        }
                    }
                    XmlPullParser.END_TAG -> when (parser.name) {
                        "item" -> {
                            inItem = false
                            if (itemTitle.isNotBlank() && itemAudio.isNotBlank()) {
                                episodes.add(
                                    PodcastEpisode(
                                        title = itemTitle,
                                        audioUrl = itemAudio,
                                        podcastTitle = podcastTitle.ifBlank { "Podcast" },
                                        publishedAt = itemPub,
                                        durationMs = itemDur,
                                        artworkUrl = itemArt ?: podcastArt,
                                    ),
                                )
                            }
                        }
                    }
                }
                event = parser.next()
            }
            if (!sawChannel && episodes.isEmpty()) {
                null
            } else {
                Podcast(
                    feedUrl = feedUrl,
                    title = podcastTitle.ifBlank { "Podcast" },
                    artist = podcastArtist.ifBlank { "Podcast" },
                    artworkUrl = podcastArt,
                ) to episodes
            }
        } catch (e: Exception) {
            Log.w(TAG, "rss parse failed: ${e.message}")
            null
        }

    private fun looksAudio(url: String): Boolean {
        val lower = url.lowercase()
        return lower.endsWith(".mp3") || lower.endsWith(".m4a") ||
            lower.endsWith(".ogg") || lower.endsWith(".aac") ||
            lower.contains(".mp3?") || lower.contains(".m4a?")
    }

    private fun parseDate(raw: String): Long = try {
        val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US)
        fmt.parse(raw.trim())?.time ?: 0L
    } catch (_: Exception) {
        0L
    }

    private fun parseDuration(raw: String): Long {
        val text = raw.trim()
        if (text.isEmpty()) return 0L
        return if (text.contains(':')) {
            var seconds = 0L
            text.split(':').forEach { part ->
                seconds = seconds * 60 + (part.trim().toLongOrNull() ?: 0L)
            }
            seconds * 1000
        } else {
            (text.toLongOrNull() ?: 0L) * 1000
        }
    }

    private fun loadSubscriptions(): List<Podcast> {
        val raw = prefs.getString(KEY_SUBS, null) ?: return emptyList()
        return try {
            val array = org.json.JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val o = array.getJSONObject(i)
                val feed = o.optString("feedUrl")
                if (feed.isBlank()) return@mapNotNull null
                Podcast(
                    feedUrl = feed,
                    title = o.optString("title"),
                    artist = o.optString("artist"),
                    artworkUrl = o.optString("artworkUrl").ifBlank { null },
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveSubscriptions(list: List<Podcast>) {
        val array = org.json.JSONArray()
        list.forEach { p ->
            array.put(
                JSONObject()
                    .put("feedUrl", p.feedUrl)
                    .put("title", p.title)
                    .put("artist", p.artist)
                    .put("artworkUrl", p.artworkUrl ?: ""),
            )
        }
        prefs.edit().putString(KEY_SUBS, array.toString()).apply()
    }

    companion object {
        private const val TAG = "PodcastRepository"
        private const val PREFS = "podcasts"
        private const val KEY_SUBS = "subscriptions"
        private const val HOST = "https://itunes.apple.com"
    }
}
