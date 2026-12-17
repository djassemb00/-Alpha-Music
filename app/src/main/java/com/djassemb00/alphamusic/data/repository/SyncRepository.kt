package com.djassemb00.alphamusic.data.repository

import com.djassemb00.alphamusic.data.db.AppDatabase
import com.djassemb00.alphamusic.data.db.FavoriteEntity
import com.djassemb00.alphamusic.data.model.toFavoriteEntity
import com.djassemb00.alphamusic.data.remote.SupabaseClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * R40 — device-to-device sync of favorites through Supabase.
 *
 * Strategy is an **additive union**: whatever is liked on either side
 * becomes liked on both. Deletions do not propagate (there is no local
 * tombstone yet), which keeps the merge conflict-free.
 *
 * MediaStore ids are device-local, so rows are matched across devices by
 * normalised (title, artist): a server row only becomes a local favorite
 * when the same song exists in this device's library — no phantom entries.
 */
class SyncRepository(
    private val account: AccountRepository,
    private val db: AppDatabase,
    private val musicRepository: MusicRepository,
) {

    sealed interface Outcome {
        object Ok : Outcome
        object Error : Outcome
    }

    /** One-shot favorites sync; never throws. */
    suspend fun syncFavorites(): Outcome = withContext(Dispatchers.IO) {
        val token = account.accessToken() ?: return@withContext Outcome.Error

        // ---- fetch server side
        val body = SupabaseClient.restGet(
            "/rest/v1/sync_favorites?select=media_id,title,artist,album,artwork_uri,duration_ms",
            token,
        ) ?: return@withContext Outcome.Error
        val serverRows = try {
            val array = JSONArray(body)
            (0 until array.length()).map { i -> array.getJSONObject(i) }
        } catch (_: Exception) {
            emptyList()
        }
        val serverByKey = serverRows.associateBy { rowKey(it) }

        // ---- local state
        val local = db.favoriteDao().getAll()
        val localKeys = local.map { rowKey(it) }.toSet()
        val library = musicRepository.observeSongs().first()

        // ---- push: local favorites missing on the server
        val toPush = local.filter { rowKey(it) !in serverByKey }
        if (toPush.isNotEmpty()) {
            val payload = JSONArray()
            toPush.forEach { f ->
                payload.put(
                    JSONObject()
                        .put("media_id", f.songId.toString())
                        .put("title", f.title)
                        .put("artist", f.artist)
                        .put("album", f.album)
                        .put("artwork_uri", f.artworkUri ?: JSONObject.NULL)
                        .put("duration_ms", f.durationMs),
                )
            }
            val pushed = SupabaseClient.restWrite(
                path = "/rest/v1/sync_favorites",
                json = payload.toString(),
                accessToken = token,
            )
            if (pushed == null) return@withContext Outcome.Error
        }

        // ---- pull: server rows absent locally, matched into the library
        val byKey = library.associateBy { songKey(it.title, it.artist) }
        for (row in serverRows) {
            val key = rowKey(row)
            if (key in localKeys) continue
            val song = byKey[key] ?: continue
            db.favoriteDao().insert(song.toFavoriteEntity())
        }
        Outcome.Ok
    }

    // ----------------------------------------------------------- helpers

    companion object {
        internal fun rowKey(entity: FavoriteEntity): String =
            songKey(entity.title, entity.artist)

        internal fun rowKey(row: JSONObject): String =
            songKey(row.optString("title"), row.optString("artist"))

        internal fun songKey(title: String, artist: String): String =
            "${title.trim().lowercase()}|${artist.trim().lowercase()}"
    }
}
