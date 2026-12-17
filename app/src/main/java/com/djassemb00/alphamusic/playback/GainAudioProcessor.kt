package com.djassemb00.alphamusic.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.pow

/**
 * Manual pre-amp (R33): multiplies every PCM buffer by a fixed gain.
 * This is the local stand-in for ReplayGain — true per-track tags would
 * need a tag-reading library, so the user sets one global level instead.
 * [gainDb] may be changed at any time; it is read per buffer.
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
        val linear = 10f.pow(gainDb / 20f)
        val output = replaceOutputBuffer(remaining)
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            val sampleCount = remaining / 2
            repeat(sampleCount) {
                val sample = inputBuffer.getShort()
                val scaled = (sample * linear).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                output.putShort(scaled.toShort())
            }
        } else {
            val sampleCount = remaining / 4
            repeat(sampleCount) {
                output.putFloat(inputBuffer.getFloat() * linear)
            }
        }
        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }
}
