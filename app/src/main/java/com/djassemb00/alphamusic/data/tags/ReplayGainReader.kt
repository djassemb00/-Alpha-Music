package com.djassemb00.alphamusic.data.tags

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.FileInputStream
import java.nio.charset.Charset

/**
 * R36 — dependency-free ReplayGain tag reader.
 *
 * Parses `REPLAYGAIN_TRACK_GAIN` from the two formats that matter for a
 * local library:
 *  - MP3 via ID3v2 `TXXX` frames (v2.3 big-endian sizes, v2.4 syncsafe),
 *  - FLAC via the Vorbis comment metadata block (little-endian).
 *
 * Other containers (OGG, MP4, WMA) return null — an absent tag simply
 * means no gain is applied, which is always safe. Values are sanity-checked
 * to ±30 dB.
 */
object ReplayGainReader {

    private const val MAX_TAG_BYTES = 64 * 1024 * 1024

    /** Track gain in dB, or null when the file has no readable RG tag. */
    fun readGain(context: Context, mediaId: String): Float? {
        val id = mediaId.toLongOrNull() ?: return null
        return try {
            val uri = ContentUris.withAppendedId(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                id,
            )
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                DataInputStream(BufferedInputStream(FileInputStream(pfd.fileDescriptor)))
                    .use { input -> parse(input) }
            }
        } catch (_: Exception) {
            null
        }
    }

    // ------------------------------------------------------------ parsing

    private fun parse(input: DataInputStream): Float? {
        input.mark(4)
        val magic = ByteArray(4)
        if (input.read(magic) != 4) return null
        input.reset()
        return when {
            magic[0] == 'I'.code.toByte() && magic[1] == 'D'.code.toByte() ->
                parseId3(input)
            magic[0] == 'f'.code.toByte() && magic[1] == 'L'.code.toByte() ->
                parseFlac(input)
            else -> null
        }
    }

    /** ID3v2 (MP3): walk frames looking for TXXX replaygain_track_gain. */
    private fun parseId3(input: DataInputStream): Float? {
        val header = ByteArray(10)
        if (input.read(header) != 10) return null
        if (header[0] != 'I'.code.toByte() || header[3].toInt() < 2 ||
            header[3].toInt() > 4
        ) {
            return null
        }
        val major = header[3].toInt()
        val tagSize = syncsafe(header, 6)
        if (tagSize <= 0 || tagSize > MAX_TAG_BYTES) return null
        var remaining = tagSize
        while (remaining >= 10) {
            val frame = ByteArray(10)
            if (input.read(frame) != 10) return null
            remaining -= 10
            if (frame[0].toInt() == 0) break // padding
            val size = if (major >= 4) {
                syncsafe(frame, 4)
            } else {
                ((frame[4].toInt() and 0xFF) shl 24) or
                    ((frame[5].toInt() and 0xFF) shl 16) or
                    ((frame[6].toInt() and 0xFF) shl 8) or
                    (frame[7].toInt() and 0xFF)
            }
            if (size <= 0 || size > remaining) return null
            val id = String(frame, 0, 4, Charsets.ISO_8859_1)
            if (id == "TXXX") {
                val payload = ByteArray(size)
                if (input.read(payload) != size) return null
                remaining -= size
                val gain = parseTxxx(payload)
                if (gain != null) return gain
            } else {
                val skipped = input.skipBytes(size)
                if (skipped != size) return null
                remaining -= size
            }
        }
        return null
    }

    /** TXXX payload: encoding byte + description + NUL + value. */
    private fun parseTxxx(payload: ByteArray): Float? {
        if (payload.isEmpty()) return null
        val enc = payload[0].toInt() and 0xFF
        val (desc, valueStart) = readTerminated(payload, 1, enc) ?: return null
        if (!desc.equals("replaygain_track_gain", ignoreCase = true)) return null
        val value = String(payload, valueStart, payload.size - valueStart, charsetFor(enc))
        return parseGainValue(value)
    }

    /** Reads a NUL-terminated string from [data] starting at [from]. */
    private fun readTerminated(data: ByteArray, from: Int, enc: Int): Pair<String, Int>? {
        val utf16 = enc == 1 || enc == 2
        var i = from
        while (i < data.size) {
            val atEnd = if (utf16) {
                i + 1 < data.size && data[i].toInt() == 0 && data[i + 1].toInt() == 0 &&
                    (i - from) % 2 == 0
            } else {
                data[i].toInt() == 0
            }
            if (atEnd) {
                val text = String(data, from, i - from, charsetFor(enc))
                return text to (i + if (utf16) 2 else 1)
            }
            i += if (utf16) 2 else 1
        }
        return null
    }

    /** FLAC: walk metadata blocks for the Vorbis comment (type4). */
    private fun parseFlac(input: DataInputStream): Float? {
        val magic = ByteArray(4)
        if (input.read(magic) != 4) return null
        while (true) {
            val head = ByteArray(4)
            if (input.read(head) != 4) return null
            val last = (head[0].toInt() and 0x80) != 0
            val type = head[0].toInt() and 0x7F
            val len = ((head[1].toInt() and 0xFF) shl 16) or
                ((head[2].toInt() and 0xFF) shl 8) or
                (head[3].toInt() and 0xFF)
            if (len < 0 || len > MAX_TAG_BYTES) return null
            if (type == 4) {
                val block = ByteArray(len)
                if (input.read(block) != len) return null
                return parseVorbis(block)
            }
            if (last) return null
            var toSkip = len
            while (toSkip > 0) {
                val skipped = input.skipBytes(toSkip)
                if (skipped <= 0) return null
                toSkip -= skipped
            }
        }
    }

    /** Vorbis comment (little-endian): vendor + count + "KEY=value" pairs. */
    private fun parseVorbis(block: ByteArray): Float? {
        var pos = 0
        val vendorLen = u32le(block, pos) ?: return null
        pos += 4 + vendorLen
        val count = u32le(block, pos) ?: return null
        pos += 4
        repeat(count) {
            val len = u32le(block, pos) ?: return null
            pos += 4
            if (pos + len > block.size) return null
            val entry = String(block, pos, len, Charsets.UTF_8)
            pos += len
            val eq = entry.indexOf('=')
            if (eq > 0 && entry.regionMatches(0, "REPLAYGAIN_TRACK_GAIN", 0, eq, true)) {
                return parseGainValue(entry.substring(eq + 1))
            }
        }
        return null
    }

    // ----------------------------------------------------------- helpers

    private fun parseGainValue(raw: String): Float? {
        val sb = StringBuilder()
        var seenDigit = false
        for (ch in raw.trim()) {
            if (ch.isDigit()) {
                sb.append(ch); seenDigit = true
            } else if ((ch == '-' || ch == '+' || ch == '.') && !seenDigit) {
                sb.append(ch)
            } else if (ch == '.' && seenDigit && !sb.contains('.')) {
                sb.append(ch)
            } else if (seenDigit) {
                break
            }
        }
        val v = sb.toString().toFloatOrNull() ?: return null
        return if (v in -30f..30f) v else null
    }

    private fun syncsafe(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0x7F) shl 21) or
            ((b[off + 1].toInt() and 0x7F) shl 14) or
            ((b[off + 2].toInt() and 0x7F) shl 7) or
            (b[off + 3].toInt() and 0x7F)

    private fun u32le(b: ByteArray, off: Int): Int? {
        if (off + 4 > b.size) return null
        return (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)
    }

    private fun charsetFor(enc: Int): Charset = when (enc) {
        0 -> Charsets.ISO_8859_1
        1 -> Charset.forName("UTF-16")
        2 -> Charset.forName("UTF-16BE")
        else -> Charsets.UTF_8
    }
}
