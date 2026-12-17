package com.djassemb00.alphamusic.di

import android.content.Context
import com.djassemb00.alphamusic.data.analysis.AnalysisManager
import com.djassemb00.alphamusic.data.db.AppDatabase
import com.djassemb00.alphamusic.data.repository.AccountRepository
import com.djassemb00.alphamusic.data.repository.ArchiveRepository
import com.djassemb00.alphamusic.data.repository.FavoritesRepository
import com.djassemb00.alphamusic.data.repository.HistoryRepository
import com.djassemb00.alphamusic.data.repository.JamCenter
import com.djassemb00.alphamusic.data.repository.LiveFavoritesRepository
import com.djassemb00.alphamusic.data.repository.LiveMusicRepository
import com.djassemb00.alphamusic.data.repository.LyricsRepository
import com.djassemb00.alphamusic.data.repository.MusicRepository
import com.djassemb00.alphamusic.data.repository.PodcastRepository
import com.djassemb00.alphamusic.data.repository.PlaylistsRepository
import com.djassemb00.alphamusic.data.repository.RadioRepository
import com.djassemb00.alphamusic.data.repository.SettingsRepository
import com.djassemb00.alphamusic.data.repository.SharedPlaylistsRepository
import com.djassemb00.alphamusic.data.repository.StreamsRepository
import com.djassemb00.alphamusic.data.repository.SyncRepository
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
    val podcastRepository = PodcastRepository(appContext)
    val accountRepository = AccountRepository(appContext)
    val syncRepository = SyncRepository(accountRepository, database, musicRepository)
    val sharedPlaylistsRepository = SharedPlaylistsRepository(accountRepository)

    init {
        JamCenter.bindAccount(accountRepository)
    }
    val connectivityObserver = ConnectivityObserver(appContext).also { it.start() }
    val offlineManager = OfflineManager(appContext, database.downloadDao(), connectivityObserver)

    // ---- one-time MediaStore write consent (rename engine, Android 11+) ----
    private var writeGrant: kotlinx.coroutines.CompletableDeferred<Boolean>? = null

    /** Set by MainActivity: launches the system consent dialog (Android 11+). */
    var launchWriteRequest: ((android.app.PendingIntent) -> Unit)? = null

    /**
     * Asks the user for one-time write access to the given media rows so
     * the rename engine may touch files created by other apps. Returns
     * false below Android 11, without a bridge, or when denied.
     */
    suspend fun requestMediaWriteAccess(uris: List<android.net.Uri>): Boolean {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return false
        if (uris.isEmpty()) return false
        val launcher = launchWriteRequest ?: return false
        val pending = android.provider.MediaStore.createWriteRequest(appContext.contentResolver, uris)
        val deferred = kotlinx.coroutines.CompletableDeferred<Boolean>()
        writeGrant?.complete(false)
        writeGrant = deferred
        launcher(pending)
        return kotlinx.coroutines.withTimeoutOrNull(120_000L) { deferred.await() } ?: false
    }

    /** Resolves the pending consent dialog with the user's answer. */
    fun completeMediaWriteGrant(granted: Boolean) {
        writeGrant?.complete(granted)
        writeGrant = null
    }

    /** Local analysis + recognition + rename pipeline (R19–R23). */
    val analysisManager = AnalysisManager(
        appContext,
        database.songAnalysisDao(),
        connectivityObserver,
        settingsRepository,
        ::requestMediaWriteAccess,
    )
    /** Full tag editor (R25) — reuses the write-consent bridge above. */
    val tagEditor = com.djassemb00.alphamusic.data.tags.TagEditor(appContext) { uris ->
        requestMediaWriteAccess(uris)
    }

    val playerController = PlayerController(appContext) { connectivityObserver.isOnline.value }
}
