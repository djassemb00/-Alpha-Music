package com.djassemb00.alphamusic

import com.djassemb00.alphamusic.data.repository.JamCenter
import com.djassemb00.alphamusic.playback.PlaybackUiState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression guards for the Jam wire format (R42, tested R43): the host
 * serialises playback into `media_json` and followers parse the row back
 * on every poll — a silent change here would desync every listener.
 */
class JamSessionParseTest {

    private fun row(
        id: String = "sess-1",
        title: String = "Djass Jam",
        mediaJson: String? = """{"title":"Song A","artist":"Artist A","media_id":"m1","stream_url":null,"artwork_url":null}""",
        positionMs: Long = 12_345L,
        isPlaying: Boolean = true,
    ): String = buildString {
        append("{\"id\":")
        append(JSONObject.quote(id))
        append(",\"title\":")
        append(JSONObject.quote(title))
        append(""","media_json":""")
        append(if (mediaJson == null) "null" else JSONObject.quote(mediaJson))
        append(""","position_ms":$positionMs,"is_playing":$isPlaying}""")
    }

    // ----------------------------------------------------------- parseSessions

    @Test
    fun `parses a list of complete rows`() {
        val body = "[${row()}, ${row(id = "sess-2", title = "Other", positionMs = 0, isPlaying = false)}]"
        val sessions = JamCenter.parseSessions(body)
        assertEquals(2, sessions.size)

        val first = sessions[0]
        assertEquals("sess-1", first.id)
        assertEquals("Djass Jam", first.title)
        assertEquals(12_345L, first.positionMs)
        assertTrue(first.isPlaying)
        assertEquals("Song A", first.media?.title)
        assertEquals("Artist A", first.media?.artist)
        assertEquals("m1", first.media?.mediaId)

        val second = sessions[1]
        assertEquals(0L, second.positionMs)
        assertTrue(!second.isPlaying)
    }

    @Test
    fun `rows with blank id are skipped`() {
        val body = "[${row(id = "")}, ${row(id = "ok")}]"
        val sessions = JamCenter.parseSessions(body)
        assertEquals(1, sessions.size)
        assertEquals("ok", sessions[0].id)
    }

    @Test
    fun `blank media_json yields null media instead of crashing`() {
        val body = "[${row(mediaJson = "")}]"
        val sessions = JamCenter.parseSessions(body)
        assertEquals(1, sessions.size)
        assertNull(sessions[0].media)
    }

    @Test
    fun `null media_json yields null media`() {
        val sessions = JamCenter.parseSessions("[${row(mediaJson = null)}]")
        assertEquals(1, sessions.size)
        assertNull(sessions[0].media)
    }

    @Test
    fun `empty array yields empty list`() {
        assertTrue(JamCenter.parseSessions("[]").isEmpty())
    }

    @Test
    fun `malformed body yields empty list instead of crashing`() {
        assertTrue(JamCenter.parseSessions("<html>gateway</html>").isEmpty())
        assertTrue(JamCenter.parseSessions("").isEmpty())
        assertTrue(JamCenter.parseSessions("""{"not":"an array"}""").isEmpty())
    }

    // ------------------------------------------------- mediaToJson <-> mediaFrom

    @Test
    fun `media roundtrip preserves every field`() {
        val media = JamCenter.JamMedia(
            title = "Song A",
            artist = "Artist A",
            mediaId = "m-42",
            streamUrl = "https://cdn.example/stream",
            artworkUrl = "https://cdn.example/art.jpg",
        )
        val parsed = JSONObject(JamCenter.mediaToJson(media))
        assertEquals("Song A", parsed.optString("title"))
        assertEquals("Artist A", parsed.optString("artist"))
        assertEquals("m-42", parsed.optString("media_id"))
        assertEquals("https://cdn.example/stream", parsed.optString("stream_url"))
        assertEquals("https://cdn.example/art.jpg", parsed.optString("artwork_url"))
    }

    @Test
    fun `null optionals survive as json null not as missing keys`() {
        val media = JamCenter.JamMedia(
            title = "T", artist = "A", mediaId = null, streamUrl = null, artworkUrl = null,
        )
        val parsed = JSONObject(JamCenter.mediaToJson(media))
        assertTrue(parsed.has("media_id"))
        assertTrue(parsed.isNull("media_id"))
        assertTrue(parsed.has("stream_url"))
        assertTrue(parsed.isNull("artwork_url"))
    }

    @Test
    fun `mediaFrom maps playback state fields`() {
        val state = PlaybackUiState(
            title = "Song B",
            artist = "Artist B",
            artworkUri = "https://img/b.jpg",
            mediaId = "mb",
            streamUrl = "https://cdn/b.mp3",
        )
        val media = JamCenter.mediaFrom(state)
        assertEquals("Song B", media?.title)
        assertEquals("Artist B", media?.artist)
        assertEquals("mb", media?.mediaId)
        assertEquals("https://cdn/b.mp3", media?.streamUrl)
        assertEquals("https://img/b.jpg", media?.artworkUrl)
    }

    @Test
    fun `mediaFrom returns null when nothing is playing`() {
        assertNull(JamCenter.mediaFrom(PlaybackUiState(title = null)))
    }
}
