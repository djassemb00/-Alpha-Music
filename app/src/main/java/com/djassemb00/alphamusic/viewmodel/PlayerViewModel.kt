package com.djassemb00.alphamusic.viewmodel

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.djassemb00.alphamusic.AlphaMusicApp
import com.djassemb00.alphamusic.data.repository.Lyrics
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.playback.PlayerController
import com.djassemb00.alphamusic.ui.theme.ArtworkColorExtractor
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Player-facing state: playback controls plus the sleep timer.
 */
class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    val controller: PlayerController = (application as AlphaMusicApp).container.playerController
    private val lyricsRepository = (application as AlphaMusicApp).container.lyricsRepository

    val playback: StateFlow<PlaybackUiState> = controller.state

    /** Milliseconds left on the sleep timer, or null when inactive. */
    private val _sleepRemainingMs = MutableStateFlow<Long?>(null)
    val sleepRemainingMs: StateFlow<Long?> = _sleepRemainingMs.asStateFlow()

    /** Accent color extracted from the current album artwork, if any. */
    private val _dynamicColor = MutableStateFlow<Color?>(null)
    val dynamicColor: StateFlow<Color?> = _dynamicColor.asStateFlow()

    /** Whether the player shows remaining time instead of the total (#21). */
    val showRemainingTime: StateFlow<Boolean> =
        (application as AlphaMusicApp).container.settingsRepository.showRemainingTime

    private var sleepJob: Job? = null
    private var lastArtworkUri: String? = null
    private var colorJob: Job? = null

    // ---------------------------------------------------------- lyrics

    private val _lyrics = MutableStateFlow<Lyrics?>(null)
    val lyrics: StateFlow<Lyrics?> = _lyrics.asStateFlow()

    private val _lyricsLoading = MutableStateFlow(false)
    val lyricsLoading: StateFlow<Boolean> = _lyricsLoading.asStateFlow()

    /** True once a lyrics lookup finished without finding anything. */
    private val _lyricsNotFound = MutableStateFlow(false)
    val lyricsNotFound: StateFlow<Boolean> = _lyricsNotFound.asStateFlow()

    private var lyricsJob: Job? = null
    private var lyricsMediaId: String? = null
    private var lyricsTitle: String? = null
    private var lyricsArtist: String? = null
    private var lyricsDurationMs: Long = 0L

    /** Fetches lyrics for the given song (no-op when already loading it). */
    fun loadLyrics(mediaId: String?, title: String?, artist: String?, durationMs: Long) {
        if (mediaId == null || mediaId == lyricsMediaId) return
        lyricsMediaId = mediaId
        lyricsTitle = title
        lyricsArtist = artist
        lyricsDurationMs = durationMs
        _lyrics.value = null
        _lyricsNotFound.value = false
        lyricsJob?.cancel()
        if (title.isNullOrBlank()) {
            _lyricsLoading.value = false
            _lyricsNotFound.value = true
            return
        }
        lyricsJob = viewModelScope.launch {
            _lyricsLoading.value = true
            val result = lyricsRepository.lyricsFor(
                mediaId = mediaId,
                title = title,
                artist = artist.orEmpty(),
                durationMs = durationMs,
            )
            _lyrics.value = result
            _lyricsNotFound.value = result == null
            _lyricsLoading.value = false
        }
    }

    /**
     * Saves lyrics typed by the user for the current song — persisted
     * forever (works offline) and never overwritten by network results.
     */
    fun saveManualLyrics(text: String) {
        val mediaId = lyricsMediaId ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            val parsed = kotlinx.coroutines.withContext(
                kotlinx.coroutines.Dispatchers.IO,
            ) {
                lyricsRepository.saveManual(mediaId, text)
            }
            _lyrics.value = parsed
            _lyricsNotFound.value = false
            _lyricsLoading.value = false
        }
    }

    init {
        controller.connect()
        // Mirror the crossfade preference into the player.
        viewModelScope.launch {
            (application as AlphaMusicApp).container.settingsRepository.crossfadeMs.collect {
                controller.crossfadeMs = it
            }
        }
        // Mirror the gapless preference (#20): it suppresses crossfade.
        viewModelScope.launch {
            (application as AlphaMusicApp).container.settingsRepository.gaplessEnabled.collect {
                controller.gaplessEnabled = it
            }
        }
        // Re-extract the accent color whenever the artwork changes.
        viewModelScope.launch {
            playback.collect { state ->
                if (state.artworkUri != lastArtworkUri) {
                    lastArtworkUri = state.artworkUri
                    val uri = state.artworkUri
                    colorJob?.cancel()
                    colorJob = viewModelScope.launch {
                        _dynamicColor.value = ArtworkColorExtractor.extract(
                            getApplication(),
                            uri,
                        )
                    }
                }
            }
        }
    }

    init {
        // Mirror now-playing state to the watch (R32).
        viewModelScope.launch {
            val dataClient = com.google.android.gms.wearable.Wearable.getDataClient(
                getApplication<Application>(),
            )
            playback.collect { state ->
                runCatching {
                    val request = com.google.android.gms.wearable.PutDataMapRequest
                        .create("/alpha/state")
                        .apply {
                            dataMap.putString("t", state.title ?: "")
                            dataMap.putString("a", state.artist ?: "")
                            dataMap.putBoolean("p", state.isPlaying)
                            dataMap.putLong("ts", System.currentTimeMillis())
                        }
                        .asPutDataRequest()
                        .setUrgent()
                    dataClient.putDataItem(request)
                }
            }
        }
    }

    private var wasOnline = true

    init {
        // Pause live playback the moment the connection drops (R17).
        viewModelScope.launch {
            val connectivity = (application as AlphaMusicApp).container.connectivityObserver
            connectivity.isOnline.collect { online ->
                if (wasOnline && !online) {
                    val state = controller.state.value
                    val liveNow = state.streamUrl != null ||
                        state.mediaId?.startsWith("live-") == true ||
                        state.mediaId?.startsWith("stream-") == true
                    if (liveNow && state.isPlaying) {
                        controller.pause()
                        android.widget.Toast.makeText(
                            getApplication<Application>(),
                            getApplication<Application>().getString(
                                com.djassemb00.alphamusic.R.string.connection_lost,
                            ),
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
                wasOnline = online
            }
        }
    }

    // -------------------------------------------------------- transport

    fun playPause() {
        val cast = controller.cast
        if (cast.casting.value) cast.playPause() else controller.playPause()
    }

    fun next() {
        val cast = controller.cast
        if (cast.casting.value) cast.next() else controller.next()
    }

    fun previous() {
        val cast = controller.cast
        if (cast.casting.value) cast.previous() else controller.previous()
    }

    fun seekTo(positionMs: Long) {
        val cast = controller.cast
        if (cast.casting.value) cast.seekTo(positionMs) else controller.seekTo(positionMs)
    }
    fun toggleShuffle() = controller.toggleShuffle()
    fun cycleRepeatMode() = controller.cycleRepeatMode()

    // ------------------------------------------------------ sleep timer

    fun startSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        val totalMs = minutes * 60_000L
        val endAt = System.currentTimeMillis() + totalMs
        _sleepRemainingMs.value = totalMs
        sleepJob = viewModelScope.launch {
            while (true) {
                delay(1_000)
                val remaining = endAt - System.currentTimeMillis()
                if (remaining <= 0) {
                    controller.pause()
                    _sleepRemainingMs.value = null
                    break
                }
                _sleepRemainingMs.value = remaining
            }
        }
    }

    fun cancelSleepTimer() {
        sleepJob?.cancel()
        sleepJob = null
        _sleepRemainingMs.value = null
    }

    override fun onCleared() {
        sleepJob?.cancel()
        super.onCleared()
    }
}
