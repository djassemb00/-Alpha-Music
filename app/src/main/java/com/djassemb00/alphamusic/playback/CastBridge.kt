package com.djassemb00.alphamusic.playback

import android.content.Context
import android.net.Uri
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.images.WebImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One queue entry ready for the Cast receiver (R28). */
data class CastableItem(
    val uri: String,
    val title: String,
    val artist: String,
    val artwork: String?,
)

/**
 * Cast bridge (R28): mirrors the current queue to a Cast device using
 * the default media receiver. When a session starts the current track
 * loads on the device and local playback yields; transport actions are
 * routed here by PlayerViewModel while [casting] is true. Degrades to a
 * no-op when Google Play services or a receiver is unavailable.
 */
class CastBridge(
    context: Context,
    private val player: PlayerController,
) {
    private val appContext = context.applicationContext
    private val castContext = runCatching {
        CastContext.getSharedInstance(appContext)
    }.getOrNull()

    private val _casting = MutableStateFlow(false)
    /** True while a Cast session is connected. */
    val casting: StateFlow<Boolean> = _casting.asStateFlow()

    private val _castPlaying = MutableStateFlow(false)
    /** True while the Cast device is actively playing. */
    val castPlaying: StateFlow<Boolean> = _castPlaying.asStateFlow()

    private var queue: List<CastableItem> = emptyList()
    private var index: Int = 0

    private val listener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) {
            _casting.value = true
            startCurrent()
        }

        override fun onSessionResuming(session: CastSession, sessionId: String) {
            _casting.value = true
        }

        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
            _casting.value = true
        }

        override fun onSessionEnded(session: CastSession, error: Int) {
            _casting.value = false
            _castPlaying.value = false
        }

        override fun onSessionStarting(session: CastSession) = Unit
        override fun onSessionStartFailed(session: CastSession, error: Int) = Unit
        override fun onSessionSuspended(session: CastSession, reason: Int) = Unit
        override fun onSessionEnding(session: CastSession) = Unit
        override fun onSessionResumeFailed(session: CastSession, error: Int) = Unit
    }

    init {
        runCatching {
            castContext?.sessionManager?.addSessionManagerListener(
                listener,
                CastSession::class.java,
            )
        }
    }

    /** Called when a device connects: hand the current track to it. */
    private fun startCurrent() {
        if (!player.state.value.hasMedia) return
        queue = player.castableQueue()
        index = player.queueSnapshot().indexOfFirst { it.isCurrent }.coerceAtLeast(0)
        player.pause()
        loadIndex()
    }

    private fun remote(): RemoteMediaClient? = runCatching {
        castContext?.sessionManager?.currentCastSession?.remoteMediaClient
    }.getOrNull()

    /** Loads queue[index] on the Cast device (autoplay). */
    private fun loadIndex() {
        val client = remote() ?: return
        val item = queue.getOrNull(index) ?: return
        val metadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_MUSIC_TRACK).apply {
            putString(MediaMetadata.KEY_TITLE, item.title)
            putString(MediaMetadata.KEY_ARTIST, item.artist)
            // The receiver can only fetch http(s) artwork, not content://.
            item.artwork?.let { art ->
                if (art.startsWith("http")) addImage(WebImage(Uri.parse(art)))
            }
        }
        val info = MediaInfo.Builder(item.uri)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(contentTypeFor(item.uri))
            .setMetadata(metadata)
            .build()
        runCatching { client.load(info) }
        _castPlaying.value = true
    }

    /** Local content:// URIs report their MIME via MediaStore; URLs guess. */
    private fun contentTypeFor(url: String): String {
        if (url.startsWith("content://")) {
            runCatching {
                appContext.contentResolver.getType(Uri.parse(url))
            }.getOrNull()?.let { return it }
        }
        val ext = url.substringAfterLast('.', "").substringBefore('?').lowercase()
        return when (ext) {
            "mp3" -> "audio/mpeg"
            "m4a", "aac", "mp4" -> "audio/mp4"
            "flac" -> "audio/flac"
            "ogg", "oga", "opus" -> "audio/ogg"
            "wav" -> "audio/wav"
            "webm" -> "audio/webm"
            else -> "audio/mpeg"
        }
    }

    // ------------------------------------------------------------ transport

    fun playPause() {
        val client = remote() ?: return
        runCatching {
            if (client.isPlaying) {
                client.pause()
                _castPlaying.value = false
            } else {
                client.play()
                _castPlaying.value = true
            }
        }
    }

    fun seekTo(positionMs: Long) {
        runCatching { remote()?.seek(positionMs) }
    }

    fun next() {
        if (index < queue.lastIndex) {
            index++
            loadIndex()
        } else {
            runCatching { remote()?.stop() }
            _castPlaying.value = false
        }
    }

    fun previous() {
        if (index > 0) {
            index--
            loadIndex()
        } else {
            runCatching { remote()?.seek(0L) }
            _castPlaying.value = true
        }
    }
}
