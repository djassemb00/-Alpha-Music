package com.djassemb00.alphamusic

import com.djassemb00.alphamusic.data.repository.LibreFm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression guards for the Libre.fm request signature (R44): GNU FM
 * validates `api_sig` as md5(sorted params + secret), so a change in
 * canonicalisation would silently break every auth and scrobble call.
 */
class LibreFmSignTest {

    @Test
    fun `sign is a32-char lowercase hex digest`() {
        val sig = LibreFm.sign(mapOf("method" to "auth.getToken"))
        assertEquals(32, sig.length)
        assertTrue(sig.all { it in "0123456789abcdef" })
    }

    @Test
    fun `sign is deterministic for the same params`() {
        val params = mapOf(
            "method" to "track.scrobble",
            "artist" to "Artist",
            "track" to "Song",
        )
        assertEquals(LibreFm.sign(params), LibreFm.sign(params))
    }

    @Test
    fun `sign ignores parameter insertion order (sorted canonically)`() {
        val forward = LinkedHashMap<String, String>()
        forward["api_key"] = "k"
        forward["method"] = "auth.getSession"
        forward["token"] = "t"

        val backward = LinkedHashMap<String, String>()
        backward["token"] = "t"
        backward["method"] = "auth.getSession"
        backward["api_key"] = "k"

        assertEquals(LibreFm.sign(forward), LibreFm.sign(backward))
    }

    @Test
    fun `sign changes when any value changes`() {
        val base = LibreFm.sign(mapOf("sk" to "session-one"))
        assertNotEquals(base, LibreFm.sign(mapOf("sk" to "session-two")))
        assertNotEquals(base, LibreFm.sign(mapOf("sk2" to "session-one")))
    }
}
