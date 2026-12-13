package com.djassemb00.alphamusic.data.model

import android.net.Uri
import com.djassemb00.alphamusic.data.db.FavoriteEntity
import com.djassemb00.alphamusic.data.db.PlaylistSongEntity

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

/** Restores a stored snapshot back into a playable [Song]. */
fun PlaylistSongEntity.toSong(): Song = Song(
    id = songId,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    uri = Uri.parse(contentUri),
    artworkUri = artworkUri?.let(Uri::parse),
)
