package com.djassemb00.alphamusic.viewmodel

import com.djassemb00.alphamusic.data.model.LiveSong
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.data.repository.FavoritesRepository
import com.djassemb00.alphamusic.data.repository.MusicRepository
import com.djassemb00.alphamusic.data.repository.PlaylistsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * M3U and JSON-backup import/export, split out of [LibraryViewModel]
 * (R50 god-file split). Runs on the ViewModel's own scope, so lifecycle
 * cancellation and threading behave exactly as they did inline.
 */
class LibraryTransfer(
    private val scope: CoroutineScope,
    private val musicRepository: MusicRepository,
    private val playlistsRepository: PlaylistsRepository,
    private val favoritesRepository: FavoritesRepository,
    private val songs: StateFlow<List<Song>>,
) {

    // ------------------------------------------------------- M3U files (#10)

    /** Writes a playlist to [uri] as extended M3U; reports songs written. */
    fun exportPlaylist(playlistId: Long, uri: android.net.Uri, onDone: (Int?) -> Unit) {
        scope.launch {
            val count = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val rows = playlistsRepository.songsIn(playlistId).first()
                    val text = buildString {
                        appendLine(com.djassemb00.alphamusic.data.util.M3u.HEADER)
                        rows.forEach { row ->
                            val location = if (row.mediaId.startsWith("live-")) {
                                row.contentUri
                            } else {
                                row.mediaId.toLongOrNull()
                                    ?.let { musicRepository.pathForId(it) }
                                    ?: return@forEach
                            }
                            appendLine(
                                com.djassemb00.alphamusic.data.util.M3u.renderLine(
                                    durationMs = row.durationMs,
                                    artist = row.artist,
                                    title = row.title,
                                    location = location,
                                ),
                            )
                        }
                    }
                    check(musicRepository.writeText(uri, text)) { "write failed" }
                    text.lineSequence().count { it.isNotBlank() && !it.startsWith("#") }
                }.getOrNull()
            }
            onDone(count)
        }
    }

    /**
     * Reads an M3U picked with SAF: http(s) lines become live entries and
     * local paths are resolved against MediaStore. Creates a playlist named
     * after the file. [onDone] gets (-1, 0) when the file is unusable.
     */
    fun importM3u(uri: android.net.Uri, onDone: (added: Int, skipped: Int) -> Unit) {
        scope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val text = musicRepository.readText(uri)
                val entries = text?.let {
                    com.djassemb00.alphamusic.data.util.M3u.parse(it)
                }
                if (entries.isNullOrEmpty()) {
                    return@withContext null
                }
                val name = musicRepository.displayName(uri)
                    ?.substringBeforeLast('.')
                    ?.takeIf { it.isNotBlank() }
                    ?: "M3U"
                val playlistId = playlistsRepository.create(name)
                var added = 0
                var skipped = 0
                entries.forEach { entry ->
                    // R48 — https only: cleartext http entries can never
                    // play (Android 9+ blocks them), so treat them as
                    // unresolvable and skip them.
                    val isUrl = entry.path.startsWith("https://")
                    val resolved = if (isUrl) {
                        playlistsRepository.addLiveSong(
                            playlistId,
                            LiveSong(
                                id = "m3u-${entry.path.hashCode()}",
                                title = entry.title ?: entry.path,
                                artist = entry.artist ?: "",
                                durationMs = entry.durationSec.coerceAtLeast(0) * 1000,
                                artworkUrl = null,
                                streamUrl = entry.path,
                            ),
                        )
                        true
                    } else {
                        val song = musicRepository.findByPath(entry.path)
                        if (song != null) {
                            playlistsRepository.addSong(playlistId, song)
                            true
                        } else {
                            false
                        }
                    }
                    if (resolved) added++ else skipped++
                }
                added to skipped
            }
            if (result == null) {
                onDone(-1, 0)
            } else {
                onDone(result.first, result.second)
            }
        }
    }

    // -------------------------------------------------- full backup (R29)

    /** Writes favorites + playlists to [uri] as JSON; reports (playlists, favorites). */
    fun exportBackup(uri: android.net.Uri, onDone: (playlists: Int, favorites: Int) -> Unit) {
        scope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val favs = favoritesRepository.favorites.first()
                    val lists = playlistsRepository.playlists.first()
                    val json = org.json.JSONObject().apply {
                        put("app", "AlphaMusic")
                        put("version", 1)
                        put("favorites", org.json.JSONArray().apply {
                            favs.forEach { f ->
                                put(org.json.JSONObject().apply {
                                    put("songId", f.songId)
                                    put("title", f.title)
                                    put("artist", f.artist)
                                    put("album", f.album)
                                    put("durationMs", f.durationMs)
                                    put("contentUri", f.contentUri)
                                })
                            }
                        })
                        put("playlists", org.json.JSONArray().apply {
                            lists.forEach { p ->
                                val rows = playlistsRepository.songsIn(p.id).first()
                                put(org.json.JSONObject().apply {
                                    put("name", p.name)
                                    put("songs", org.json.JSONArray().apply {
                                        rows.forEach { row ->
                                            put(org.json.JSONObject().apply {
                                                put("mediaId", row.mediaId)
                                                put("title", row.title)
                                                put("artist", row.artist)
                                                put("album", row.album)
                                                put("artworkUri", row.artworkUri ?: "")
                                                put("durationMs", row.durationMs)
                                                put("contentUri", row.contentUri)
                                            })
                                        }
                                    })
                                })
                            }
                        })
                    }
                    check(musicRepository.writeText(uri, json.toString(2))) { "write failed" }
                    lists.size to favs.size
                }.getOrNull()
            }
            if (result == null) {
                onDone(-1, 0)
            } else {
                onDone(result.first, result.second)
            }
        }
    }

    /**
     * Restores a JSON backup picked with SAF: playlists are matched by
     * name (merged), favorites by song id, live entries rebuilt from
     * their snapshot. Songs missing from the current library are counted
     * as skipped. [onDone] gets (-1, 0) for an unusable file.
     */
    fun importBackup(uri: android.net.Uri, onDone: (added: Int, skipped: Int) -> Unit) {
        scope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val text = musicRepository.readText(uri)
                    val root = text?.let { org.json.JSONObject(it) } ?: return@runCatching null
                    var added = 0
                    var skipped = 0
                    val libraryById = songs.value.associateBy { it.id }

                    val playlistsArr = root.optJSONArray("playlists")
                    if (playlistsArr != null) {
                        for (i in 0 until playlistsArr.length()) {
                            val p = playlistsArr.getJSONObject(i)
                            val name = p.optString("name").ifBlank { "Imported" }
                            val existing = playlistsRepository.playlists.first()
                                .firstOrNull { it.name == name }
                            val playlistId = existing?.id ?: playlistsRepository.create(name)
                            val songsArr = p.optJSONArray("songs") ?: continue
                            for (j in 0 until songsArr.length()) {
                                val s = songsArr.getJSONObject(j)
                                val mediaId = s.optString("mediaId")
                                if (mediaId.startsWith("live-")) {
                                    playlistsRepository.addLiveSong(
                                        playlistId,
                                        LiveSong(
                                            id = mediaId.removePrefix("live-"),
                                            title = s.optString("title"),
                                            artist = s.optString("artist"),
                                            durationMs = s.optLong("durationMs"),
                                            artworkUrl = s.optString("artworkUri")
                                                .takeIf { it.isNotBlank() },
                                            streamUrl = s.optString("contentUri"),
                                        ),
                                    )
                                    added++
                                } else {
                                    val song = mediaId.toLongOrNull()?.let { libraryById[it] }
                                    if (song != null) {
                                        playlistsRepository.addSong(playlistId, song)
                                        added++
                                    } else {
                                        skipped++
                                    }
                                }
                            }
                        }
                    }

                    val favsArr = root.optJSONArray("favorites")
                    if (favsArr != null) {
                        for (i in 0 until favsArr.length()) {
                            val songId = favsArr.getJSONObject(i).optLong("songId")
                            val song = songId.takeIf { it > 0L }?.let { libraryById[it] }
                            if (song != null) {
                                favoritesRepository.toggle(song, true)
                                added++
                            } else {
                                skipped++
                            }
                        }
                    }
                    added to skipped
                }.getOrNull()
            }
            if (result == null) {
                onDone(-1, 0)
            } else {
                onDone(result.first, result.second)
            }
        }
    }
}
