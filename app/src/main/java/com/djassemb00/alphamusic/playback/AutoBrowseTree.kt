package com.djassemb00.alphamusic.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.djassemb00.alphamusic.AlphaMusicApp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.data.model.isLive
import com.djassemb00.alphamusic.data.model.toSong
import kotlinx.coroutines.flow.first

/**
 * Browse tree for Android Auto (R24): snapshots the local library,
 * playlists, favorites, downloads, history and radio streams into
 * media3 [MediaItem]s, and resolves a tapped media id back to the queue
 * that should play it. Data is read on demand (the service awaits these
 * suspending calls asynchronously) so the tree always reflects the
 * current library. Children are capped to keep Binder transactions small
 * — Android Auto does not paginate anyway.
 */
class AutoBrowseTree(context: Context) {

    private val app = context.applicationContext
    private val container = (app as AlphaMusicApp).container

    /** Children lists served to browsers; doubles as playback queues. */
    private val served = mutableMapOf<String, List<MediaItem>>()

    /** Every item served so far, for getItem + playFromMediaId fallback. */
    private val items = mutableMapOf<String, MediaItem>()

    val root: MediaItem = MediaItem.Builder()
        .setMediaId(ROOT_ID)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle("Alpha Music")
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .build(),
        )
        .build()

    init {
        // Root sections are static; register them so getItem accepts the
        // Auto subscription before the first getChildren call.
        rootChildren().forEach { items[it.mediaId] = it }
        items[root.mediaId] = root
    }

    /** Children of [parentId], or null when the id is unknown. */
    suspend fun childrenOf(parentId: String): List<MediaItem>? {
        val children = when (parentId) {
            ROOT_ID -> rootChildren()
            SECTION_SONGS -> container.musicRepository.observeSongs()
                .first()
                .take(MAX_CHILDREN)
                .map { it.asItem() }

            SECTION_PLAYLISTS -> container.playlistsRepository.playlists
                .first()
                .map { pl ->
                    MediaItem.Builder()
                        .setMediaId(PLAYLIST_PREFIX + pl.id)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(pl.name)
                                .setIsBrowsable(true)
                                .setIsPlayable(false)
                                .build(),
                        )
                        .build()
                }

            SECTION_FAVORITES -> container.favoritesRepository.favorites
                .first()
                .take(MAX_CHILDREN)
                .map { it.toSong().asItem() }

            SECTION_DOWNLOADS -> {
                val downloaded = container.database.downloadDao().allIds().toSet()
                container.musicRepository.observeSongs()
                    .first()
                    .filter { it.id in downloaded }
                    .take(MAX_CHILDREN)
                    .map { it.asItem() }
            }

            SECTION_RECENT -> container.historyRepository.recents
                .first()
                .filter { !it.isLive }
                .take(MAX_CHILDREN)
                .map { it.toSong().asItem() }

            SECTION_RADIO -> container.streamsRepository.streams
                .first()
                .map { stream ->
                    MediaItem.Builder()
                        .setMediaId("stream-${stream.id}")
                        .setUri(Uri.parse(stream.url))
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(stream.name)
                                .setIsPlayable(true)
                                .setIsBrowsable(false)
                                .build(),
                        )
                        .build()
                }

            else -> {
                if (parentId.startsWith(PLAYLIST_PREFIX)) {
                    val playlistId = parentId.removePrefix(PLAYLIST_PREFIX).toLongOrNull()
                        ?: return null
                    container.playlistsRepository.songsIn(playlistId)
                        .first()
                        .take(MAX_CHILDREN)
                        .map { it.toSong().asItem() }
                } else {
                    return null
                }
            }
        }
        served[parentId] = children
        children.forEach { items[it.mediaId] = it }
        return children
    }

    /** The item for [mediaId] if it has been served (or is a root node). */
    fun itemOf(mediaId: String): MediaItem? = items[mediaId]

    /**
     * Queue that should play when [mediaId] is tapped: the served list
     * containing it, or a single-item fallback for ids not yet served.
     */
    fun queueFor(mediaId: String): Pair<List<MediaItem>, Int>? {
        served.values.forEach { list ->
            val index = list.indexOfFirst { it.mediaId == mediaId }
            if (index >= 0) return list to index
        }
        val single = items[mediaId] ?: return null
        return listOf(single) to 0
    }

    /** Title/artist matches for voice search (Auto "play …"). */
    suspend fun search(query: String): List<MediaItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val results = container.musicRepository.observeSongs()
            .first()
            .asSequence()
            .filter {
                it.title.contains(q, true) || it.artist.contains(q, true) ||
                    it.album.contains(q, true)
            }
            .take(MAX_SEARCH_RESULTS)
            .map { it.asItem() }
            .toList()
        // Register so a search-result tap resolves to a playable queue.
        served["search:$q"] = results
        results.forEach { items[it.mediaId] = it }
        return results
    }

    private fun rootChildren(): List<MediaItem> = listOf(
        section(SECTION_SONGS, app.getString(R.string.songs_section)),
        section(SECTION_PLAYLISTS, app.getString(R.string.nav_playlists)),
        section(SECTION_FAVORITES, app.getString(R.string.nav_favorites)),
        section(SECTION_DOWNLOADS, app.getString(R.string.nav_downloads)),
        section(SECTION_RECENT, app.getString(R.string.section_recent)),
        section(SECTION_RADIO, app.getString(R.string.radio_section)),
    )

    private fun section(id: String, title: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .build(),
            )
            .build()

    private fun Song.asItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(artworkUri)
                    .setIsPlayable(true)
                    .setIsBrowsable(false)
                    .build(),
            )
            .build()

    companion object {
        const val ROOT_ID = "root"
        const val SECTION_SONGS = "sec:songs"
        const val SECTION_PLAYLISTS = "sec:playlists"
        const val SECTION_FAVORITES = "sec:favorites"
        const val SECTION_DOWNLOADS = "sec:downloads"
        const val SECTION_RECENT = "sec:recent"
        const val SECTION_RADIO = "sec:radio"
        private const val PLAYLIST_PREFIX = "pl:"

        /** Binder-safe cap; Android Auto does not request further pages. */
        const val MAX_CHILDREN = 500
        const val MAX_SEARCH_RESULTS = 50
    }
}
