package com.djassemb00.alphamusic.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** One internet-radio station from the open Radio Browser directory. */
data class RadioStation(
    val name: String,
    val url: String,
    val country: String,
    val bitrate: Int,
    val tags: String,
)

/**
 * Radio Browser (radio-browser.info) lookup — a free, keyless directory
 * with tens of thousands of stations worldwide. Several mirror hosts are
 * tried in order, mirroring [LiveMusicRepository]'s fallback style.
 */
class RadioRepository {

    /**
     * Searches stations by free text (name/tag/country); a blank query
     * returns the top-voted stations instead.
     */
    suspend fun search(query: String): List<RadioStation> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val path = if (encoded.isEmpty()) {
            "/json/stations/topvote?limit=40&hidebroken=true"
        } else {
            "/json/stations/search?limit=40&hidebroken=true&order=votes" +
                "&reverse=true&name=$encoded"
        }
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
                    return@withContext parseStations(body)
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Radio directory unreachable")
    }

    /** Parses a Radio Browser JSON array; internal for unit tests. */
    internal fun parseStations(body: String): List<RadioStation> {
        val array = JSONArray(body)
        val stations = ArrayList<RadioStation>(array.length())
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            val url = o.optString("url_resolved").ifBlank { o.optString("url") }.trim()
            val name = o.optString("name").trim()
            if (name.isEmpty() || url.isEmpty()) continue
            val tagArray = o.optJSONArray("tags")
            val tags = when {
                tagArray != null -> (0 until tagArray.length())
                    .mapNotNull { tagArray.optString(it).takeIf { t -> t.isNotBlank() } }
                    .joinToString(", ")
                else -> o.optString("tags").trim()
            }
            stations += RadioStation(
                name = name,
                url = url,
                country = o.optString("country").trim()
                    .ifBlank { o.optString("countrycode").trim() },
                bitrate = o.optInt("bitrate", 0),
                tags = tags,
            )
        }
        return stations
    }

    companion object {
        private val HOSTS = listOf(
            "https://de1.api.radio-browser.info",
            "https://de2.api.radio-browser.info",
            "https://nl1.api.radio-browser.info",
            "https://all.api.radio-browser.info",
        )
    }
}
