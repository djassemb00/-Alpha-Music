package com.djassemb00.alphamusic.data.tags

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * R36 — per-track ReplayGain bridge between the library and the audio
 * pipeline.
 *
 * [onSongChanged] is called by [com.djassemb00.alphamusic.playback.PlayerController]
 * on every state sync: a cache hit updates [activeGainDb] immediately, a
 * miss triggers one background read that applies only if the same song is
 * still active. [com.djassemb00.alphamusic.playback.GainAudioProcessor] adds
 * [activeGainDb] to the user pre-amp on every buffer, so track gains are
 * live without restarting playback. Blank/no tag =0 dB — never harms.
 */
object ReplayGainCache {

    // R46 — non-null values on purpose: ConcurrentHashMap.put throws a
    // NullPointerException on null, which used to kill the process for
    // every song without a ReplayGain tag (and every live song).
    private val cache = ConcurrentHashMap<String, Float>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var currentId: String? = null

    /** Effective track gain in dB for the active song — read per buffer. */
    @Volatile
    var activeGainDb: Float = 0f
        private set

    fun onSongChanged(context: Context, mediaId: String?) {
        if (mediaId == currentId) return
        currentId = mediaId
        if (mediaId == null) {
            activeGainDb = 0f
            return
        }
        val hit = cache[mediaId]
        if (hit != null) {
            activeGainDb = hit
            return
        }
        // Unknown yet — play neutral until the read lands.
        activeGainDb = 0f
        val app = context.applicationContext
        scope.launch {
            try {
                // No tag / unreadable file = neutral0 dB, cached so the
                // file is not re-read on every state sync.
                val gain = ReplayGainReader.readGain(app, mediaId) ?: 0f
                cache[mediaId] = gain
                if (currentId == mediaId) {
                    activeGainDb = gain
                }
            } catch (t: Throwable) {
                Log.w("ReplayGainCache", "read failed: $t")
            }
        }
    }
}
