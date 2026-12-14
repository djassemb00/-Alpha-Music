package com.djassemb00.alphamusic

import com.djassemb00.alphamusic.data.repository.LiveMusicRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression guards for the Audius catalog parser (#32): these payloads
 * mirror real `{data:[…]}` responses so a parsing change can never ship
 * silently broken stream URLs or artist ids again.
 */
class LiveMusicRepositoryParseTest {

    private val repo = LiveMusicRepository()
    private val host = "https://discoveryprovider.audius.co"

    private fun payload(vararg tracks: String): String =
        """{"data":[${tracks.joinToString(",")}]}"""

    private fun trackJson(
        id: String = "abc123",
        title: String = "Song Title",
        artist: String = "Artist Name",
        artistId: String? = "user-1",
        durationSec: Long = 180,
        playCount: Long = 42,
        streamable: Boolean = true,
        artwork480: String? = "https://img.example/480.jpg",
        artwork150: String? = "https://img.example/150.jpg",
        withPlayCount: Boolean = true,
    ): String = buildString {
        append("{")
        append("\"id\":\"$id\",")
        append("\"title\":\"$title\",")
        append("\"duration\":$durationSec,")
        if (withPlayCount) append("\"play_count\":$playCount,")
        append("\"is_streamable\":$streamable,")
        append("\"artwork\":{")
        artwork480?.let { append("\"480x480\":\"$it\",") }
        artwork150?.let { append("\"150x150\":\"$it\",") }
        append("},")
        append("\"user\":{")
        if (artistId != null) append("\"id\":\"$artistId\",")
        append("\"name\":\"$artist\"")
        append("}")
        append("}")
    }

    @Test
    fun parsesAPlainTrack() {
        val songs = repo.parse(payload(trackJson()), host)
        assertEquals(1, songs.size)
        val song = songs.first()
        assertEquals("abc123", song.id)
        assertEquals("Song Title", song.title)
        assertEquals("Artist Name", song.artist)
        assertEquals("live-abc123", song.mediaId)
    }

    @Test
    fun buildsStreamUrlFromHostAndAppName() {
        val song = repo.parse(payload(trackJson()), host).first()
        assertEquals("$host/v1/tracks/abc123/stream?app_name=AlphaMusic", song.streamUrl)
    }

    @Test
    fun convertsDurationSecondsToMillis() {
        val song = repo.parse(payload(trackJson(durationSec = 205)), host).first()
        assertEquals(205_000L, song.durationMs)
    }

    @Test
    fun readsArtistIdAndPlayCount() {
        val song = repo.parse(
            payload(trackJson(artistId = "user-9", playCount = 1_234)),
            host,
        ).first()
        assertEquals("user-9", song.artistId)
        assertEquals(1_234L, song.playCount)
    }

    @Test
    fun defaultsPlayCountToZeroWhenMissing() {
        val song = repo.parse(payload(trackJson(withPlayCount = false)), host).first()
        assertEquals(0L, song.playCount)
    }

    @Test
    fun artistIdIsNullWhenUserHasNoId() {
        val song = repo.parse(payload(trackJson(artistId = null)), host).first()
        assertEquals(null, song.artistId)
    }

    @Test
    fun fallsBackToSmallArtwork() {
        val song = repo.parse(
            payload(trackJson(artwork480 = null, artwork150 = "https://img.example/150.jpg")),
            host,
        ).first()
        assertEquals("https://img.example/150.jpg", song.artworkUrl)
    }

    @Test
    fun skipsNonStreamableTracks() {
        val songs = repo.parse(
            payload(trackJson(id = "a", streamable = false), trackJson(id = "b")),
            host,
        )
        assertEquals(1, songs.size)
        assertEquals("b", songs.first().id)
    }

    @Test
    fun skipsBlankTitles() {
        val songs = repo.parse(
            payload("""{"id":"x","title":"   ","user":{"name":"A"}}""", trackJson(id = "y")),
            host,
        )
        assertEquals(1, songs.size)
        assertEquals("y", songs.first().id)
    }

    @Test
    fun parsesMultipleTracksInOrder() {
        val songs = repo.parse(
            payload(trackJson(id = "one"), trackJson(id = "two"), trackJson(id = "three")),
            host,
        )
        assertEquals(listOf("one", "two", "three"), songs.map { it.id })
        assertTrue(songs.all { it.streamUrl.startsWith(host) })
    }
}
