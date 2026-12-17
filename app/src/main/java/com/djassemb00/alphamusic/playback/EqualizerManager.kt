package com.djassemb00.alphamusic.playback

import android.content.Context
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
    /** Stereo width in permille:1000 = normal,0 = mono,2000 = extra wide. */
    val width: Int = 1000,
)

/**
 * R35 — process-wide bridge between the UI and the in-house DSP
 * ([EqualizerAudioProcessor]).
 *
 * Replaces the platform `android.media.audiofx.Equalizer`: the levels are
 * persisted under the same preferences as before (enabled / preset /
 * bands) and mirrored into [dspEnabled] + [dspGainsMb], which the audio
 * processor re-reads on every buffer — changes are audible live. The DSP
 * is always available (unlike the platform effect), so [EqualizerState.available]
 * is now unconditionally true.
 */
object EqualizerManager {

    private const val PREFS = "alpha_equalizer"
    private const val MIN_MB = -1500
    private const val MAX_MB = 1500

    /** MilliBel levels of the10 bands; read per buffer by the processor. */
    @Volatile
    var dspGainsMb: IntArray = IntArray(EqualizerAudioProcessor.BANDS)

    /** Read per buffer by the processor. */
    @Volatile
    var dspEnabled: Boolean = false

    /** Stereo width in permille; read per buffer by the processor. */
    @Volatile
    var dspWidthPermille: Int = 1000

    private var appContext: Context? = null

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    /** Fixed graphic-EQ centre frequencies, Hz. */
    private val frequencies = intArrayOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
    private val freqLabels = arrayOf(
        "31 Hz", "62 Hz", "125 Hz", "250 Hz", "500 Hz",
        "1 kHz", "2 kHz", "4 kHz", "8 kHz", "16 kHz",
    )

    /** Built-in presets in milliBels (±100 = ±1 dB). */
    private val presetNames = listOf(
        "Flat", "Pop", "Rock", "Jazz", "Classical",
        "Dance", "Bass Boost", "Treble Boost", "Vocal", "Electronic",
    )
    private val presets: List<IntArray> = listOf(
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(-100, 200, 400, 400, 200, 0, -100, -100, -100, -100),
        intArrayOf(400, 300, 100, 0, -100, -100, 0, 200, 300, 400),
        intArrayOf(300, 200, 0, 100, -100, -100, 0, 100, 200, 300),
        intArrayOf(400, 300, 0, 0, -100, -100, 0, 0, 200, 300),
        intArrayOf(500, 400, 100, 0, 0, 0, -100, -100, 300, 400),
        intArrayOf(600, 500, 300, 100, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 100, 300, 500, 600, 600),
        intArrayOf(-100, -100, 0, 200, 400, 400, 300, 100, 0, -100),
        intArrayOf(500, 400, 100, 0, -100, -100, 100, 0, 300, 500),
    )

    fun init(context: Context) {
        appContext = context.applicationContext
        loadFromPrefs()
        publish()
    }

    /** Kept for call-site compatibility — the DSP lives in the sink chain. */
    fun detach() {
        // Nothing to release: EqualizerAudioProcessor is always attached.
    }

    fun setEnabled(enabled: Boolean) {
        prefs()?.edit()?.putBoolean("enabled", enabled)?.apply()
        dspEnabled = enabled
        publish()
    }

    fun setWidth(permille: Int) {
        val clamped = permille.coerceIn(0, 2000)
        prefs()?.edit()?.putInt("width", clamped)?.apply()
        dspWidthPermille = clamped
        publish()
    }

    fun setPreset(index: Int) {
        val preset = presets.getOrNull(index) ?: return
        prefs()?.edit()?.putInt("preset", index)?.remove("bands")?.apply()
        dspGainsMb = preset.copyOf()
        publish()
    }

    fun setBandLevel(band: Short, level: Int) {
        val clamped = level.coerceIn(MIN_MB, MAX_MB)
        val updated = dspGainsMb.copyOf()
        if (band in 0 until updated.size) {
            updated[band.toInt()] = clamped
        }
        dspGainsMb = updated
        val encoded = updated.withIndex()
            .filter { it.value != 0 }
            .joinToString(",") { "${it.index}:${it.value}" }
        prefs()?.edit()
            ?.putInt("preset", -1)
            ?.putString("bands", encoded)
            ?.apply()
        publish()
    }

    // ------------------------------------------------------------- private

    private fun prefs() =
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun loadFromPrefs() {
        val p = prefs() ?: return
        dspEnabled = p.getBoolean("enabled", false)
        dspWidthPermille = p.getInt("width", 1000).coerceIn(0, 2000)
        val bands = p.getString("bands", null)
        val gains = IntArray(EqualizerAudioProcessor.BANDS)
        if (!bands.isNullOrBlank()) {
            bands.split(',').forEach { pair ->
                val parts = pair.split(':')
                if (parts.size == 2) {
                    val idx = parts[0].toIntOrNull()
                    val v = parts[1].toIntOrNull()
                    if (idx != null && idx in gains.indices && v != null) {
                        gains[idx] = v.coerceIn(MIN_MB, MAX_MB)
                    }
                }
            }
        } else {
            val preset = p.getInt("preset", -1)
            if (preset in presets.indices) {
                presets[preset].copyInto(gains)
            }
        }
        dspGainsMb = gains
    }

    private fun publish() {
        val gains = dspGainsMb
        val preset = prefs()?.getInt("preset", -1) ?: -1
        val bands = frequencies.indices.map { i ->
            EqBand(
                index = i.toShort(),
                freqLabel = freqLabels[i],
                level = gains.getOrElse(i) { 0 },
                minLevel = MIN_MB,
                maxLevel = MAX_MB,
            )
        }
        _state.value = EqualizerState(
            available = true,
            enabled = dspEnabled,
            presetNames = presetNames,
            activePreset = if (preset in presetNames.indices) preset else -1,
            bands = bands,
            width = dspWidthPermille,
        )
    }
}
