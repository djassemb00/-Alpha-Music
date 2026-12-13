package com.djassemb00.alphamusic.di

import android.content.Context
import com.djassemb00.alphamusic.data.db.AppDatabase
import com.djassemb00.alphamusic.data.repository.FavoritesRepository
import com.djassemb00.alphamusic.data.repository.HistoryRepository
import com.djassemb00.alphamusic.data.repository.LiveMusicRepository
import com.djassemb00.alphamusic.data.repository.MusicRepository
import com.djassemb00.alphamusic.data.repository.PlaylistsRepository
import com.djassemb00.alphamusic.data.repository.StreamsRepository
import com.djassemb00.alphamusic.playback.PlayerController

/** Manual dependency container, created once in [com.djassemb00.alphamusic.AlphaMusicApp]. */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val database: AppDatabase = AppDatabase.get(appContext)
    val musicRepository = MusicRepository(appContext)
    val historyRepository = HistoryRepository(database)
    val liveMusicRepository = LiveMusicRepository()
    val favoritesRepository = FavoritesRepository(database)
    val playlistsRepository = PlaylistsRepository(database)
    val streamsRepository = StreamsRepository(database)
    val playerController = PlayerController(appContext)
}
