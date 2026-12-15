package com.djassemb00.alphamusic

import com.djassemb00.alphamusic.data.repository.LyricsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards for the lyrics enrichment: query cleaning, the lyrics.ovh
 * fallback payload, and manual-paste parsing (LRC detection).
 */
class LyricsMatchTest {

    @Test
    fun cleanQueryStripsParentheticalsAndMarkers() {
        assertEquals(
            "some song",
            LyricsRepository.cleanQuery("Some Song (Official Video)"),
        )
        assertEquals(
            "some song",
            LyricsRepository.cleanQuery("Some Song [Lyric Video]"),
        )
        assertEquals(
            "artist song",
            LyricsRepository.cleanQuery("Artist - Song (feat. Someone)"),
        )
    }

    @Test
    fun cleanQueryLowercasesAndCollapsesSpaces() {
        assertEquals(
            "hello world",
            LyricsRepository.cleanQuery("   Hello    World  "),
        )
    }

    @Test
    fun cleanQueryKeepsPlainTitles() {
        assertEquals(
            "bohemian rhapsody",
            LyricsRepository.cleanQuery("Bohemian Rhapsody"),
        )
    }

    @Test
    fun parsesOvhPayload() {
        val lyrics = LyricsRepository.parseOvh("""{"lyrics":"Line one\nLine two"}""")
        assertNotNull(lyrics)
        assertEquals("Line one\nLine two", lyrics!!.plain)
        assertTrue(lyrics.lines.isEmpty())
    }

    @Test
    fun ovhEmptyPayloadIsNull() {
        assertNull(LyricsRepository.parseOvh("""{"lyrics":""}"""))
        assertNull(LyricsRepository.parseOvh("""{"error":"not found"}"""))
    }

    @Test
    fun manualPlainLyricsAreStoredAsPlainText() {
        val lyrics = LyricsRepository.parseManual("Just some plain words")
        assertTrue(lyrics.manual)
        assertTrue(lyrics.lines.isEmpty())
        assertEquals("Just some plain words", lyrics.plain)
    }

    @Test
    fun manualLrcLyricsKeepTimestamps() {
        val lyrics = LyricsRepository.parseManual(
            "[00:12.50]First line\n[00:17.00]Second line",
        )
        assertTrue(lyrics.manual)
        assertTrue(lyrics.isSynced)
        assertEquals(2, lyrics.lines.size)
        assertEquals(12_500L, lyrics.lines[0].timeMs)
        assertEquals("First line", lyrics.lines[0].text)
        assertEquals(17_000L, lyrics.lines[1].timeMs)
    }

    @Test
    fun lrcTimestampParsing() {
        val lines = LyricsRepository.parseLrc("[01:05.25]hello world")
        assertEquals(65_250L, lines[0].timeMs)
        assertEquals("hello world", lines[0].text)
    }
}
