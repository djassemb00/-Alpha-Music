package com.djassemb00.alphamusic.data.model

import android.net.Uri
import com.djassemb00.alphamusic.data.db.FavoriteEntity
import com.djassemb00.alphamusic.data.db.PlaylistSongEntity
import com.djassemb00.alphamusic.data.db.RecentPlayEntity

/** Stores a song as a favorite snapshot. */
fun Song.toFavoriteEntity(): FavoriteEntity = FavoriteEntity(
    songId = id,
    title = title,
    artist = artist,
    album = album,
    artworkUri = artworkUri?.toString(),
    durationMs = durationMs,
    contentUri = uri.toString(),
)

/** Restores a stored snapshot back into a playable [Song]. */
fun FavoriteEntity.toSong(): Song = Song(
    id = songId,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    uri = Uri.parse(contentUri),
    artworkUri = artworkUri?.let(Uri::parse),
)

/** Restores a stored snapshot back into a playable local [Song]. */
fun PlaylistSongEntity.toSong(): Song = Song(
    id = mediaId.toLongOrNull() ?: 0L,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    uri = Uri.parse(contentUri),
    artworkUri = artworkUri?.let(Uri::parse),
)

/** Restores a stored snapshot back into a playable local [Song]. */
fun RecentPlayEntity.toSong(): Song = Song(
    id = mediaId.toLongOrNull() ?: 0L,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    uri = Uri.parse(contentUri),
    artworkUri = artworkUri?.let(Uri::parse),
)

/** True when the snapshot stores an online (live) song. */
val PlaylistSongEntity.isLive: Boolean get() = mediaId.startsWith("live-")

/** True when the snapshot stores an online (live) song. */
val RecentPlayEntity.isLive: Boolean get() = mediaId.startsWith("live-")

/** Restores an online snapshot back into a playable [LiveSong]. */
fun PlaylistSongEntity.toLiveSong(): LiveSong = LiveSong(
    id = mediaId.removePrefix("live-"),
    title = title,
    artist = artist,
    durationMs = durationMs,
    artworkUrl = artworkUri,
    streamUrl = contentUri,
)

/** Restores an online history snapshot back into a playable [LiveSong]. */
fun RecentPlayEntity.toLiveSong(): LiveSong = LiveSong(
    id = mediaId.removePrefix("live-"),
    title = title,
    artist = artist,
    durationMs = durationMs,
    artworkUrl = artworkUri,
    streamUrl = contentUri,
)
