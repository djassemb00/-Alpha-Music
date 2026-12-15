package com.djassemb00.alphamusic

import com.djassemb00.alphamusic.data.analysis.SongAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the advanced duplicate grouping (R22). */
class DuplicateGroupingTest {

    private fun key(
        id: Long,
        title: String = "Ya Habibi",
        artist: String = "Saad Lamjarred",
        durationMs: Long = 240_000L,
        sizeBytes: Long = 0L,
        bitrateKbps: Int = 128,
    ) = SongAnalyzer.DupKey(
        id = id,
        title = title,
        artist = artist,
        durationMs = durationMs,
        sizeBytes = sizeBytes,
        bitrateKbps = bitrateKbps,
    )

    // --- grouping ----------------------------------------------------------

    @Test
    fun `strict duplicates group together`() {
        val groups = SongAnalyzer.groupDuplicateIds(
            listOf(key(1), key(2)),
        )
        assertEquals(listOf(listOf(1L, 2L)), groups)
    }

    @Test
    fun `near duplicates within one second group`() {
        val groups = SongAnalyzer.groupDuplicateIds(
            listOf(key(1, durationMs = 240_000L), key(2, durationMs = 241_000L)),
        )
        assertEquals(1, groups.size)
        assertEquals(listOf(1L, 2L), groups[0])
    }

    @Test
    fun `five second gap does not group`() {
        val groups = SongAnalyzer.groupDuplicateIds(
            listOf(key(1, durationMs = 240_000L), key(2, durationMs = 245_000L)),
        )
        assertTrue(groups.isEmpty())
    }

    @Test
    fun `byte twins with different titles group`() {
        val groups = SongAnalyzer.groupDuplicateIds(
            listOf(
                key(1, title = "Original Title", sizeBytes = 5_000_000L),
                key(2, title = "renamed_copy", sizeBytes = 5_000_000L),
            ),
        )
        assertEquals(1, groups.size)
    }

    @Test
    fun `different songs never group`() {
        val groups = SongAnalyzer.groupDuplicateIds(
            listOf(
                key(1, title = "Song A", durationMs = 200_000L),
                key(2, title = "Song B", durationMs = 200_000L),
            ),
        )
        assertTrue(groups.isEmpty())
    }

    @Test
    fun `chained near matches merge transitively`() {
        // A–B and B–C are within ±1 s; A–C is 2 s apart but still one group.
        val groups = SongAnalyzer.groupDuplicateIds(
            listOf(
                key(1, durationMs = 240_000L),
                key(2, durationMs = 241_000L),
                key(3, durationMs = 242_000L),
            ),
        )
        assertEquals(1, groups.size)
        assertEquals(listOf(1L, 2L, 3L), groups[0])
    }

    @Test
    fun `noise in titles still groups after normalization`() {
        val groups = SongAnalyzer.groupDuplicateIds(
            listOf(
                key(1, title = "Ya Habibi (Official Video)"),
                key(2, title = "ya habibi"),
            ),
        )
        assertEquals(1, groups.size)
    }

    @Test
    fun `singletons are not returned`() {
        assertTrue(SongAnalyzer.groupDuplicateIds(listOf(key(1))).isEmpty())
        assertTrue(SongAnalyzer.groupDuplicateIds(emptyList()).isEmpty())
    }

    // --- keeper policy -----------------------------------------------------

    @Test
    fun `higher bitrate wins the keeper spot`() {
        val keeper = SongAnalyzer.pickKeeperId(
            listOf(
                key(1, bitrateKbps = 128, sizeBytes = 8_000_000L),
                key(2, bitrateKbps = 320, sizeBytes = 4_000_000L),
            ),
        )
        assertEquals(2L, keeper)
    }

    @Test
    fun `larger file breaks a bitrate tie`() {
        val keeper = SongAnalyzer.pickKeeperId(
            listOf(
                key(1, bitrateKbps = 320, sizeBytes = 4_000_000L),
                key(2, bitrateKbps = 320, sizeBytes = 9_000_000L),
            ),
        )
        assertEquals(2L, keeper)
    }

    @Test
    fun `lowest id breaks a full tie`() {
        val keeper = SongAnalyzer.pickKeeperId(
            listOf(
                key(7, bitrateKbps = 320, sizeBytes = 4_000_000L),
                key(3, bitrateKbps = 320, sizeBytes = 4_000_000L),
            ),
        )
        assertEquals(3L, keeper)
    }

    @Test
    fun `empty group returns zero`() {
        assertEquals(0L, SongAnalyzer.pickKeeperId(emptyList()))
    }
}
