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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE songId = :songId")
    suspend fun delete(songId: Long)
}

@Dao
interface PlaylistDao {

    @Query(
        """SELECT p.id AS id, p.name AS name, p.createdAt AS createdAt,
           COUNT(s.songId) AS songCount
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

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun removeSong(playlistId: Long, songId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun nextPosition(playlistId: Long): Int
}

@Dao
interface RecentDao {

    @Query("SELECT * FROM recent_plays ORDER BY playedAt DESC")
    fun observeAll(): Flow<List<RecentPlayEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(recent: RecentPlayEntity)

    @Query(
        """DELETE FROM recent_plays WHERE songId NOT IN
           (SELECT songId FROM recent_plays ORDER BY playedAt DESC LIMIT 20)""",
    )
    suspend fun trim()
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
