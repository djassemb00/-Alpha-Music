package com.djassemb00.alphamusic

import com.djassemb00.alphamusic.data.analysis.SongAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the local analysis engine (R19). */
class SongAnalyzerTest {

    // --- parseFilename ----------------------------------------------------

    @Test
    fun `leading track number with dashes`() {
        val p = SongAnalyzer.parseFilename("01 - Ya Habibi.mp3")
        assertEquals(1, p.trackNo)
        assertEquals("", p.artist)
        assertEquals("Ya Habibi", p.title)
    }

    @Test
    fun `track artist title triple split`() {
        val p = SongAnalyzer.parseFilename("01 - Saad Lamjarred - Ya Habibi.mp3")
        assertEquals(1, p.trackNo)
        assertEquals("Saad Lamjarred", p.artist)
        assertEquals("Ya Habibi", p.title)
    }

    @Test
    fun `dot separator after track`() {
        val p = SongAnalyzer.parseFilename("02. Blinding Lights.flac")
        assertEquals(2, p.trackNo)
        assertEquals("Blinding Lights", p.title)
    }

    @Test
    fun `official video noise stripped`() {
        val p = SongAnalyzer.parseFilename("Ya Habibi (Official Video).mp3")
        assertEquals(0, p.trackNo)
        assertEquals("Ya Habibi", p.title)
    }

    @Test
    fun `bracketed track and year`() {
        val p = SongAnalyzer.parseFilename("[07] Title [2023].ogg")
        assertEquals(7, p.trackNo)
        assertEquals("Title", p.title)
    }

    @Test
    fun `year tag after track number`() {
        val p = SongAnalyzer.parseFilename("03 [2023] Song Name.m4a")
        assertEquals(3, p.trackNo)
        assertEquals("Song Name", p.title)
    }

    @Test
    fun `arabic filename with artist`() {
        val p = SongAnalyzer.parseFilename("01 - أسماء لمنور - الله يعطيك العافية.mp3")
        assertEquals(1, p.trackNo)
        assertEquals("أسماء لمنور", p.artist)
        assertEquals("الله يعطيك العافية", p.title)
    }

    @Test
    fun `underscore separators become spaces`() {
        val p = SongAnalyzer.parseFilename("05_Artist_Name_Here.wav")
        assertEquals(5, p.trackNo)
        assertEquals("Artist Name Here", p.title)
    }

    @Test
    fun `three dashes keep rest as title`() {
        val p = SongAnalyzer.parseFilename("Artist - Song - Live Version.mp3")
        assertEquals("Artist", p.artist)
        assertEquals("Song - Live Version", p.title)
    }

    // --- normalize ---------------------------------------------------------

    @Test
    fun `normalize strips feat and brackets`() {
        assertEquals(
            "ya habibi",
            SongAnalyzer.normalize("Ya Habibi (feat. Someone) [Official Audio]"),
        )
    }

    @Test
    fun `normalize keeps arabic letters`() {
        assertEquals(
            "الله يعطيك العافية",
            SongAnalyzer.normalize("الله يعطيك العافية!"),
        )
    }

    @Test
    fun `normalize collapses spaces and lowercases`() {
        assertEquals(
            "blinding lights",
            SongAnalyzer.normalize("  Blinding   Lights  "),
        )
    }

    // --- estimateBitrateKbps ----------------------------------------------

    @Test
    fun `bitrate estimate matches size over duration`() {
        // 4 MB over 100 s ≈ 320 kbps
        assertEquals(320, SongAnalyzer.estimateBitrateKbps(4_000_000L, 100_000L))
    }

    @Test
    fun `bitrate estimate zero on empty inputs`() {
        assertEquals(0, SongAnalyzer.estimateBitrateKbps(0L, 100_000L))
        assertEquals(0, SongAnalyzer.estimateBitrateKbps(4_000_000L, 0L))
    }

    // --- fingerprint -------------------------------------------------------

    @Test
    fun `fingerprint is stable`() {
        val a = SongAnalyzer.fingerprint(4_000_000L, 100_000L, "ya habibi")
        val b = SongAnalyzer.fingerprint(4_000_000L, 100_000L, "ya habibi")
        assertEquals(a, b)
        assertEquals(40, a.length)
        assertTrue(a.all { it in "0123456789abcdef" })
    }

    @Test
    fun `fingerprint changes with inputs`() {
        val base = SongAnalyzer.fingerprint(4_000_000L, 100_000L, "ya habibi")
        assertNotEquals(base, SongAnalyzer.fingerprint(4_000_001L, 100_000L, "ya habibi"))
        assertNotEquals(base, SongAnalyzer.fingerprint(4_000_000L, 100_000L, "other title"))
    }
}
