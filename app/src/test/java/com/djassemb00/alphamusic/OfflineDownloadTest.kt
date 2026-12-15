package com.djassemb00.alphamusic

import com.djassemb00.alphamusic.playback.DownloadState
import com.djassemb00.alphamusic.playback.OfflineManager
import com.djassemb00.alphamusic.util.filterOffline
import com.djassemb00.alphamusic.util.wifiOnlyBlocks
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pure helpers of the offline download queue (R14): file naming,
 * extension sniffing, progress math and size formatting.
 */
class OfflineDownloadTest {

    @Test
    fun sanitizeStripsUnsafeCharacters() {
        assertEquals(
            "ACDC - Highway to Hell",
            OfflineManager.sanitizeFileName("AC/DC", "Highway to Hell?"),
        )
        assertEquals(
            "Artist - Song Remix",
            OfflineManager.sanitizeFileName("Artist", "Song: Remix!"),
        )
    }

    @Test
    fun sanitizeKeepsLettersDigitsSpacesDashUnderscore() {
        assertEquals(
            "Céline Dion - My Song_1",
            OfflineManager.sanitizeFileName("Céline Dion", "My Song_1"),
        )
    }

    @Test
    fun extensionSniffsMp3Urls() {
        assertEquals("mp3", OfflineManager.extensionFor("https://host/a/b/song.mp3"))
        assertEquals("m4a", OfflineManager.extensionFor("https://host/song.m4a"))
    }

    @Test
    fun extensionFallsBackToMp3() {
        // Audius-style urls: no real file extension before the query.
        assertEquals(
            "mp3",
            OfflineManager.extensionFor(
                "https://discoveryprovider.audius.co/v1/tracks/x/stream?app_name=App",
            ),
        )
        assertEquals("mp3", OfflineManager.extensionFor("https://host/stream"))
    }

    @Test
    fun percentComputesAndClamps() {
        assertEquals(50, OfflineManager.percentOf(50, 100))
        assertEquals(100, OfflineManager.percentOf(150, 100))
        assertEquals(0, OfflineManager.percentOf(0, 100))
        // Unknown total (chunked transfer) reports -1.
        assertEquals(-1, OfflineManager.percentOf(10, -1))
        assertEquals(-1, OfflineManager.percentOf(0, 0))
    }

    @Test
    fun formatSizeUsesStableUnits() {
        assertEquals("0 B", OfflineManager.formatSize(0))
        assertEquals("1023 B", OfflineManager.formatSize(1023))
        assertEquals("1.5 KB", OfflineManager.formatSize(1536))
        assertEquals("5.0 MB", OfflineManager.formatSize(5L * 1024 * 1024))
        assertEquals("2.00 GB", OfflineManager.formatSize(2L * 1024 * 1024 * 1024))
    }

    @Test
    fun bulkPlanSkipsActiveAndDoneButRetriesFailed() {
        val states = mapOf(
            "a" to DownloadState.Queued,
            "b" to DownloadState.Downloading(40),
            "c" to DownloadState.Done,
            "d" to DownloadState.Failed,
        )
        val plan = OfflineManager.bulkPlan(
            states = states,
            candidates = listOf("a", "b", "c", "d", "e"),
            cap = 50,
        )
        assertEquals(listOf("d", "e"), plan)
    }

    @Test
    fun bulkPlanCapsAndDedupes() {
        val plan = OfflineManager.bulkPlan(
            states = emptyMap(),
            candidates = listOf("x", "x", "y", "z"),
            cap = 2,
        )
        assertEquals(listOf("x", "y"), plan)
    }

    @Test
    fun wifiOnlyBlocksOnlyOnMeteredNetworks() {
        // Off: allowed anywhere.
        assertEquals(false, wifiOnlyBlocks(wifiOnly = false, isMetered = true))
        assertEquals(false, wifiOnlyBlocks(wifiOnly = false, isMetered = false))
        // On: blocked on mobile data, allowed on Wi-Fi.
        assertEquals(true, wifiOnlyBlocks(wifiOnly = true, isMetered = true))
        assertEquals(false, wifiOnlyBlocks(wifiOnly = true, isMetered = false))
    }

    @Test
    fun filterOfflineDropsOnlineItemsOnlyWhenOffline() {
        val mixed = listOf("local-1", "live-2", "station-3", "local-4")
        val isOnlineItem: (String) -> Boolean = {
            it.startsWith("live-") || it.startsWith("station-")
        }
        assertEquals(
            mixed,
            filterOffline(mixed, isOnline = true, isOnlineItem = isOnlineItem),
        )
        assertEquals(
            listOf("local-1", "local-4"),
            filterOffline(mixed, isOnline = false, isOnlineItem = isOnlineItem),
        )
    }
}
