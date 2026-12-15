package com.djassemb00.alphamusic

import com.djassemb00.alphamusic.data.analysis.RecognitionCandidate
import com.djassemb00.alphamusic.data.analysis.RecognitionService
import com.djassemb00.alphamusic.data.analysis.RecognitionTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the iTunes recognition stage (R20). */
class RecognitionScoreTest {

    private val hit = RecognitionCandidate(
        title = "Ya Habibi",
        artist = "Saad Lamjarred",
        album = "Ya Habibi",
        genre = "Pop",
        artworkUrl = "https://example.com/art.jpg",
        durationMs = 240_000L,
    )

    // --- scoreMatch --------------------------------------------------------

    @Test
    fun `perfect match scores fourteen`() {
        val score = RecognitionService.scoreMatch(
            title = "Ya Habibi",
            artist = "Saad Lamjarred",
            durationMs = 241_000L, // ±2 s
            genres = listOf("Pop"),
            candidate = hit,
        )
        assertEquals(14, score)
    }

    @Test
    fun `exact title plus artist hits high boundary`() {
        val score = RecognitionService.scoreMatch(
            title = "Ya Habibi",
            artist = "Saad Lamjarred",
            durationMs = 0L, // unknown → no duration points
            genres = emptyList(),
            candidate = hit,
        )
        assertEquals(9, score)
        assertEquals(RecognitionTier.HIGH, RecognitionService.tierFor(score))
    }

    @Test
    fun `contained title plus artist lands medium`() {
        val score = RecognitionService.scoreMatch(
            title = "Habibi", // contained in the candidate title
            artist = "Saad",
            durationMs = 0L,
            genres = emptyList(),
            candidate = hit,
        )
        assertEquals(7, score)
        assertEquals(RecognitionTier.MEDIUM, RecognitionService.tierFor(score))
    }

    @Test
    fun `duration and genre only stay low tier`() {
        val score = RecognitionService.scoreMatch(
            title = "Completely Different",
            artist = "Nobody",
            durationMs = 241_000L,
            genres = listOf("Pop"),
            candidate = hit,
        )
        assertEquals(5, score)
        assertEquals(RecognitionTier.LOW, RecognitionService.tierFor(score))
    }

    @Test
    fun `duration windows grade correctly`() {
        // Title/artist deliberately do not match so only duration scores.
        val base = RecognitionCandidate(title = "Other", artist = "Someone", durationMs = 240_000L)
        fun delta(ms: Long) = RecognitionService.scoreMatch(
            title = "Local Title", artist = "Local Artist", durationMs = 240_000L + ms,
            genres = emptyList(), candidate = base,
        )
        assertEquals(4, delta(2_000))    // ±2 s
        assertEquals(3, delta(5_000))    // ±5 s
        assertEquals(1, delta(10_000))   // ±10 s
        assertEquals(0, delta(60_000))   // way off
    }

    @Test
    fun `artist containment earns points`() {
        val score = RecognitionService.scoreMatch(
            title = "Something Else",
            artist = "saad lamjarred",
            durationMs = 0L,
            genres = emptyList(),
            candidate = hit.copy(title = "Other Song", durationMs = 0L),
        )
        assertEquals(3, score)
    }

    // --- tier boundaries ---------------------------------------------------

    @Test
    fun `tier thresholds are nine and six`() {
        assertEquals(RecognitionTier.HIGH, RecognitionService.tierFor(9))
        assertEquals(RecognitionTier.MEDIUM, RecognitionService.tierFor(8))
        assertEquals(RecognitionTier.MEDIUM, RecognitionService.tierFor(6))
        assertEquals(RecognitionTier.LOW, RecognitionService.tierFor(5))
        assertEquals(RecognitionTier.LOW, RecognitionService.tierFor(0))
    }

    // --- needsRecognition (deferral rule) ----------------------------------

    @Test
    fun `recognition runs only online with no cached result`() {
        assertTrue(RecognitionService.needsRecognition(recognizedAt = 0L, isOnline = true))
        assertFalse(RecognitionService.needsRecognition(recognizedAt = 5L, isOnline = true))
        assertFalse(RecognitionService.needsRecognition(recognizedAt = 0L, isOnline = false))
        assertFalse(RecognitionService.needsRecognition(recognizedAt = 5L, isOnline = false))
    }

    // --- buildQuery --------------------------------------------------------

    @Test
    fun `query joins cleaned title and artist`() {
        assertEquals(
            "ya habibi saad lamjarred",
            RecognitionService.buildQuery("Ya Habibi (Official Video)", "Saad Lamjarred!"),
        )
    }

    @Test
    fun `query drops missing artist`() {
        assertEquals("ya habibi", RecognitionService.buildQuery("Ya Habibi", ""))
    }

    // --- parseResults ------------------------------------------------------

    @Test
    fun `parses itunes envelope with escapes`() {
        val json = """
            {"resultCount":2,"results":[
              {"trackName":"Ya Habibi","artistName":"Saad Lamjarred",
               "collectionName":"Ya Habibi","primaryGenreName":"Pop",
               "trackTimeMillis":240000,
               "artworkUrl100":"https://example.com/art.jpg"},
              {"trackName":"Song \"Quoted\"","artistName":"A",
               "trackTimeMillis":120000}
            ]}
        """.trimIndent()
        val results = RecognitionService.parseResults(json)
        assertEquals(2, results.size)
        assertEquals("Ya Habibi", results[0].title)
        assertEquals("Saad Lamjarred", results[0].artist)
        assertEquals("Ya Habibi", results[0].album)
        assertEquals("Pop", results[0].genre)
        assertEquals(240_000L, results[0].durationMs)
        assertEquals("https://example.com/art.jpg", results[0].artworkUrl)
        assertEquals("Song \"Quoted\"", results[1].title)
        assertEquals(120_000L, results[1].durationMs)
        assertEquals("", results[1].album)
    }

    @Test
    fun `empty or broken payloads parse to nothing`() {
        assertEquals(0, RecognitionService.parseResults("{\"resultCount\":0,\"results\":[]}").size)
        assertEquals(0, RecognitionService.parseResults("not json at all").size)
        assertEquals(0, RecognitionService.parseResults("{}").size)
    }

    @Test
    fun `entries without a title are skipped`() {
        val json = """{"resultCount":1,"results":[{"artistName":"Only Artist"}]}"""
        assertEquals(0, RecognitionService.parseResults(json).size)
    }

    // --- recognitionAllowed (Wi-Fi gate, R23) ------------------------------

    @Test
    fun `recognition respects online and wifi-only mode`() {
        // Online + no Wi-Fi rule → allowed on any network.
        assertTrue(
            RecognitionService.recognitionAllowed(
                isOnline = true, wifiOnly = false, isMetered = true,
            ),
        )
        assertTrue(
            RecognitionService.recognitionAllowed(
                isOnline = true, wifiOnly = false, isMetered = false,
            ),
        )
        // Wi-Fi-only → allowed on unmetered, blocked on mobile data.
        assertTrue(
            RecognitionService.recognitionAllowed(
                isOnline = true, wifiOnly = true, isMetered = false,
            ),
        )
        assertFalse(
            RecognitionService.recognitionAllowed(
                isOnline = true, wifiOnly = true, isMetered = true,
            ),
        )
        // Offline → never allowed.
        assertFalse(
            RecognitionService.recognitionAllowed(
                isOnline = false, wifiOnly = false, isMetered = false,
            ),
        )
    }
}
