package com.djassemb00.alphamusic.playback

import android.content.Context
import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One equalizer band with its frequency label and current level. */
data class EqBand(
    val index: Short,
    val freqLabel: String,
    val level: Int,
    val minLevel: Int,
    val maxLevel: Int,
)

/** Snapshot of the equalizer for the UI. */
data class EqualizerState(
    val available: Boolean = false,
    val enabled: Boolean = false,
    val presetNames: List<String> = emptyList(),
    /** Index into [presetNames], or -1 for a custom curve. */
    val activePreset: Int = -1,
    val bands: List<EqBand> = emptyList(),
)

/**
 * Process-wide bridge between the playback service (which owns the audio
 * session) and the UI. Attaches a platform [Equalizer] effect to the
 * player's audio session and persists the user's settings.
 */
object EqualizerManager {

    private const val PREFS = "alpha_equalizer"
    private val lock = Any()
    private var appContext: Context? = null
    private var equalizer: Equalizer? = null

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
        publish()
    }

    fun attach(audioSessionId: Int) {
        synchronized(lock) {
            releaseLocked()
            if (audioSessionId != 0) { // C.AUDIO_SESSION_ID_UNSET
                runCatching {
                    val eq = Equalizer(0, audioSessionId)
                    equalizer = eq
                    applyPreferencesLocked(eq)
                }.onFailure { equalizer = null }
            }
            publish()
        }
    }

    fun detach() {
        synchronized(lock) {
            releaseLocked()
            publish()
        }
    }

    fun setEnabled(enabled: Boolean) {
        synchronized(lock) {
            prefs()?.edit()?.putBoolean("enabled", enabled)?.apply()
            runCatching { equalizer?.enabled = enabled }
            publish()
        }
    }

    fun setPreset(index: Int) {
        synchronized(lock) {
            prefs()?.edit()?.putInt("preset", index)?.remove("bands")?.apply()
            runCatching { equalizer?.usePreset(index.toShort()) }
            publish()
        }
    }

    fun setBandLevel(band: Short, level: Int) {
        synchronized(lock) {
            runCatching { equalizer?.setBandLevel(band, level.toShort()) }
            val updated = _state.value.bands.map {
                if (it.index == band) it.copy(level = level) else it
            }
            val encoded = updated.joinToString(",") { "${it.index}:${it.level}" }
            prefs()?.edit()
                ?.putInt("preset", -1)
                ?.putString("bands", encoded)
                ?.apply()
            publish()
        }
    }

    // ------------------------------------------------------------- private

    private fun prefs() =
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun releaseLocked() {
        equalizer?.let { runCatching { it.release() } }
        equalizer = null
    }

    private fun applyPreferencesLocked(eq: Equalizer) {
        val p = prefs() ?: return
        runCatching { eq.enabled = p.getBoolean("enabled", false) }
        val bands = p.getString("bands", null)
        if (!bands.isNullOrBlank()) {
            bands.split(',').forEach { pair ->
                val parts = pair.split(':')
                if (parts.size == 2) {
                    runCatching {
                        eq.setBandLevel(parts[0].toShort(), parts[1].toShort())
                    }
                }
            }
        } else {
            val preset = p.getInt("preset", -1)
            if (preset in 0 until eq.numberOfPresets) {
                runCatching { eq.usePreset(preset.toShort()) }
            }
        }
    }

    private fun publish() {
        val eq = equalizer
        val p = prefs()
        val enabled = p?.getBoolean("enabled", false) ?: false
        val activePreset = p?.getInt("preset", -1) ?: -1
        if (eq == null) {
            _state.value = EqualizerState(
                available = false,
                enabled = enabled,
                activePreset = activePreset,
            )
            return
        }
        val range = runCatching { eq.bandLevelRange }.getOrDefault(shortArrayOf(0, 0))
        val min = range.getOrElse(0) { 0 }.toInt()
        val max = range.getOrElse(1) { 0 }.toInt()
        val bands = runCatching {
            (0 until eq.numberOfBands).map { i ->
                val s = i.toShort()
                EqBand(
                    index = s,
                    freqLabel = freqLabel(runCatching { eq.getCenterFreq(s) }.getOrDefault(0)),
                    level = runCatching { eq.getBandLevel(s) }.getOrDefault(0).toInt(),
                    minLevel = min,
                    maxLevel = max,
                )
            }
        }.getOrDefault(emptyList())
        val presetNames = runCatching {
            (0 until eq.numberOfPresets).map { i -> eq.getPresetName(i.toShort()) }
        }.getOrDefault(emptyList())
        _state.value = EqualizerState(
            available = true,
            enabled = enabled,
            presetNames = presetNames,
            activePreset = activePreset,
            bands = bands,
        )
    }

    private fun freqLabel(milliHz: Int): String {
        val hz = milliHz / 1000
        return if (hz >= 1000) "${hz / 1000} kHz" else "$hz Hz"
    }
}
