package com.djassemb00.alphamusic.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service that owns the [ExoPlayer] instance.
 *
 * Media3 turns this into the app's background playback pipeline: a media
 * notification with playback controls, audio focus handling, and support
 * for headset / Bluetooth media buttons (MEDIA_BUTTON intents are routed to
 * the session automatically). It also hooks the audio session up to the
 * in-app equalizer.
 *
 * Since R24 the service is a [MediaLibraryService]: Android Auto (and any
 * other MediaBrowser) can browse the library tree served by
 * [AutoBrowseTree] and start playback from it.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private var mediaSession: MediaLibrarySession? = null
    private lateinit var browseTree: AutoBrowseTree
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()

        EqualizerManager.init(this)

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        // Gapless (#20): ExoPlayer trims container padding itself, and the
        // app-level toggle suppresses the crossfade ramp (PlayerController)
        // so nothing fades between consecutive tracks.
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int,
            ) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                    EqualizerManager.attach(audioSessionId)
                } else {
                    EqualizerManager.detach()
                }
            }
        })

        browseTree = AutoBrowseTree(this)

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, com.djassemb00.alphamusic.MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        mediaSession = MediaLibrarySession.Builder(this, player, libraryCallback)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaSession

    /** Browse + playback callbacks for Android Auto (R24). */
    private val libraryCallback = object : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<MediaLibraryService.LibraryResult<MediaItem>> =
            Futures.immediateFuture(
                MediaLibraryService.LibraryResult.ofItem(browseTree.root, params),
            )

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<MediaLibraryService.LibraryResult<MediaItem>> {
            val item = browseTree.itemOf(mediaId)
            return if (item != null) {
                Futures.immediateFuture(
                    MediaLibraryService.LibraryResult.ofItem(item, null),
                )
            } else {
                Futures.immediateFuture(
                    MediaLibraryService.LibraryResult.ofError(
                        MediaLibraryService.LibraryResult.RESULT_ERROR_BAD_VALUE,
                    ),
                )
            }
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<MediaLibraryService.LibraryResult<ImmutableList<MediaItem>>> {
            val future =
                SettableFuture.create<MediaLibraryService.LibraryResult<ImmutableList<MediaItem>>>()
            serviceScope.launch {
                val children = runCatching { browseTree.childrenOf(parentId) }.getOrNull()
                if (children == null) {
                    future.set(
                        MediaLibraryService.LibraryResult.ofError(
                            MediaLibraryService.LibraryResult.RESULT_ERROR_BAD_VALUE,
                        ),
                    )
                } else {
                    future.set(
                        MediaLibraryService.LibraryResult.ofItemList(
                            ImmutableList.copyOf(children),
                            params,
                        ),
                    )
                }
            }
            return future
        }

        override fun onPlayFromMediaId(
            session: MediaSession,
            mediaId: String,
            params: Bundle?,
        ): ListenableFuture<SessionResult> {
            val player = mediaSession?.player
            val queue = browseTree.queueFor(mediaId)
            if (player == null || queue == null) {
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE))
            }
            player.setMediaItems(queue.first, queue.second, 0L)
            player.prepare()
            player.play()
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<MediaLibraryService.LibraryResult<Void>> {
            val future = SettableFuture.create<MediaLibraryService.LibraryResult<Void>>()
            serviceScope.launch {
                val count = runCatching { browseTree.search(query).size }.getOrDefault(0)
                session.notifySearchResultChanged(browser, query, count, params)
                future.set(MediaLibraryService.LibraryResult.ofVoid())
            }
            return future
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<MediaLibraryService.LibraryResult<ImmutableList<MediaItem>>> {
            val future =
                SettableFuture.create<MediaLibraryService.LibraryResult<ImmutableList<MediaItem>>>()
            serviceScope.launch {
                val results = runCatching { browseTree.search(query) }.getOrDefault(emptyList())
                future.set(
                    MediaLibraryService.LibraryResult.ofItemList(
                        ImmutableList.copyOf(results),
                        params,
                    ),
                )
            }
            return future
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        EqualizerManager.detach()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
