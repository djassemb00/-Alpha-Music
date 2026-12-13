package com.djassemb00.alphamusic.viewmodel

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.djassemb00.alphamusic.AlphaMusicApp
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

    val playback: StateFlow<PlaybackUiState> = controller.state

    /** Milliseconds left on the sleep timer, or null when inactive. */
    private val _sleepRemainingMs = MutableStateFlow<Long?>(null)
    val sleepRemainingMs: StateFlow<Long?> = _sleepRemainingMs.asStateFlow()

    /** Accent color extracted from the current album artwork, if any. */
    private val _dynamicColor = MutableStateFlow<Color?>(null)
    val dynamicColor: StateFlow<Color?> = _dynamicColor.asStateFlow()

    private var sleepJob: Job? = null
    private var lastArtworkUri: String? = null
    private var colorJob: Job? = null

    init {
        controller.connect()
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

    // -------------------------------------------------------- transport

    fun playPause() = controller.playPause()
    fun next() = controller.next()
    fun previous() = controller.previous()
    fun seekTo(positionMs: Long) = controller.seekTo(positionMs)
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
