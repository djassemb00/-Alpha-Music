package com.djassemb00.alphamusic.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FavoriteEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        StreamEntity::class,
        RecentPlayEntity::class,
        AppDownloadEntity::class,
        SongAnalysisEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun favoriteDao(): FavoriteDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun streamDao(): StreamDao
    abstract fun recentDao(): RecentDao
    abstract fun downloadDao(): DownloadDao
    abstract fun songAnalysisDao(): SongAnalysisDao

    companion object {

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS recent_plays (
                        songId INTEGER PRIMARY KEY NOT NULL,
                        playedAt INTEGER NOT NULL,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        album TEXT NOT NULL,
                        artworkUri TEXT,
                        durationMs INTEGER NOT NULL,
                        contentUri TEXT NOT NULL
                    )""",
                )
            }
        }

        // v3: playlist_songs/recent_plays key moves from the local songId
        // (Long) to a textual mediaId so online ("live-…") songs fit too,
        // and recent_plays gains a playCount for the history stats.
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS playlist_songs_new (
                        playlistId INTEGER NOT NULL,
                        mediaId TEXT NOT NULL,
                        position INTEGER NOT NULL,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        album TEXT NOT NULL,
                        artworkUri TEXT,
                        durationMs INTEGER NOT NULL,
                        contentUri TEXT NOT NULL,
                        PRIMARY KEY(playlistId, mediaId)
                    )""",
                )
                db.execSQL(
                    """INSERT INTO playlist_songs_new
                       (playlistId, mediaId, position, title, artist, album, artworkUri, durationMs, contentUri)
                       SELECT playlistId, CAST(songId AS TEXT), position, title, artist, album, artworkUri, durationMs, contentUri
                       FROM playlist_songs""",
                )
                db.execSQL("DROP TABLE playlist_songs")
                db.execSQL("ALTER TABLE playlist_songs_new RENAME TO playlist_songs")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_playlist_songs_playlistId ON playlist_songs (playlistId)",
                )

                db.execSQL("ALTER TABLE recent_plays RENAME TO recent_plays_old")
                db.execSQL(
                    """CREATE TABLE recent_plays (
                        mediaId TEXT NOT NULL,
                        playedAt INTEGER NOT NULL,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        album TEXT NOT NULL,
                        artworkUri TEXT,
                        durationMs INTEGER NOT NULL,
                        contentUri TEXT NOT NULL,
                        playCount INTEGER NOT NULL,
                        PRIMARY KEY(mediaId)
                    )""",
                )
                db.execSQL(
                    """INSERT INTO recent_plays
                       (mediaId, playedAt, title, artist, album, artworkUri, durationMs, contentUri, playCount)
                       SELECT CAST(songId AS TEXT), playedAt, title, artist, album, artworkUri, durationMs, contentUri, 1
                       FROM recent_plays_old""",
                )
                db.execSQL("DROP TABLE recent_plays_old")
            }
        }

        // v4: bookkeeping for songs downloaded for offline playback (R14).
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS app_downloads (
                        mediaStoreId INTEGER NOT NULL,
                        url TEXT NOT NULL,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        sizeBytes INTEGER NOT NULL,
                        downloadedAt INTEGER NOT NULL,
                        PRIMARY KEY(mediaStoreId)
                    )""",
                )
            }
        }

        // v5: local song analysis cache (R19). Recognition (R20) and
        // rename-undo (R21) columns are created now so those rounds
        // never need another migration.
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS song_analysis (
                        mediaStoreId INTEGER NOT NULL PRIMARY KEY,
                        dateModified INTEGER NOT NULL,
                        fileName TEXT NOT NULL,
                        parsedTrack INTEGER NOT NULL,
                        parsedArtist TEXT NOT NULL,
                        parsedTitle TEXT NOT NULL,
                        normalizedTitle TEXT NOT NULL,
                        normalizedArtist TEXT NOT NULL,
                        bitrateKbps INTEGER NOT NULL,
                        sizeBytes INTEGER NOT NULL,
                        fingerprint TEXT NOT NULL,
                        status INTEGER NOT NULL,
                        analyzedAt INTEGER NOT NULL,
                        bestTitle TEXT,
                        bestArtist TEXT,
                        bestAlbum TEXT,
                        bestGenre TEXT,
                        bestArtworkUrl TEXT,
                        confidence REAL NOT NULL,
                        recognizedAt INTEGER NOT NULL,
                        prevTitle TEXT,
                        prevArtist TEXT,
                        prevFileName TEXT
                    )""",
                )
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "alpha_music.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { instance = it }
            }
    }
}
