package com.djassemb00.alphamusic.data.repository

import android.content.Context
import com.djassemb00.alphamusic.data.model.LiveSong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Favorites from the online (live) catalog. Online songs have no local
 * MediaStore ids, so they are kept as JSON in SharedPreferences instead
 * of the Room database — no schema migration needed.
 */
class LiveFavoritesRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("live_favorites", Context.MODE_PRIVATE)

    private val _favorites = MutableStateFlow(load())
    val favorites: StateFlow<List<LiveSong>> = _favorites.asStateFlow()

    fun isFavorite(id: String): Boolean = _favorites.value.any { it.id == id }

    fun toggle(song: LiveSong) {
        val current = _favorites.value
        val next = if (current.any { it.id == song.id }) {
            current.filterNot { it.id == song.id }
        } else {
            current + song
        }
        _favorites.value = next
        save(next)
    }

    private fun load(): List<LiveSong> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    add(
                        LiveSong(
                            id = o.getString("id"),
                            title = o.getString("title"),
                            artist = o.getString("artist"),
                            durationMs = o.getLong("durationMs"),
                            artworkUrl = o.optString("artworkUrl").takeIf { it.isNotBlank() },
                            streamUrl = o.getString("streamUrl"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun save(list: List<LiveSong>) {
        val array = JSONArray()
        list.forEach { song ->
            array.put(
                JSONObject().apply {
                    put("id", song.id)
                    put("title", song.title)
                    put("artist", song.artist)
                    put("durationMs", song.durationMs)
                    put("artworkUrl", song.artworkUrl ?: "")
                    put("streamUrl", song.streamUrl)
                },
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    companion object {
        private const val KEY = "favorites"
    }
}
