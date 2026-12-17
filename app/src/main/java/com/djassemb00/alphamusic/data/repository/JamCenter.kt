package com.djassemb00.alphamusic.data.repository

import android.util.Log
import com.djassemb00.alphamusic.data.remote.SupabaseClient
import com.djassemb00.alphamusic.playback.PlaybackUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * R42 — "Jam": listen-together sessions over Supabase.
 *
 * Transport is deliberately simple and robust: the host **pushes** its
 * playback state (media, position, playing) to a `jam_sessions` row on
 * every meaningful change (throttled to ~2 s), and followers **poll** the
 * row every1.5 s and apply whatever differs. No websocket protocol to
 * get wrong — latency is ~1–2 s, which is fine for listening together.
 *
 * A process-wide object (like [Scrobbler]): the playback service pushes
 * through [onPlayerState], the library attaches an applier once through
 * [attach], and the UI reads [state].
 */
object JamCenter {

    sealed interface JamState {
        object Idle : JamState
        data class Hosting(val title: String) : JamState
        data class Following(val sessionId: String, val title: String) : JamState
    }

    data class JamMedia(
        val title: String,
        val artist: String,
        val mediaId: String?,
        val streamUrl: String?,
        val artworkUrl: String?,
    )

    data class JamSession(
        val id: String,
        val title: String,
        val media: JamMedia?,
        val positionMs: Long,
        val isPlaying: Boolean,
    )

    private const val TAG = "JamCenter"
    private const val PUSH_INTERVAL_MS = 2_000L
    private const val POLL_INTERVAL_MS = 1_500L
    private const val PATH = "/rest/v1/jam_sessions"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var account: AccountRepository? = null

    @Volatile
    private var hostingId: String? = null

    @Volatile
    private var applier: ((JamSession) -> Unit)? = null

    private var lastPushMs = 0L
    private var lastPushKey = ""
    private var pollJob: Job? = null

    private val _state = MutableStateFlow<JamState>(JamState.Idle)
    val state: StateFlow<JamState> = _state.asStateFlow()

    fun bindAccount(repository: AccountRepository) {
        account = repository
    }

    /** Registers the callback that applies followed state to the player. */
    fun attach(apply: (JamSession) -> Unit) {
        applier = apply
    }

    // ------------------------------------------------------------- host

    /** Creates a session reflecting the current playback; null on failure. */
    suspend fun createSession(playback: PlaybackUiState): String? {
        val token = account?.accessToken() ?: return null
        val title = playback.title ?: return null
        val media = mediaFrom(playback) ?: return null
        val payload = JSONObject()
            .put("title", "${account?.session?.value?.email?.substringBefore('@') ?: "Alpha"} Jam")
            .put("media_json", mediaToJson(media))
            .put("position_ms", playback.positionMs)
            .put("is_playing", playback.isPlaying)
        val body = SupabaseClient.restWrite(PATH, payload.toString(), token)
            ?: return null
        val id = try {
            JSONArray(body).getJSONObject(0).optString("id")
        } catch (_: Exception) {
            return null
        }
        if (id.isBlank()) return null
        hostingId = id
        lastPushKey = ""
        lastPushMs = 0L
        _state.value = JamState.Hosting(payload.optString("title"))
        return id
    }

    /**
     * Called from the player on every state emission while hosting:
     * pushes immediately on song/play-state change, otherwise at most
     * every [PUSH_INTERVAL_MS] (position ticks).
     */
    fun onPlayerState(state: PlaybackUiState) {
        val id = hostingId ?: return
        val title = state.title ?: return
        val media = mediaFrom(state) ?: return
        val key = "${state.mediaId}|${state.isPlaying}|$title"
        val now = System.currentTimeMillis()
        if (key == lastPushKey && now - lastPushMs < PUSH_INTERVAL_MS) return
        lastPushKey = key
        lastPushMs = now
        val token = account ?: return
        scope.launch {
            try {
                val t = token.accessToken() ?: return@launch
                val payload = JSONObject()
                    .put("media_json", mediaToJson(media))
                    .put("position_ms", state.positionMs)
                    .put("is_playing", state.isPlaying)
                SupabaseClient.restWrite(
                    path = "$PATH?id=eq.$id",
                    json = payload.toString(),
                    accessToken = t,
                    method = "PATCH",
                )
            } catch (e: Exception) {
                Log.w(TAG, "jam push failed: $e")
            }
        }
    }

    // ---------------------------------------------------------- follower

    fun startFollowing(sessionId: String, title: String) {
        _state.value = JamState.Following(sessionId, title)
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                try {
                    delay(POLL_INTERVAL_MS)
                    val token = account?.accessToken() ?: continue
                    val body = SupabaseClient.restGet(
                        "$PATH?select=id,title,media_json,position_ms,is_playing&id=eq.$sessionId&limit=1",
                        token,
                    ) ?: continue
                    val session = parseSessions(body).firstOrNull() ?: continue
                    applier?.invoke(session)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "jam poll failed: $e")
                }
            }
        }
    }

    fun leave() {
        val id = hostingId
        hostingId = null
        pollJob?.cancel()
        pollJob = null
        _state.value = JamState.Idle
        if (id != null) {
            scope.launch {
                try {
                    val token = account?.accessToken() ?: return@launch
                    SupabaseClient.restDelete("$PATH?id=eq.$id", token)
                } catch (e: Exception) {
                    Log.w(TAG, "jam leave failed: $e")
                }
            }
        }
    }

    // -------------------------------------------------------- discovery

    /** Newest-first list of sessions (stale rows may linger briefly). */
    suspend fun listSessions(): List<JamSession> {
        val token = account?.accessToken() ?: return emptyList()
        val body = SupabaseClient.restGet(
            "$PATH?select=id,title,media_json,position_ms,is_playing" +
                "&order=updated_at.desc&limit=15",
            token,
        ) ?: return emptyList()
        return parseSessions(body)
    }

    // ----------------------------------------------------------- private

    internal fun mediaFrom(state: PlaybackUiState): JamMedia? {
        val title = state.title ?: return null
        return JamMedia(
            title = title,
            artist = state.artist.orEmpty(),
            mediaId = state.mediaId,
            streamUrl = state.streamUrl,
            artworkUrl = state.artworkUri,
        )
    }

    internal fun mediaToJson(media: JamMedia): String = JSONObject()
        .put("title", media.title)
        .put("artist", media.artist)
        .put("media_id", media.mediaId ?: JSONObject.NULL)
        .put("stream_url", media.streamUrl ?: JSONObject.NULL)
        .put("artwork_url", media.artworkUrl ?: JSONObject.NULL)
        .toString()

    internal fun parseSessions(body: String): List<JamSession> = try {
        val array = JSONArray(body)
        (0 until array.length()).mapNotNull { i ->
            val o = array.getJSONObject(i)
            val id = o.optString("id")
            if (id.isBlank()) return@mapNotNull null
            val media = o.optString("media_json").takeIf { it.isNotBlank() }?.let { raw ->
                val m = JSONObject(raw)
                JamMedia(
                    title = m.optString("title"),
                    artist = m.optString("artist"),
                    mediaId = m.optString("media_id").ifBlank { null },
                    streamUrl = m.optString("stream_url").ifBlank { null },
                    artworkUrl = m.optString("artwork_url").ifBlank { null },
                )
            }
            JamSession(
                id = id,
                title = o.optString("title"),
                media = media,
                positionMs = o.optLong("position_ms"),
                isPlaying = o.optBoolean("is_playing"),
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}
