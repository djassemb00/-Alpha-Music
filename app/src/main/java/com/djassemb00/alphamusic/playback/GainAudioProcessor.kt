package com.djassemb00.alphamusic.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.tanh

/**
 * Pre-amp + auto ReplayGain (R33/R36): multiplies every PCM buffer by the
 * user level ([gainDb]) plus the per-track tag gain from
 * [com.djassemb00.alphamusic.data.tags.ReplayGainCache.activeGainDb].
 * Both are read per buffer, so settings and track changes apply live.
 * The R35 soft-knee limiter engages only while the total boosts.
 */
class GainAudioProcessor : BaseAudioProcessor() {

    /** Gain in decibels, typically -6.0 … +6.0. Safe from any thread. */
    @Volatile
    var gainDb: Float = 0f

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val encoding = inputAudioFormat.encoding
        if (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }
        // Process in place: same rate, channels and encoding out.
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val totalDb = (gainDb + com.djassemb00.alphamusic.data.tags.ReplayGainCache
            .activeGainDb).coerceIn(-15f, 15f)
        val linear = 10f.pow(totalDb / 20f)
        val output = replaceOutputBuffer(remaining)
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            val sampleCount = remaining / 2
            repeat(sampleCount) {
                val sample = inputBuffer.getShort()
                val scaled = sample * linear
                val out = if (linear > 1f && (scaled > SOFT_T || scaled < -SOFT_T)) {
                    softClip(scaled, SOFT_T, SOFT_MAX)
                } else {
                    scaled
                }.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                output.putShort(out.toShort())
            }
        } else {
            val sampleCount = remaining / 4
            repeat(sampleCount) {
                val s = inputBuffer.getFloat() * linear
                output.putFloat(
                    if (linear > 1f && abs(s) > FLOAT_T) softClip(s, FLOAT_T, 1f) else s,
                )
            }
        }
        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }

    /**
     * R35 soft-knee limiter: only engaged while boosting (linear >1), so
     * neutral or attenuating playback stays bit-transparent. C1-continuous
     * tanh shaping above the knee — no hard-clipping edges.
     */
    private fun softClip(x: Float, threshold: Float, ceiling: Float): Float {
        val a = abs(x)
        val shaped = threshold + (ceiling - threshold) *
            tanh((a - threshold) / (ceiling - threshold))
        return if (x < 0) -shaped else shaped
    }

    companion object {
        /**16-bit knee at ~−1.6 dBFS, float knee at −1.9 dBFS. */
        private const val SOFT_T = 26214f
        private const val SOFT_MAX = 32767f
        private const val FLOAT_T = 0.8f
    }
}
