package com.djassemb00.alphamusic.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.djassemb00.alphamusic.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Custom notification actions (R31): shuffle toggle. */
private const val ACTION_SHUFFLE = "com.djassemb00.alphamusic.action.SHUFFLE"
/** Custom notification actions (R31): repeat-mode cycle. */
private const val ACTION_REPEAT = "com.djassemb00.alphamusic.action.REPEAT"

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
 *
 * Since R31 the notification can carry opt-in shuffle/repeat actions
 * (custom layout commands, see Settings → Notification actions).
 *
 * Since R33 the audio sink runs through [GainAudioProcessor] — the
 * global pre-amp slider in Settings → Volume normalization.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private var mediaSession: MediaLibrarySession? = null
    private lateinit var browseTree: AutoBrowseTree
    private lateinit var player: ExoPlayer
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val shuffleCommand = SessionCommand(ACTION_SHUFFLE, android.os.Bundle())
    private val repeatCommand = SessionCommand(ACTION_REPEAT, android.os.Bundle())

    /** Shared with the audio sink so the settings slider applies live (R33). */
    private val gainProcessor = GainAudioProcessor()
    private val eqProcessor = EqualizerAudioProcessor()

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
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setRenderersFactory(object : DefaultRenderersFactory(this) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioOutputPlaybackParameters: Boolean,
                ): AudioSink =
                    DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioTrackPlaybackParams(
                            enableAudioOutputPlaybackParameters,
                        )
                        .setAudioProcessors(arrayOf(eqProcessor, gainProcessor))
                        .build()
            })
            .build()

        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int,
            ) {
                // R35: the equalizer runs in the sink chain
                // (EqualizerAudioProcessor); no session effect to attach.
            }
        })

        // Keep the notification action icons in step with the player (R31).
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED) ||
                    events.contains(Player.EVENT_REPEAT_MODE_CHANGED)
                ) {
                    mediaSession?.setCustomLayout(notificationButtons())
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
            .setCustomLayout(notificationButtons())
            .build()

        // Re-emit the layout when the settings toggles change, and keep
        // the pre-amp slider applied live (R31/R33).
        serviceScope.launch {
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                val settings = (application as com.djassemb00.alphamusic.AlphaMusicApp)
                    .container.settingsRepository
                gainProcessor.gainDb = settings.gainTenths.value / 10f
                com.djassemb00.alphamusic.data.repository.Scrobbler.token =
                    settings.lbToken.value
                com.djassemb00.alphamusic.data.repository.LibreFm.sessionKey =
                    settings.libreSessionKey.value
                kotlinx.coroutines.flow.combine(
                    settings.notifShuffle,
                    settings.notifRepeat,
                    settings.gainTenths,
                    settings.lbToken,
                    settings.libreSessionKey,
                ) { _, _, gain, token, libre -> Triple(gain, token, libre) }
                    .collect { (gain, token, libre) ->
                    gainProcessor.gainDb = gain / 10f
                    com.djassemb00.alphamusic.data.repository.Scrobbler.token = token
                    com.djassemb00.alphamusic.data.repository.LibreFm.sessionKey = libre
                    runCatching { mediaSession?.setCustomLayout(notificationButtons()) }
                }
            }
        }
    }

    /** Opt-in shuffle/repeat buttons for the media notification (R31). */
    private fun notificationButtons(): List<CommandButton> {
        val settings = (application as com.djassemb00.alphamusic.AlphaMusicApp)
            .container.settingsRepository
        val buttons = mutableListOf<CommandButton>()
        if (settings.notifShuffle.value) {
            buttons += CommandButton.Builder(
                if (player.shuffleModeEnabled) {
                    CommandButton.ICON_SHUFFLE_ON
                } else {
                    CommandButton.ICON_SHUFFLE_OFF
                },
            )
                .setSessionCommand(shuffleCommand)
                .setDisplayName(getString(R.string.shuffle))
                .build()
        }
        if (settings.notifRepeat.value) {
            buttons += CommandButton.Builder(
                when (player.repeatMode) {
                    Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
                    Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
                    else -> CommandButton.ICON_REPEAT_OFF
                },
            )
                .setSessionCommand(repeatCommand)
                .setDisplayName(getString(R.string.repeat))
                .build()
        }
        return buttons
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaSession

    /** Browse + playback callbacks for Android Auto (R24) and notification actions (R31). */
    private val libraryCallback = object : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(
                LibraryResult.ofItem(browseTree.root, params),
            )

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val item = browseTree.itemOf(mediaId)
            return if (item != null) {
                Futures.immediateFuture(LibraryResult.ofItem(item, null))
            } else {
                Futures.immediateFuture(
                    LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE),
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
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
            serviceScope.launch {
                val children = runCatching { browseTree.childrenOf(parentId) }.getOrNull()
                if (children == null) {
                    future.set(LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE))
                } else {
                    future.set(
                        LibraryResult.ofItemList(ImmutableList.copyOf(children), params),
                    )
                }
            }
            return future
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            // In-app queueing already carries URIs — pass through untouched.
            // Android Auto's playFromMediaId arrives as a URI-less item and
            // must be expanded to the full served queue (R24).
            val target = if (mediaItems.any { it.localConfiguration == null }) {
                mediaItems.firstOrNull()?.let { browseTree.queueFor(it.mediaId) }
                    ?.let { (queue, index) ->
                        MediaSession.MediaItemsWithStartPosition(
                            ImmutableList.copyOf(queue),
                            index,
                            0L,
                        )
                    }
            } else {
                null
            }
            return Futures.immediateFuture(
                target ?: MediaSession.MediaItemsWithStartPosition(
                    ImmutableList.copyOf(mediaItems),
                    startIndex,
                    startPositionMs,
                ),
            )
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> {
            val resolved = mediaItems.map { item ->
                if (item.localConfiguration != null) {
                    item
                } else {
                    browseTree.itemOf(item.mediaId) ?: item
                }
            }
            return Futures.immediateFuture(resolved)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> {
            val future = SettableFuture.create<LibraryResult<Void>>()
            serviceScope.launch {
                val count = runCatching { browseTree.search(query).size }.getOrDefault(0)
                session.notifySearchResultChanged(browser, query, count, params)
                future.set(LibraryResult.ofVoid())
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
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
            serviceScope.launch {
                val results = runCatching { browseTree.search(query) }.getOrDefault(emptyList())
                future.set(
                    LibraryResult.ofItemList(ImmutableList.copyOf(results), params),
                )
            }
            return future
        }

        /** Notification shuffle/repeat actions (R31). */
        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: android.os.Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_SHUFFLE -> player.shuffleModeEnabled = !player.shuffleModeEnabled
                ACTION_REPEAT -> player.repeatMode = when (player.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
                else -> return super.onCustomCommand(
                    session,
                    controller,
                    customCommand,
                    args,
                )
            }
            mediaSession?.setCustomLayout(notificationButtons())
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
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
