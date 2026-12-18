package com.djassemb00.alphamusic.data.repository

import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.data.remote.SupabaseClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * R41 — collaborative (shared) playlists on Supabase.
 *
 * Any signed-in user can read every shared playlist (see the RLS policies
 * from the R39 migration), the creator owns insert/update/delete of the
 * playlist row, and any signed-in user may append songs. Song rows store
 * metadata (title/artist/…) — playback resolves them against the local
 * library on each device.
 */
class SharedPlaylistsRepository(
    private val account: AccountRepository,
) {

    data class SharedPlaylist(
        val id: String,
        val name: String,
        val ownerId: String,
    )

    data class SharedSong(
        val title: String,
        val artist: String,
        val album: String,
        val artworkUri: String?,
        val durationMs: Long,
        val position: Int,
    )

    private val _playlists = MutableStateFlow<List<SharedPlaylist>>(emptyList())
    val playlists: StateFlow<List<SharedPlaylist>> = _playlists.asStateFlow()

    private val _songs = MutableStateFlow<Map<String, List<SharedSong>>>(emptyMap())
    val songs: StateFlow<Map<String, List<SharedSong>>> = _songs.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    /** Reloads the shared playlist list. False when signed out/offline. */
    suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        val token = account.accessToken() ?: return@withContext false
        val body = SupabaseClient.restGet(
            "/rest/v1/shared_playlists?select=id,name,owner_id&order=created_at.asc",
            token,
        ) ?: return@withContext false
        _playlists.value = try {
            val array = JSONArray(body)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                SharedPlaylist(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    ownerId = o.optString("owner_id"),
                )
            }.filter { it.id.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
        true
    }

    /** Creates a playlist owned by the caller; returns it or null. */
    suspend fun create(name: String): SharedPlaylist? = withContext(Dispatchers.IO) {
        val token = account.accessToken() ?: return@withContext null
        val payload = JSONObject().put("name", name)
        // Send the owner explicitly (R41 fix, error42501): older schemas
        // lack `default auth.uid()` on owner_id, so an omitted column
        // arrives NULL and the RLS insert policy rejects the row.
        account.session.value?.userId?.let { payload.put("owner_id", it) }
        val body = SupabaseClient.restWrite(
            path = "/rest/v1/shared_playlists",
            json = payload.toString(),
            accessToken = token,
        ) ?: return@withContext null
        val row = try {
            JSONArray(body).getJSONObject(0)
        } catch (_: Exception) {
            return@withContext null
        }
        val playlist = SharedPlaylist(
            id = row.optString("id"),
            name = row.optString("name"),
            ownerId = row.optString("owner_id"),
        )
        if (playlist.id.isNotBlank()) {
            _playlists.value = _playlists.value + playlist
        }
        playlist.takeIf { it.id.isNotBlank() }
    }

    /** Loads (and caches) the songs of one playlist. */
    suspend fun loadSongs(playlistId: String): List<SharedSong> =
        withContext(Dispatchers.IO) {
            _loading.value = true
            try {
                val token = account.accessToken() ?: return@withContext emptyList()
                val body = SupabaseClient.restGet(
                    "/rest/v1/shared_playlist_songs" +
                        "?select=title,artist,album,artwork_uri,duration_ms,position" +
                        "&playlist_id=eq.$playlistId&order=position.asc",
                    token,
                ) ?: return@withContext emptyList()
                val list = try {
                    val array = JSONArray(body)
                    (0 until array.length()).map { i ->
                        val o = array.getJSONObject(i)
                        SharedSong(
                            title = o.optString("title"),
                            artist = o.optString("artist"),
                            album = o.optString("album"),
                            artworkUri = o.optString("artwork_uri").ifBlank { null },
                            durationMs = o.optLong("duration_ms"),
                            position = o.optInt("position"),
                        )
                    }
                } catch (_: Exception) {
                    emptyList()
                }
                _songs.value = _songs.value + (playlistId to list)
                list
            } finally {
                _loading.value = false
            }
        }

    /** Appends a local song to a shared playlist (position = next). */
    suspend fun addSong(playlistId: String, song: Song): Boolean =
        withContext(Dispatchers.IO) {
            val token = account.accessToken() ?: return@withContext false
            val userId = account.session.value?.userId

            // Next position = max existing + 1.
            val posBody = SupabaseClient.restGet(
                "/rest/v1/shared_playlist_songs?select=position" +
                    "&playlist_id=eq.$playlistId&order=position.desc&limit=1",
                token,
            )
            val nextPos = try {
                val array = JSONArray(posBody ?: "[]")
                if (array.length() > 0) array.getJSONObject(0).optInt("position") + 1 else 0
            } catch (_: Exception) {
                0
            }

            val payload = JSONObject()
                .put("playlist_id", playlistId)
                .put("position", nextPos)
                .put("media_id", song.mediaId)
                .put("title", song.title)
                .put("artist", song.artist)
                .put("album", song.album)
                .put("artwork_uri", song.artworkUri?.toString() ?: JSONObject.NULL)
                .put("duration_ms", song.durationMs)
            if (userId != null) payload.put("added_by", userId)

            val result = SupabaseClient.restWrite(
                path = "/rest/v1/shared_playlist_songs",
                json = payload.toString(),
                accessToken = token,
            )
            if (result != null) {
                // Optimistically append to the cached list.
                val current = _songs.value[playlistId].orEmpty()
                _songs.value = _songs.value + (playlistId to (current + SharedSong(
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                    artworkUri = song.artworkUri?.toString(),
                    durationMs = song.durationMs,
                    position = nextPos,
                )))
            }
            result != null
        }

    /** Deletes a shared playlist the caller owns (RLS: owner only). */
    suspend fun delete(playlistId: String): Boolean = withContext(Dispatchers.IO) {
        val token = account.accessToken() ?: return@withContext false
        val ok = SupabaseClient.restDelete(
            "/rest/v1/shared_playlists?id=eq.$playlistId",
            token,
        )
        if (ok) {
            _playlists.value = _playlists.value.filterNot { it.id == playlistId }
            _songs.value = _songs.value - playlistId
        }
        ok
    }
}
