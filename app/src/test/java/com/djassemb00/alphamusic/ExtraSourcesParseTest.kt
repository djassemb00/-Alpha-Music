package com.djassemb00.alphamusic

import com.djassemb00.alphamusic.data.repository.ArchiveRepository
import com.djassemb00.alphamusic.data.repository.ArchiveTrack
import com.djassemb00.alphamusic.data.repository.RadioRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Parsing guards for the extra music sources: the Radio Browser
 * directory and the Internet Archive search/metadata payloads.
 * Malformed or odd-shaped responses must never crash the app or
 * produce unplayable stream URLs.
 */
class ExtraSourcesParseTest {

    private val radio = RadioRepository()
    private val archive = ArchiveRepository()

    // ------------------------------------------------------------- radio

    private fun stationJson(
        name: String = "Jazz FM",
        url: String = "https://stream.example/jazz",
        resolved: String? = "https://cdn.example/jazz.mp3",
        country: String = "Algeria",
        code: String = "DZ",
        bitrate: Int = 128,
        tags: String = "jazz,smooth",
    ): String = buildString {
        append("{")
        append("\"name\":\"$name\",")
        append("\"url\":\"$url\",")
        if (resolved != null) append("\"url_resolved\":\"$resolved\",")
        append("\"country\":\"$country\",")
        append("\"countrycode\":\"$code\",")
        append("\"bitrate\":$bitrate,")
        append("\"tags\":\"$tags\"")
        append("}")
    }

    @Test
    fun parsesAStation() {
        val stations = radio.parseStations("[${stationJson()}]")
        assertEquals(1, stations.size)
        val station = stations.first()
        assertEquals("Jazz FM", station.name)
        assertEquals("https://cdn.example/jazz.mp3", station.url)
        assertEquals("Algeria", station.country)
        assertEquals(128, station.bitrate)
        assertEquals("jazz,smooth", station.tags)
    }

    @Test
    fun stationFallsBackToUrlWhenResolvedMissing() {
        val stations = radio.parseStations("[${stationJson(resolved = null)}]")
        assertEquals("https://stream.example/jazz", stations.first().url)
    }

    @Test
    fun skipsStationsWithoutNameOrUrl() {
        val payload = "[${stationJson(name = "")}," +
            "${stationJson(url = "", resolved = null)},${stationJson()}]"
        assertEquals(1, radio.parseStations(payload).size)
    }

    // ----------------------------------------------------------- archive

    private fun searchPayload(vararg docs: String): String =
        """{"response":{"numFound":${docs.size},"docs":[${docs.joinToString(",")}]}}"""

    private fun docJson(
        identifier: String = "item-1",
        title: Any = "Archive Song",
        creator: Any = "Archive Artist",
    ): String = buildString {
        append("{")
        append("\"identifier\":\"$identifier\",")
        append("\"title\":${jsonValue(title)},")
        append("\"creator\":${jsonValue(creator)}")
        append("}")
    }

    private fun jsonValue(value: Any): String = when (value) {
        is String -> "\"$value\""
        is List<*> -> "[${value.joinToString(",") { "\"$it\"" }}]"
        else -> "\"$value\""
    }

    @Test
    fun parsesArchiveSearch() {
        val tracks = archive.parseSearch(searchPayload(docJson()))
        assertEquals(1, tracks.size)
        assertEquals("item-1", tracks.first().identifier)
        assertEquals("Archive Song", tracks.first().title)
        assertEquals("Archive Artist", tracks.first().artist)
    }

    @Test
    fun archiveArrayFieldsUseFirstEntry() {
        val payload = """
            {"response":{"docs":[
                {"identifier":"x","title":["First","Second"],"creator":["Solo"]}
            ]}}
        """.trimIndent()
        val tracks = archive.parseSearch(payload)
        assertEquals("First", tracks.first().title)
        assertEquals("Solo", tracks.first().artist)
    }

    private fun metadataPayload(
        name: String = "song.mp3",
        format: String = "VBR MP3",
        length: String = "180.5",
        alsoVideo: Boolean = true,
    ): String = buildString {
        append("""{"metadata":{"title":"Meta Title"},"files":[""")
        if (alsoVideo) {
            append("""{"name":"thumb.jpg","format":"JPEG"},""")
            append("""{"name":"clip.mp4","format":"h.264"},""")
        }
        append("""{"name":"$name","format":"$format","length":"$length"}]}""")
    }

    @Test
    fun resolvesMetadataToPlayableSong() {
        val track = ArchiveTrack("item-1", "", "")
        val song = archive.toLiveSong(track, metadataPayload())
        assertNotNull(song)
        assertEquals("arc-item-1", song!!.id)
        assertEquals("Meta Title", song.title)
        assertEquals(180_500L, song.durationMs)
        assertEquals(
            "https://archive.org/download/item-1/song.mp3",
            song.streamUrl,
        )
        assertEquals(
            "https://archive.org/services/img/item-1",
            song.artworkUrl,
        )
        assertTrue(song.mediaId.startsWith("live-"))
    }

    @Test
    fun prefersMp3OverOtherFormats() {
        val payload = """{"metadata":{},"files":[
            {"name":"a.ogg","format":"Ogg Vorbis","length":"10"},
            {"name":"b.mp3","format":"128Kbps MP3","length":"20"}]}"""
        val song = archive.toLiveSong(ArchiveTrack("i", "T", "A"), payload)
        assertEquals("https://archive.org/download/i/b.mp3", song!!.streamUrl)
        assertEquals(20_000L, song.durationMs)
    }

    @Test
    fun returnsNullWithoutAudioFiles() {
        val payload = """{"metadata":{},"files":[{"name":"t.jpg","format":"JPEG"}]}"""
        assertNull(archive.toLiveSong(ArchiveTrack("i", "T", "A"), payload))
    }

    @Test
    fun skipsDocsWithoutIdentifier() {
        val payload = """{"response":{"docs":[{"title":"No id"},{"identifier":"ok"}]}}"""
        val tracks = archive.parseSearch(payload)
        assertEquals(1, tracks.size)
        assertEquals("ok", tracks.first().identifier)
    }
}
