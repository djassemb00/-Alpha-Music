package com.djassemb00.alphamusic.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * R35 — in-house10-band graphic equalizer (RBJ peaking biquads) with a
 * mid/side stereo width control.
 *
 * Replaces the platform `android.media.audiofx.Equalizer` with a DSP that
 * runs inside the playback sink chain, so it works on every device (the
 * platform effect is frequently unavailable) and applies to every local
 * source uniformly. Band levels and width come from [EqualizerManager]
 * (milliBel, ±1500 = ±15 dB; width in permille,1000 = normal) and are
 * re-read on every buffer, so UI changes are audible immediately.
 *
 * Supports PCM_16BIT and PCM_FLOAT, in-place like [GainAudioProcessor].
 */
class EqualizerAudioProcessor : BaseAudioProcessor() {

    /** Fixed graphic-EQ centre frequencies, Hz. */
    private val frequencies = intArrayOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

    private var channelCount = 0
    private var sampleRate = 0
    /** [band][b0,b1,b2,a1,a2,pad] — shared across channels. */
    private var coefficients: Array<FloatArray> = emptyArray()
    /** [channel][band*4] — x1,x2,y1,y2 per band, per channel. */
    private var states: Array<FloatArray> = emptyArray()
    /** Last applied gains; identity check against the manager's array. */
    private var lastGains: IntArray? = null

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val encoding = inputAudioFormat.encoding
        if (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }
        if (inputAudioFormat.sampleRate != sampleRate ||
            inputAudioFormat.channelCount != channelCount
        ) {
            sampleRate = inputAudioFormat.sampleRate
            channelCount = inputAudioFormat.channelCount
            states = Array(channelCount) { FloatArray(BANDS * 4) }
        }
        val gains = EqualizerManager.dspGainsMb
        coefficients = buildCoefficients(sampleRate, gains)
        lastGains = gains
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val gains = EqualizerManager.dspGainsMb
        if (gains !== lastGains) {
            lastGains = gains
            coefficients = buildCoefficients(sampleRate, gains)
        }
        val output = replaceOutputBuffer(remaining)
        val bypass = !EqualizerManager.dspEnabled || gains.none { it != 0 }
        if (bypass) {
            output.put(inputBuffer)
            inputBuffer.position(inputBuffer.limit())
            output.flip()
            return
        }
        val chCount = channelCount.coerceAtLeast(1)
        val coef = coefficients
        val st = states
        val width = EqualizerManager.dspWidthPermille
        val floatFormat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (chCount == 2 && width != WIDTH_NORMAL) {
            // Stereo frames with mid/side width after the per-channel EQ.
            if (floatFormat) {
                val frames = remaining / 8
                repeat(frames) {
                    var l = eqSample(inputBuffer.getFloat(), coef, st[0])
                    var r = eqSample(inputBuffer.getFloat(), coef, st[1])
                    val mid = (l + r) / 2f
                    val side = (l - r) / 2f * (width / WIDTH_NORMAL.toFloat())
                    l = mid + side
                    r = mid - side
                    output.putFloat(l)
                    output.putFloat(r)
                }
            } else {
                val frames = remaining / 4
                repeat(frames) {
                    var l = eqSample(inputBuffer.short / 32768f, coef, st[0])
                    var r = eqSample(inputBuffer.short / 32768f, coef, st[1])
                    val mid = (l + r) / 2f
                    val side = (l - r) / 2f * (width / WIDTH_NORMAL.toFloat())
                    l = mid + side
                    r = mid - side
                    output.putShort(clamp16(l))
                    output.putShort(clamp16(r))
                }
            }
        } else {
            val sampleCount = if (floatFormat) remaining / 4 else remaining / 2
            repeat(sampleCount) { i ->
                val state = st[i % chCount]
                if (floatFormat) {
                    output.putFloat(eqSample(inputBuffer.getFloat(), coef, state))
                } else {
                    output.putShort(clamp16(eqSample(inputBuffer.short / 32768f, coef, state)))
                }
            }
        }
        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }

    override fun onReset() {
        states.forEach { it.fill(0f) }
        super.onReset()
    }

    // ------------------------------------------------------------- private

    private fun eqSample(v: Float, coef: Array<FloatArray>, state: FloatArray): Float {
        var x = v
        for (band in 0 until BANDS) {
            x = biquad(x, coef[band], state, band)
        }
        return x
    }

    private fun clamp16(v: Float): Short =
        (v * 32767f).toInt().coerceIn(-32768, 32767).toShort()

    private fun biquad(x: Float, c: FloatArray, state: FloatArray, band: Int): Float {
        val o = band * 4
        val x1 = state[o]
        val x2 = state[o + 1]
        val y1 = state[o + 2]
        val y2 = state[o + 3]
        val y = c[0] * x + c[1] * x1 + c[2] * x2 - c[3] * y1 - c[4] * y2
        state[o + 1] = x1
        state[o] = x
        state[o + 3] = y1
        state[o + 2] = y
        return y
    }

    private fun buildCoefficients(rate: Int, gains: IntArray): Array<FloatArray> {
        if (rate <= 0) return emptyArray()
        return Array(BANDS) { band ->
            val db = gains.getOrElse(band) { 0 } / 100f
            peaking(rate, frequencies[band], db, Q)
        }
    }

    /** RBJ cookbook peaking-EQ section, normalised to a0 = 1. */
    private fun peaking(rate: Int, freq: Int, gainDb: Float, q: Float): FloatArray {
        val a = 10f.pow(gainDb / 40f)
        val w0 = 2.0 * Math.PI * freq / rate
        val cosW0 = cos(w0).toFloat()
        val alpha = (sin(w0) / (2.0 * q)).toFloat()
        val b0 = 1f + alpha * a
        val b1 = -2f * cosW0
        val b2 = 1f - alpha * a
        val a0 = 1f + alpha / a
        val a1 = -2f * cosW0
        val a2 = 1f - alpha / a
        return floatArrayOf(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0, 0f)
    }

    companion object {
        const val BANDS = 10
        private const val Q = 1.4f
        private const val WIDTH_NORMAL = 1000
    }
}
