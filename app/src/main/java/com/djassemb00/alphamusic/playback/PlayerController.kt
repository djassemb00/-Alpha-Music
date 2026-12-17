package com.djassemb00.alphamusic.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import android.util.Log
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.model.LiveSong
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.data.model.Stream
import com.djassemb00.alphamusic.data.repository.JamCenter
import com.djassemb00.alphamusic.data.repository.Scrobbler
import com.djassemb00.alphamusic.widget.AlphaMusicWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** MediaMetadata extras key carrying the online stream url (R15 download). */
const val EXTRA_STREAM_URL = "stream_url"

/** Snapshot of everything the UI needs to render the player. */
data class PlaybackUiState(
    val isPlaying: Boolean = false,
    val title: String? = null,
    val artist: String? = null,
    val artworkUri: String? = null,
    val mediaId: String? = null,
    /** Direct stream url of the current online song (null for local/radio). */
    val streamUrl: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val queueSize: Int = 0,
    /** Current playback speed (1.0 = normal), for the speed menu. */
    val playbackSpeed: Float = 1f,
) {
    val hasMedia: Boolean get() = title != null
}

/** One row of the playback queue, shown in the Now Playing queue sheet. */
data class QueueEntry(
    val index: Int,
    val mediaId: String,
    val title: String,
    val artist: String,
    val isCurrent: Boolean,
)

/** A queue item that may be a local file or an online (live) song. */
sealed class Playable {
    abstract val mediaId: String

    data class Local(val song: Song) : Playable() {
        override val mediaId: String get() = song.mediaId
    }

    data class Online(val song: LiveSong) : Playable() {
        override val mediaId: String get() = song.mediaId
    }
}

/**
 * Process-wide bridge between the UI and the [MediaController] connected to
 * [PlaybackService]. Owns the controller lifecycle and mirrors player state
 * into [state].
 */
class PlayerController(
    context: Context,
    /** Live connectivity probe used to guard online playback (R17). */
    private val isOnline: () -> Boolean = { true },
) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var connecting = false
    private var positionJob: Job? = null

    /**
     * Crossfade duration in milliseconds (0 = off), mirrored from the
     * settings by [com.djassemb00.alphamusic.viewmodel.PlayerViewModel].
     * Fades are applied by [fadeJob] with a short volume ramp at both
     * ends of every track.
     */
    var crossfadeMs: Int = 0

    /**
     * When gapless playback is on (#20), track transitions must stay
     * seamless, so the crossfade volume ramp is suppressed.
     */
    var gaplessEnabled: Boolean = true

    /** Cast bridge (R28) — transport routes here while a session is active. */
    val cast = CastBridge(appContext, this)

    private val fadeJob: Job = scope.launch {
        while (true) {
            val fade = if (gaplessEnabled) 0 else crossfadeMs
            val player = controller
            if (player == null || fade <= 0) {
                if (player != null && player.volume != 1f) player.volume = 1f
                delay(500)
                continue
            }
            if (!player.isPlaying) {
                if (player.volume != 1f) player.volume = 1f
                delay(250)
                continue
            }
            val duration = player.duration
            val position = player.currentPosition
            if (duration > 0) {
                val volume = when {
                    position < fade -> position.toFloat() / fade
                    position > duration - fade -> (duration - position).toFloat() / fade
                    else -> 1f
                }.coerceIn(0f, 1f)
                if (player.volume != volume) player.volume = volume
            }
            delay(50)
        }
    }

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncState()
        }

        override fun onPlayerError(error: PlaybackException) {
            // Surface failures (offline live song, corrupt file, ...) instead
            // of failing silently.
            Toast.makeText(
                appContext,
                appContext.getString(R.string.playback_error),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun connect() {
        if (controller != null || connecting) return
        connecting = true
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        val mainExecutor = ContextCompat.getMainExecutor(appContext)
        future.addListener(
            {
                runCatching {
                    val c = future.get()
                    controller?.removeListener(listener)
                    controller = c
                    c.addListener(listener)
                    syncState()
                }
                connecting = false
            },
            mainExecutor,
        )
    }

    fun release() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller?.removeListener(listener)
        controller = null
        positionJob?.cancel()
    }

    // ---------------------------------------------------------------- queue

    /** Plays [songs] starting at [startIndex], replacing the current queue. */
    fun playSongs(songs: List<Song>, startIndex: Int = 0) {
        val player = controller ?: return
        if (songs.isEmpty()) return
        val items = songs.map { it.toMediaItem() }
        val index = startIndex.coerceIn(items.indices)
        player.setMediaItems(items, index, 0L)
        prepareAndPlay(player)
    }

    /**
     * Queue of the last live songs handed to the player — lets the UI
     * resolve the current online song (e.g. for the favorite heart).
     */
    var liveQueue: List<LiveSong> = emptyList()
        private set

    /** Plays a queue of online (live) songs starting at [startIndex]. */
    fun playLiveSongs(songs: List<LiveSong>, startIndex: Int = 0, shuffle: Boolean = false) {
        val player = controller ?: return
        if (songs.isEmpty()) return
        if (!isOnline()) {
            toastConnectionLost()
            return
        }
        liveQueue = songs
        val items = songs.map { it.toMediaItem() }
        val index = startIndex.coerceIn(items.indices)
        player.setMediaItems(items, index, 0L)
        if (shuffle) player.shuffleModeEnabled = true
        prepareAndPlay(player)
    }

    /**
     * Plays a queue that may mix local and online songs (e.g. a playlist
     * containing both), preserving their order.
     */
    fun playMixed(items: List<Playable>, startIndex: Int = 0) {
        val player = controller ?: return
        if (items.isEmpty()) return
        if (items.any { it is Playable.Online } && !isOnline()) {
            toastConnectionLost()
            return
        }
        liveQueue = items.filterIsInstance<Playable.Online>().map { it.song }
        val mediaItems = items.map {
            when (it) {
                is Playable.Local -> it.song.toMediaItem()
                is Playable.Online -> it.song.toMediaItem()
            }
        }
        val index = startIndex.coerceIn(mediaItems.indices)
        player.setMediaItems(mediaItems, index, 0L)
        prepareAndPlay(player)
    }

    /** Builds a one-item queue for an internet stream. */
    fun playStream(stream: Stream) {
        val player = controller ?: return
        if (!isOnline()) {
            toastConnectionLost()
            return
        }
        val item = MediaItem.Builder()
            .setUri(stream.url)
            .setMediaId("stream-${stream.id}")
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(stream.name)
                    .setArtist("بث مباشر")
                    .build(),
            )
            .build()
        player.setMediaItems(listOf(item), 0, 0L)
        prepareAndPlay(player)
    }

    /** Shown when an online queue is tapped without a connection (R17). */
    private fun toastConnectionLost() {
        Toast.makeText(
            appContext,
            appContext.getString(R.string.connection_lost),
            Toast.LENGTH_SHORT,
        ).show()
    }

    private fun prepareAndPlay(player: Player) {
        runCatching {
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.playWhenReady = true
            player.play()
        }.onFailure {
            Log.w("PlayerController", "prepare/play failed: $it")
            Toast.makeText(
                appContext,
                appContext.getString(R.string.playback_error),
                Toast.LENGTH_SHORT,
            ).show()
        }
        syncState()
    }

    // ------------------------------------------------------------- controls

    fun playPause() {
        val player = controller ?: return
        if (player.isPlaying) player.pause() else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
        syncState()
    }

    fun pause() {
        controller?.pause()
        syncState()
    }

    fun next() {
        controller?.seekToNextMediaItem()
        syncState()
    }

    fun previous() {
        val player = controller ?: return
        if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
        } else {
            player.seekTo(0)
        }
        syncState()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
        syncState()
    }

    fun toggleShuffle() {
        val player = controller ?: return
        player.shuffleModeEnabled = !player.shuffleModeEnabled
        syncState()
    }

    fun cycleRepeatMode() {
        val player = controller ?: return
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        syncState()
    }

    /** Snapshot of the whole playback queue for the queue sheet. */
    fun queueSnapshot(): List<QueueEntry> {
        val player = controller ?: return emptyList()
        return (0 until player.mediaItemCount).map { i ->
            val item = player.getMediaItemAt(i)
            QueueEntry(
                index = i,
                mediaId = item.mediaId,
                title = item.mediaMetadata.title?.toString()
                    .orEmpty()
                    .ifBlank { "—" },
                artist = item.mediaMetadata.artist?.toString().orEmpty(),
                isCurrent = i == player.currentMediaItemIndex,
            )
        }
    }

    /** Queue entries for the Cast receiver: uri + metadata (R28). */
    fun castableQueue(): List<CastableItem> {
        val player = controller ?: return emptyList()
        return (0 until player.mediaItemCount).mapNotNull { i ->
            val item = player.getMediaItemAt(i)
            val uri = item.localConfiguration?.uri?.toString() ?: return@mapNotNull null
            CastableItem(
                uri = uri,
                title = item.mediaMetadata.title?.toString().orEmpty(),
                artist = item.mediaMetadata.artist?.toString().orEmpty(),
                artwork = item.mediaMetadata.artworkUri?.toString(),
            )
        }
    }

    /** Jumps to an item of the current queue by index. */
    fun seekToItem(index: Int) {
        val player = controller ?: return
        if (index in 0 until player.mediaItemCount) {
            player.seekTo(index, 0L)
            syncState()
        }
    }

    /** Sets the playback speed (0.5×–2×) for podcasts and lectures (#19). */
    fun setPlaybackSpeed(speed: Float) {
        val player = controller ?: return
        player.setPlaybackParameters(androidx.media3.common.PlaybackParameters(speed))
        syncState()
    }

    /** Moves a queue item — drag & drop reordering in the queue sheet. */
    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val player = controller ?: return
        if (fromIndex == toIndex) return
        if (fromIndex !in 0 until player.mediaItemCount) return
        if (toIndex !in 0 until player.mediaItemCount) return
        player.moveMediaItem(fromIndex, toIndex)
        syncState()
    }

    // ---------------------------------------------------------------- state

    private fun syncState() {
        val player = controller
        if (player == null) {
            _state.value = PlaybackUiState()
            runCatching { Scrobbler.observe(_state.value) }
                .onFailure { Log.w("PlayerController", "observe: $it") }
            positionJob?.cancel()
            return
        }
        val metadata = player.currentMediaItem?.mediaMetadata
        val previous = _state.value
        val next = PlaybackUiState(
            isPlaying = player.isPlaying,
            title = metadata?.title?.toString(),
            artist = metadata?.artist?.toString(),
            artworkUri = metadata?.artworkUri?.toString(),
            mediaId = player.currentMediaItem?.mediaId,
            streamUrl = metadata?.extras?.getString(EXTRA_STREAM_URL),
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = player.duration.takeIf { it > 0 } ?: 0L,
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            queueSize = player.mediaItemCount,
            playbackSpeed = player.playbackParameters.speed,
        )
        _state.value = next
        // R45 — every side effect is isolated: one failing observer must
        // never take the whole process down on a song tap.
        runCatching { Scrobbler.observe(next) }
            .onFailure { Log.w("PlayerController", "observe: $it") }
        runCatching { JamCenter.onPlayerState(next) }
            .onFailure { Log.w("PlayerController", "jam: $it") }
        runCatching {
            com.djassemb00.alphamusic.data.tags.ReplayGainCache.onSongChanged(appContext, next.mediaId)
        }.onFailure { Log.w("PlayerController", "replaygain: $it") }
        // Keep the home screen widget in step with what is playing (#27).
        if (previous.isPlaying != next.isPlaying ||
            previous.mediaId != next.mediaId ||
            previous.title != next.title
        ) {
            runCatching { AlphaMusicWidgetProvider.updateSelf(appContext) }
                .onFailure { Log.w("PlayerController", "widget: $it") }
        }
        runCatching { updatePositionTicker(player.isPlaying) }
            .onFailure { Log.w("PlayerController", "ticker: $it") }
    }

    private fun updatePositionTicker(playing: Boolean) {
        if (playing && positionJob?.isActive != true) {
            positionJob = scope.launch {
                while (isActive) {
                    delay(500)
                    val player = controller ?: break
                    val current = _state.value
                    _state.value = current.copy(
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = player.duration.takeIf { it > 0 } ?: current.durationMs,
                    )
                    Scrobbler.observe(_state.value)
                    JamCenter.onPlayerState(_state.value)
                }
            }
        } else if (!playing) {
            positionJob?.cancel()
            positionJob = null
        }
    }

    private fun Song.toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(artworkUri)
                    .build(),
            )
            .build()

    private fun LiveSong.toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(Uri.parse(streamUrl))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setArtworkUri(artworkUrl?.let(Uri::parse))
                    .setExtras(androidx.core.os.bundleOf(EXTRA_STREAM_URL to streamUrl))
                    .build(),
            )
            .build()
}
