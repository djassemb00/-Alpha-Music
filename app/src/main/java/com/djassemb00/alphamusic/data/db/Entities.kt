package com.djassemb00.alphamusic.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Snapshot of a favorited song. The snapshot is denormalized on purpose so
 * favorites keep rendering even when MediaStore changes.
 */
@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val songId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUri: String?,
    val durationMs: Long,
    val contentUri: String,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playlist_songs",
    primaryKeys = ["playlistId", "mediaId"],
    indices = [Index("playlistId")],
)
data class PlaylistSongEntity(
    val playlistId: Long,
    /** Local songs store their MediaStore id; online songs store "live-<id>". */
    val mediaId: String,
    val position: Int,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUri: String?,
    val durationMs: Long,
    val contentUri: String,
)

@Entity(tableName = "streams")
data class StreamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val url: String,
    val isPreset: Boolean = false,
)

/** Snapshot of a recently played song, ordered by [playedAt] descending. */
@Entity(tableName = "recent_plays")
data class RecentPlayEntity(
    /** Local songs store their MediaStore id; online songs store "live-<id>". */
    @PrimaryKey val mediaId: String,
    val playedAt: Long,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUri: String?,
    val durationMs: Long,
    val contentUri: String,
    /** How many times the song has been played (for the history stats). */
    val playCount: Int = 1,
)

/** A playlist together with how many songs it contains. */
data class PlaylistWithCount(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val songCount: Int,
)

/**
 * Bookkeeping for a song the app downloaded into Music/AlphaMusic for
 * offline playback — powers the future Downloads screen (R14).
 */
@Entity(tableName = "app_downloads")
data class AppDownloadEntity(
    @PrimaryKey val mediaStoreId: Long,
    val url: String,
    val title: String,
    val artist: String,
    val sizeBytes: Long,
    val downloadedAt: Long = System.currentTimeMillis(),
)

/**
 * Cached local analysis for one song (R19). The recognition (R20) and
 * rename-undo (R21) columns are created up front so later rounds never
 * need another migration. status: 0 local, 1 recognized, 2 renamed.
 */
@Entity(tableName = "song_analysis")
data class SongAnalysisEntity(
    @PrimaryKey val mediaStoreId: Long,
    /** DATE_MODIFIED of the file at analysis time — skip key for reruns. */
    val dateModified: Long,
    val fileName: String,
    val parsedTrack: Int,
    val parsedArtist: String,
    val parsedTitle: String,
    val normalizedTitle: String,
    val normalizedArtist: String,
    val bitrateKbps: Int,
    val sizeBytes: Long,
    val fingerprint: String,
    val status: Int,
    val analyzedAt: Long,
    // Recognition cache (R20) — null until recognized online.
    val bestTitle: String? = null,
    val bestArtist: String? = null,
    val bestAlbum: String? = null,
    val bestGenre: String? = null,
    val bestArtworkUrl: String? = null,
    val confidence: Float = 0f,
    val recognizedAt: Long = 0L,
    // Rename undo record (R21) — previous values before applyRename.
    val prevTitle: String? = null,
    val prevArtist: String? = null,
    val prevFileName: String? = null,
)
