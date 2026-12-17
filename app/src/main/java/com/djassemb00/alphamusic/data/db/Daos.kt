package com.djassemb00.alphamusic.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteDao {

    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT songId FROM favorites")
    suspend fun getFavoriteIds(): List<Long>

    /** R40 — one-shot snapshot for the favorites sync. */
    @Query("SELECT * FROM favorites")
    suspend fun getAll(): List<FavoriteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE songId = :songId")
    suspend fun delete(songId: Long)
}

@Dao
interface PlaylistDao {

    @Query(
        """SELECT p.id AS id, p.name AS name, p.createdAt AS createdAt,
           COUNT(s.mediaId) AS songCount
           FROM playlists p LEFT JOIN playlist_songs s ON s.playlistId = p.id
           GROUP BY p.id ORDER BY p.createdAt DESC""",
    )
    fun observePlaylistsWithCount(): Flow<List<PlaylistWithCount>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun getPlaylist(id: Long): PlaylistEntity?

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun clearPlaylist(playlistId: Long)

    @Query("SELECT * FROM playlist_songs WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observeSongs(playlistId: Long): Flow<List<PlaylistSongEntity>>

    @Insert
    suspend fun insertSongs(songs: List<PlaylistSongEntity>)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND mediaId = :mediaId")
    suspend fun removeSong(playlistId: Long, mediaId: String)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun nextPosition(playlistId: Long): Int

    /** All rows pointing at one media id, across playlists (duplicate merge #9). */
    @Query("SELECT * FROM playlist_songs WHERE mediaId = :mediaId")
    suspend fun rowsForMediaId(mediaId: String): List<PlaylistSongEntity>

    /** Re-points a playlist row from a duplicate id to its keeper (#9). */
    @Query(
        """UPDATE playlist_songs
           SET mediaId = :newId, contentUri = :newUri, artworkUri = :newArt
           WHERE playlistId = :playlistId AND mediaId = :oldId""",
    )
    suspend fun repointSong(
        playlistId: Long,
        oldId: String,
        newId: String,
        newUri: String,
        newArt: String?,
    )
}

@Dao
interface RecentDao {

    @Query("SELECT * FROM recent_plays ORDER BY playedAt DESC")
    fun observeAll(): Flow<List<RecentPlayEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(recent: RecentPlayEntity)

    /** Counts another play; returns 1 when the row already existed. */
    @Query(
        """UPDATE recent_plays SET playedAt = :playedAt,
           playCount = playCount + 1 WHERE mediaId = :mediaId""",
    )
    suspend fun bump(mediaId: String, playedAt: Long): Int

    /** Most-played songs for the history screen. */
    @Query("SELECT * FROM recent_plays ORDER BY playCount DESC, playedAt DESC LIMIT 5")
    fun observeTop(): Flow<List<RecentPlayEntity>>

    /** Total listening time — every play counts the song's full duration. */
    @Query("SELECT COALESCE(SUM(durationMs * playCount), 0) FROM recent_plays")
    fun observeTotalListeningMs(): Flow<Long>
}

@Dao
interface StreamDao {

    @Query("SELECT * FROM streams ORDER BY isPreset DESC, id ASC")
    fun observeAll(): Flow<List<StreamEntity>>

    @Query("SELECT COUNT(*) FROM streams")
    suspend fun count(): Int

    @Insert
    suspend fun insertAll(streams: List<StreamEntity>)

    @Insert
    suspend fun insert(stream: StreamEntity): Long

    @Query("DELETE FROM streams WHERE id = :id AND isPreset = 0")
    suspend fun deleteUserStream(id: Long)
}

/** Rows the app downloaded for offline playback (R14). */
@Dao
interface DownloadDao {

    @Query("SELECT * FROM app_downloads ORDER BY downloadedAt DESC")
    fun observeAll(): Flow<List<AppDownloadEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(download: AppDownloadEntity)

    @Query("DELETE FROM app_downloads WHERE mediaStoreId = :mediaStoreId")
    suspend fun delete(mediaStoreId: Long)

    @Query("SELECT mediaStoreId FROM app_downloads")
    suspend fun allIds(): List<Long>

    @Query("DELETE FROM app_downloads")
    suspend fun clear()
}

/** Cached local analysis + recognition results for a song (R19–R21). */
@Dao
interface SongAnalysisDao {

    @Query("SELECT * FROM song_analysis WHERE mediaStoreId = :mediaStoreId")
    suspend fun get(mediaStoreId: Long): SongAnalysisEntity?

    @Query("SELECT * FROM song_analysis")
    suspend fun getAll(): List<SongAnalysisEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(analysis: SongAnalysisEntity)

    @Query("DELETE FROM song_analysis WHERE mediaStoreId = :mediaStoreId")
    suspend fun delete(mediaStoreId: Long)
}
