package com.djassemb00.alphamusic.data.repository

import android.net.Uri
import com.djassemb00.alphamusic.data.db.AppDatabase
import com.djassemb00.alphamusic.data.db.FavoriteEntity
import com.djassemb00.alphamusic.data.db.PlaylistEntity
import com.djassemb00.alphamusic.data.db.PlaylistSongEntity
import com.djassemb00.alphamusic.data.db.PlaylistWithCount
import com.djassemb00.alphamusic.data.db.RecentPlayEntity
import com.djassemb00.alphamusic.data.db.StreamEntity
import com.djassemb00.alphamusic.data.model.LiveSong
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.data.model.Stream
import com.djassemb00.alphamusic.data.model.toFavoriteEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class FavoritesRepository(private val db: AppDatabase) {

    val favorites: Flow<List<FavoriteEntity>> = db.favoriteDao().observeAll()

    suspend fun favoriteIds(): Set<Long> = db.favoriteDao().getFavoriteIds().toSet()

    suspend fun toggle(song: Song, isFavorite: Boolean) {
        if (isFavorite) {
            db.favoriteDao().delete(song.id)
        } else {
            db.favoriteDao().insert(song.toFavoriteEntity())
        }
    }
}

class PlaylistsRepository(private val db: AppDatabase) {

    val playlists: Flow<List<PlaylistWithCount>> =
        db.playlistDao().observePlaylistsWithCount()

    fun songsIn(playlistId: Long): Flow<List<PlaylistSongEntity>> =
        db.playlistDao().observeSongs(playlistId)

    /** Artwork of the first song, used as the playlist's cover. */
    suspend fun firstArtwork(playlistId: Long): String? =
        songsIn(playlistId).first().firstOrNull()?.artworkUri

    suspend fun create(name: String): Long =
        db.playlistDao().insertPlaylist(PlaylistEntity(name = name.trim()))

    suspend fun getPlaylist(id: Long): PlaylistEntity? = db.playlistDao().getPlaylist(id)

    suspend fun delete(playlistId: Long) = db.playlistDao().deletePlaylist(playlistId)

    suspend fun addSong(playlistId: Long, song: Song) {
        val dao = db.playlistDao()
        dao.insertSongs(
            listOf(
                PlaylistSongEntity(
                    playlistId = playlistId,
                    mediaId = song.mediaId,
                    position = dao.nextPosition(playlistId),
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                    artworkUri = song.artworkUri?.toString(),
                    durationMs = song.durationMs,
                    contentUri = song.uri.toString(),
                ),
            ),
        )
    }

    /** Adds an online (live) song; [PlaylistSongEntity.contentUri] keeps its stream endpoint. */
    suspend fun addLiveSong(playlistId: Long, song: LiveSong) {
        val dao = db.playlistDao()
        dao.insertSongs(
            listOf(
                PlaylistSongEntity(
                    playlistId = playlistId,
                    mediaId = song.mediaId,
                    position = dao.nextPosition(playlistId),
                    title = song.title,
                    artist = song.artist,
                    album = "",
                    artworkUri = song.artworkUrl,
                    durationMs = song.durationMs,
                    contentUri = song.streamUrl,
                ),
            ),
        )
    }

    suspend fun removeSong(playlistId: Long, mediaId: String) =
        db.playlistDao().removeSong(playlistId, mediaId)

    /**
     * Re-points every playlist reference from [duplicate] to [keeper] (#9):
     * rows whose playlist already contains the keeper are dropped, the rest
     * are updated in place so no playlist loses a slot.
     */
    suspend fun repointToKeeper(keeper: Song, duplicate: Song) {
        val dao = db.playlistDao()
        val playlistsHoldingKeeper = dao.rowsForMediaId(keeper.mediaId)
            .map { it.playlistId }
            .toSet()
        dao.rowsForMediaId(duplicate.mediaId).forEach { row ->
            if (row.playlistId in playlistsHoldingKeeper) {
                dao.removeSong(row.playlistId, row.mediaId)
            } else {
                dao.repointSong(
                    playlistId = row.playlistId,
                    oldId = row.mediaId,
                    newId = keeper.mediaId,
                    newUri = keeper.uri.toString(),
                    newArt = keeper.artworkUri?.toString(),
                )
            }
        }
    }
}

/** Keeps the full listening history (local + online) with play counts. */
class HistoryRepository(private val db: AppDatabase) {

    val recents: Flow<List<RecentPlayEntity>> = db.recentDao().observeAll()

    /** Most-played songs (top 5) for the history screen. */
    val topPlayed: Flow<List<RecentPlayEntity>> = db.recentDao().observeTop()

    /** Sum of (duration × play count) across the whole history. */
    val totalListeningMs: Flow<Long> = db.recentDao().observeTotalListeningMs()

    suspend fun recordPlay(song: Song) = record(
        mediaId = song.mediaId,
        title = song.title,
        artist = song.artist,
        album = song.album,
        artworkUri = song.artworkUri?.toString(),
        durationMs = song.durationMs,
        contentUri = song.uri.toString(),
    )

    suspend fun recordLivePlay(song: LiveSong) = record(
        mediaId = song.mediaId,
        title = song.title,
        artist = song.artist,
        album = "",
        artworkUri = song.artworkUrl,
        durationMs = song.durationMs,
        contentUri = song.streamUrl,
    )

    private suspend fun record(
        mediaId: String,
        title: String,
        artist: String,
        album: String,
        artworkUri: String?,
        durationMs: Long,
        contentUri: String,
    ) {
        val dao = db.recentDao()
        val now = System.currentTimeMillis()
        if (dao.bump(mediaId, now) == 0) {
            dao.insert(
                RecentPlayEntity(
                    mediaId = mediaId,
                    playedAt = now,
                    title = title,
                    artist = artist,
                    album = album,
                    artworkUri = artworkUri,
                    durationMs = durationMs,
                    contentUri = contentUri,
                ),
            )
        }
    }
}

class StreamsRepository(private val db: AppDatabase) {

    val streams: Flow<List<Stream>> =
        db.streamDao().observeAll().map { list ->
            list.map { Stream(it.id, it.name, it.url, it.isPreset) }
        }

    /** Seeds a few well-known public radio stations the first time the app runs. */
    suspend fun seedIfEmpty() {
        val dao = db.streamDao()
        if (dao.count() == 0) {
            dao.insertAll(
                listOf(
                    StreamEntity(name = "Groove Salad", url = "https://ice5.somafm.com/groovesalad-128-mp3", isPreset = true),
                    StreamEntity(name = "Drone Zone", url = "https://ice5.somafm.com/dronezone-128-mp3", isPreset = true),
                    StreamEntity(name = "Secret Agent", url = "https://ice5.somafm.com/secretagent-128-mp3", isPreset = true),
                    StreamEntity(name = "Lush", url = "https://ice5.somafm.com/lush-128-mp3", isPreset = true),
                    StreamEntity(name = "The Trip", url = "https://ice5.somafm.com/thetrip-128-mp3", isPreset = true),
                ),
            )
        }
    }

    suspend fun add(name: String, url: String) {
        db.streamDao().insert(StreamEntity(name = name.trim(), url = url.trim()))
    }

    suspend fun delete(stream: Stream) {
        if (!stream.isPreset) {
            db.streamDao().deleteUserStream(stream.id)
        }
    }

    companion object {
        fun isValidUrl(url: String): Boolean {
            val trimmed = url.trim()
            // R48 — https only: Android 9+ blocks cleartext (http) at the
            // platform level, so an http station would only ever fail at
            // playback — reject it up front instead.
            return trimmed.startsWith("https://") &&
                runCatching { Uri.parse(trimmed).host }.getOrNull().isNullOrBlank().not()
        }
    }
}
