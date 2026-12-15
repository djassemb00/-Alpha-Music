package com.djassemb00.alphamusic.di

import android.content.Context
import com.djassemb00.alphamusic.data.analysis.AnalysisManager
import com.djassemb00.alphamusic.data.db.AppDatabase
import com.djassemb00.alphamusic.data.repository.ArchiveRepository
import com.djassemb00.alphamusic.data.repository.FavoritesRepository
import com.djassemb00.alphamusic.data.repository.HistoryRepository
import com.djassemb00.alphamusic.data.repository.LiveFavoritesRepository
import com.djassemb00.alphamusic.data.repository.LiveMusicRepository
import com.djassemb00.alphamusic.data.repository.LyricsRepository
import com.djassemb00.alphamusic.data.repository.MusicRepository
import com.djassemb00.alphamusic.data.repository.PlaylistsRepository
import com.djassemb00.alphamusic.data.repository.RadioRepository
import com.djassemb00.alphamusic.data.repository.SettingsRepository
import com.djassemb00.alphamusic.data.repository.StreamsRepository
import com.djassemb00.alphamusic.playback.OfflineManager
import com.djassemb00.alphamusic.playback.PlayerController
import com.djassemb00.alphamusic.util.ConnectivityObserver

/** Manual dependency container, created once in [com.djassemb00.alphamusic.AlphaMusicApp]. */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val database: AppDatabase = AppDatabase.get(appContext)
    val musicRepository = MusicRepository(appContext)
    val historyRepository = HistoryRepository(database)
    val liveMusicRepository = LiveMusicRepository()
    val radioRepository = RadioRepository()
    val archiveRepository = ArchiveRepository()
    val liveFavoritesRepository = LiveFavoritesRepository(appContext)
    val lyricsRepository = LyricsRepository(appContext)
    val favoritesRepository = FavoritesRepository(database)
    val playlistsRepository = PlaylistsRepository(database)
    val streamsRepository = StreamsRepository(database)
    val settingsRepository = SettingsRepository(appContext)
    val connectivityObserver = ConnectivityObserver(appContext).also { it.start() }
    val offlineManager = OfflineManager(appContext, database.downloadDao(), connectivityObserver)

    /** Local analysis + recognition + rename pipeline (R19–R23). */
    val analysisManager = AnalysisManager(
        appContext,
        database.songAnalysisDao(),
        connectivityObserver,
        settingsRepository,
    )
    val playerController = PlayerController(appContext) { connectivityObserver.isOnline.value }
}
