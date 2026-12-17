package com.djassemb00.alphamusic.data.repository

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.SortedMap

/**
 * R44 — Libre.fm scrobbling (GNU FM / Audioscrobbler 2.0 protocol).
 *
 * Libre.fm is the free, open alternative to Last.fm: no Pro subscription,
 * no API account to create — GNU FM only checks that `api_key` and
 * `api_sig` are 32 characters long (its README), so the app ships a
 * fixed pair of its own. Connect flow is Last.fm's classic mobile one:
 * [requestToken] → user approves in the browser at [AUTH_PAGE] →
 * [requestSession] polled until they do → session key stored in settings.
 *
 * Transport is fire-and-forget HTTP form posts on the IO dispatcher;
 * playback must never wait for a scrobble. The session key is mirrored
 * from the settings by the playback service — blank key = inert.
 */
object LibreFm {

    private const val TAG = "LibreFm"
    const val API = "https://libre.fm/2.0/"
    const val AUTH_PAGE = "https://libre.fm/api/auth/"

    /** GNU FM accepts any 32-char key; ours identifies Alpha Music. */
    const val API_KEY = "bfbb2cce2cc5a6caa99c27292303cc89"
    private const val SECRET = "1311663e3f1542c693399e8cfc1a918d"

    @Volatile
    var sessionKey: String = ""

    // --------------------------------------------------------------- auth

    /** Step 1 — ask for an approval token (suspend; IO). */
    suspend fun requestToken(): String? = withContext(Dispatchers.IO) {
        val params = sortedMapOf("method" to "auth.getToken")
        val body = call(params, post = false) ?: return@withContext null
        try {
            val json = JSONObject(body)
            val flat = json.optString("token")
            if (flat.isNotBlank()) return@withContext flat
            // Some GNU FM builds nest the token.
            json.optJSONObject("token")?.optString("token")?.ifBlank { null }
        } catch (e: Exception) {
            Log.w(TAG, "token parse failed: ${e.message}")
            null
        }
    }

    /**
     * Step 2 — exchange the approved token for a session.
     * Returns (sessionKey, username) or null while unapproved/failed;
     * the settings screen polls this every 2 s after opening the browser.
     */
    suspend fun requestSession(token: String): Pair<String, String>? =
        withContext(Dispatchers.IO) {
            val params = sortedMapOf(
                "method" to "auth.getSession",
                "token" to token,
            )
            val body = call(params, post = false) ?: return@withContext null
            try {
                val json = JSONObject(body)
                val session = json.optJSONObject("session") ?: return@withContext null
                val key = session.optString("key")
                val name = session.optString("name")
                    .ifBlank { session.optString("username") }
                if (key.isBlank() || name.isBlank()) null else key to name
            } catch (e: Exception) {
                Log.w(TAG, "session parse failed: ${e.message}")
                null
            }
        }

    // ------------------------------------------------------------ scrobble

    /** [listenedAt] null → `track.updateNowPlaying`, else a real scrobble. */
    suspend fun submit(track: String, artist: String, listenedAt: Long?) =
        withContext(Dispatchers.IO) {
            if (sessionKey.isBlank()) return@withContext
            val params = sortedMapOf(
                "method" to if (listenedAt == null) "track.updateNowPlaying"
                else "track.scrobble",
                "artist" to artist,
                "track" to track,
                "sk" to sessionKey,
            )
            if (listenedAt != null) params["timestamp"] = listenedAt.toString()
            val body = call(params, post = true)
            if (body != null && body.contains("\"error\"")) {
                Log.w(TAG, "submit rejected: $body")
            }
        }

    // ------------------------------------------------------------ transport

    /**
     * Signs and issues one request. `format` and `api_sig` are excluded
     * from the signature (Last.fm rule); the rest is sorted `k=v&…` + secret.
     */
    private fun call(params: SortedMap<String, String>, post: Boolean): String? {
        return try {
            val sig = sign(params)
            val all = java.util.TreeMap(params)
            all["format"] = "json"
            all["api_sig"] = sig
            val query = all.entries.joinToString("&") { (k, v) ->
                "${urlEnc(k)}=${urlEnc(v)}"
            }
            val connection = URL(if (post) API else "$API?$query").openConnection() as HttpURLConnection
            connection.requestMethod = if (post) "POST" else "GET"
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("User-Agent", "AlphaMusic/1.0")
            if (post) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                connection.outputStream.use {
                    it.write(query.toByteArray(Charsets.UTF_8))
                }
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    Log.w(TAG, "HTTP $code for ${params["method"]}")
                    null
                } else {
                    connection.inputStream.bufferedReader().use { it.readText() }
                }
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            Log.w(TAG, "${params["method"]} failed: ${e.message}")
            null
        }
    }

    /** md5 of sorted `k=v&…` pairs + secret — exposed for unit tests (R44). */
    internal fun sign(params: Map<String, String>): String {
        val canonical = params.entries.sortedBy { it.key }
            .joinToString("&") { (k, v) -> "$k=$v" }
        return md5(canonical + SECRET)
    }

    private fun md5(input: String): String =
        MessageDigest.getInstance("MD5")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun urlEnc(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8")
}
