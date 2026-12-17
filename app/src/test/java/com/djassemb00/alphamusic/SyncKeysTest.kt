package com.djassemb00.alphamusic

import com.djassemb00.alphamusic.data.db.FavoriteEntity
import com.djassemb00.alphamusic.data.repository.SyncRepository
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Regression guards for the favourites-sync key contract (R40, tested
 * R43): matching runs across devices by normalised (title, artist)
 * because MediaStore ids are device-local — if these keys ever diverge
 * between the local-entity path and the Supabase-row path, the union
 * would duplicate every song on the second device.
 */
class SyncKeysTest {

    private fun entity(title: String, artist: String) = FavoriteEntity(
        songId = 1L,
        title = title,
        artist = artist,
        album = "Album",
        artworkUri = null,
        durationMs = 180_000L,
        contentUri = "content://media/external/audio/media/1",
    )

    @Test
    fun `local entity and supabase row produce the same key for the same song`() {
        val local = SyncRepository.rowKey(entity("Song Title", "Artist Name"))
        val remote = SyncRepository.rowKey(
            JSONObject("""{"title":"Song Title","artist":"Artist Name","media_id":"x"}""")
        )
        assertEquals(local, remote)
    }

    @Test
    fun `key normalisation trims and lowercases both sides`() {
        val local = SyncRepository.rowKey(entity("  Song Title ", " ARTIST NAME "))
        val remote = SyncRepository.rowKey(
            JSONObject("""{"title":"song title","artist":"artist name"}""")
        )
        assertEquals(local, remote)
        assertEquals("song title|artist name", local)
    }

    @Test
    fun `different songs never collide`() {
        val a = SyncRepository.songKey("Song", "Artist A")
        val b = SyncRepository.songKey("Song", "Artist B")
        assertNotEquals(a, b)

        val c = SyncRepository.songKey("Song One", "Artist")
        val d = SyncRepository.songKey("Song", "One Artist")
        assertNotEquals(c, d)
    }

    @Test
    fun `songKey is stable for empty strings`() {
        assertEquals("|", SyncRepository.songKey("", ""))
        assertEquals("|", SyncRepository.songKey("   ", "  "))
    }

    @Test
    fun `rowKey tolerates missing fields in a supabase row`() {
        val key = SyncRepository.rowKey(JSONObject("{}"))
        assertEquals("|", key)
    }
}
