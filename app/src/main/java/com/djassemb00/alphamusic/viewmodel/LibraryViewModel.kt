package com.djassemb00.alphamusic.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.djassemb00.alphamusic.AlphaMusicApp
import com.djassemb00.alphamusic.data.db.FavoriteEntity
import com.djassemb00.alphamusic.data.db.PlaylistSongEntity
import com.djassemb00.alphamusic.data.db.PlaylistWithCount
import com.djassemb00.alphamusic.data.db.RecentPlayEntity
import com.djassemb00.alphamusic.data.model.LiveSong
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.data.model.Stream
import com.djassemb00.alphamusic.data.model.isLive
import com.djassemb00.alphamusic.data.model.toLiveSong
import com.djassemb00.alphamusic.data.model.toSong
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Exposes the whole music library: local songs, favorites, playlists and
 * radio streams, plus the actions that modify them.
 */
class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as AlphaMusicApp).container
    private val musicRepository = container.musicRepository
    private val favoritesRepository = container.favoritesRepository
    private val playlistsRepository = container.playlistsRepository
    private val streamsRepository = container.streamsRepository
    private val historyRepository = container.historyRepository
    private val liveMusicRepository = container.liveMusicRepository
    private val liveFavoritesRepository = container.liveFavoritesRepository
    val playerController = container.playerController

    /**
     * Deletes local songs by MediaStore id. Returns an intent sender the
     * UI must launch for the system confirmation (API 30+), or null when
     * the rows were deleted directly (older versions).
     */
    fun deleteLocalSongs(ids: List<Long>): android.content.IntentSender? =
        musicRepository.createDeleteIntentSender(ids)

    /** Shuffles through the whole local library (app icon shortcut #29). */
    fun playRandomLocal() {
        val list = songs.value
        if (list.isEmpty()) return
        playerController.playSongs(list, (0 until list.size).random())
        if (!playerController.state.value.shuffleEnabled) {
            playerController.toggleShuffle()
        }
    }

    // ---------------------------------------------------- live favorites

    /** Online songs the user marked as favorites (kept outside the DB). */
    val liveFavorites: StateFlow<List<LiveSong>> = liveFavoritesRepository.favorites

    fun toggleLiveFavorite(song: LiveSong) {
        liveFavoritesRepository.toggle(song)
    }

    /** Cover art of a playlist's first song, for the playlists grid. */
    suspend fun playlistFirstArtwork(playlistId: Long): String? =
        playlistsRepository.firstArtwork(playlistId)

    /** Local songs from MediaStore. */
    val songs: StateFlow<List<Song>> = musicRepository.observeSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Ids of favorite songs, kept in sync with the favorites table. */
    private val _favoriteIds = MutableStateFlow<Set<Long>>(emptySet())
    val favoriteIds: StateFlow<Set<Long>> = _favoriteIds.asStateFlow()

    /** Songs that match the current search query. */
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val filteredSongs: StateFlow<List<Song>> = combine(songs, _query) { list, query ->
        if (query.isBlank()) list
        else {
            val q = query.trim()
            list.filter {
                it.title.contains(q, true) || it.artist.contains(q, true) ||
                    it.album.contains(q, true)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favorites: StateFlow<List<FavoriteEntity>> = favoritesRepository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<PlaylistWithCount>> = playlistsRepository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val streams: StateFlow<List<Stream>> = streamsRepository.streams
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Recently played local songs (newest first), for the home screen carousel. */
    val recentSongs: StateFlow<List<Song>> = historyRepository.recents
        .map { list -> list.filter { !it.isLive }.map { it.toSong() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Full play history (newest first) for the history screen. */
    val recentHistory: StateFlow<List<RecentPlayEntity>> = historyRepository.recents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Most-played songs (top 5) for the history screen. */
    val topPlayed: StateFlow<List<RecentPlayEntity>> = historyRepository.topPlayed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Online songs from the listening history (newest first) — live tab. */
    val recentLive: StateFlow<List<LiveSong>> = historyRepository.recents
        .map { list -> list.filter { it.isLive }.map { it.toLiveSong() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Total listening time in milliseconds. */
    val totalListeningMs: StateFlow<Long> = historyRepository.totalListeningMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    // ------------------------------------------------------ live music

    private val _live = MutableStateFlow(LiveMusicState())
    val live: StateFlow<LiveMusicState> = _live.asStateFlow()
    private var liveJob: Job? = null

    fun onLiveQueryChange(query: String) {
        _live.value = _live.value.copy(query = query)
        liveJob?.cancel()
        liveJob = viewModelScope.launch {
            delay(500) // debounce while typing
            loadLive()
        }
    }

    fun refreshLive() {
        liveJob?.cancel()
        liveJob = viewModelScope.launch { loadLive() }
    }

    private suspend fun loadLive() {
        val query = _live.value.query.trim()
        _live.value = _live.value.copy(loading = true, error = false)
        val result = runCatching {
            if (query.isEmpty()) liveMusicRepository.trending()
            else liveMusicRepository.search(query)
        }
        _live.value = _live.value.copy(
            loading = false,
            songs = result.getOrElse { emptyList() },
            error = result.isFailure,
        )
    }

    // --------------------------------------------------- unified search

    private val _searchLive = MutableStateFlow(LiveMusicState())
    val searchLive: StateFlow<LiveMusicState> = _searchLive.asStateFlow()
    private var searchLiveJob: Job? = null

    /**
     * Live-catalog results for the home screen's unified search.
     * Kept separate from the Live tab's own query so the two screens
     * don't overwrite each other.
     */
    fun onSearchLiveQuery(query: String) {
        searchLiveJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _searchLive.value = LiveMusicState()
            return
        }
        searchLiveJob = viewModelScope.launch {
            delay(500) // debounce while typing
            _searchLive.value = _searchLive.value.copy(
                loading = true,
                error = false,
                query = trimmed,
            )
            val result = runCatching { liveMusicRepository.search(trimmed) }
            _searchLive.value = _searchLive.value.copy(
                loading = false,
                songs = result.getOrElse { emptyList() },
                error = result.isFailure,
            )
        }
    }

    init {
        viewModelScope.launch {
            _favoriteIds.value = favoritesRepository.favoriteIds()
            streamsRepository.seedIfEmpty()
        }
        // Load the online catalog as soon as the app starts.
        viewModelScope.launch { loadLive() }
        // Record every local song that starts playing into the history.
        viewModelScope.launch {
            var lastRecorded: String? = null
            playerController.state.collect { state ->
                val mediaId = state.mediaId ?: return@collect
                if (state.isPlaying && mediaId != lastRecorded && !mediaId.startsWith("stream-")) {
                    lastRecorded = mediaId
                    if (mediaId.startsWith("live-")) {
                        playerController.liveQueue
                            .firstOrNull { it.mediaId == mediaId }
                            ?.let { historyRepository.recordLivePlay(it) }
                    } else {
                        songs.value.firstOrNull { it.mediaId == mediaId }?.let { song ->
                            historyRepository.recordPlay(song)
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ search

    fun onQueryChange(value: String) {
        _query.value = value
    }

    // --------------------------------------------------------- favorites

    fun toggleFavorite(song: Song) {
        viewModelScope.launch {
            val currentlyFavorite = song.id in _favoriteIds.value
            favoritesRepository.toggle(song, currentlyFavorite)
            _favoriteIds.value = favoritesRepository.favoriteIds()
        }
    }

    // -------------------------------------------------------- playlists

    fun createPlaylist(name: String, onCreated: (Long) -> Unit = {}) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = playlistsRepository.create(name)
            onCreated(id)
        }
    }

    suspend fun getPlaylist(playlistId: Long): com.djassemb00.alphamusic.data.db.PlaylistEntity? =
        playlistsRepository.getPlaylist(playlistId)

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch { playlistsRepository.delete(playlistId) }
    }

    fun addSongToPlaylist(playlistId: Long, song: Song) {
        viewModelScope.launch { playlistsRepository.addSong(playlistId, song) }
    }

    fun addLiveSongToPlaylist(playlistId: Long, song: LiveSong) {
        viewModelScope.launch { playlistsRepository.addLiveSong(playlistId, song) }
    }

    fun removeSongFromPlaylist(playlistId: Long, mediaId: String) {
        viewModelScope.launch { playlistsRepository.removeSong(playlistId, mediaId) }
    }

    fun playlistSongs(playlistId: Long): kotlinx.coroutines.flow.Flow<List<PlaylistSongEntity>> =
        playlistsRepository.songsIn(playlistId)

    // --------------------------------------------------- artists & albums

    /** Artist/album chosen for the detail screen, set right before navigating. */
    var selectedArtist: String? = null
        private set
    var selectedAlbum: String? = null
        private set

    fun openArtist(name: String) {
        selectedArtist = name
    }

    fun openAlbum(name: String) {
        selectedAlbum = name
    }

    // ------------------------------------------------------ live artist

    /** Audius artist chosen for the live artist page. */
    var selectedLiveArtistId: String? = null
        private set
    var selectedLiveArtistName: String? = null
        private set

    private val _liveArtistState = MutableStateFlow(LiveArtistState())
    val liveArtistState: StateFlow<LiveArtistState> = _liveArtistState.asStateFlow()

    /** Loads the artist's tracks from Audius and remembers the selection. */
    fun openLiveArtist(song: LiveSong) {
        val id = song.artistId ?: return
        selectedLiveArtistId = id
        selectedLiveArtistName = song.artist
        loadLiveArtistTracks(id)
    }

    /** Retries the last artist page load. */
    fun retryLiveArtist() {
        selectedLiveArtistId?.let(::loadLiveArtistTracks)
    }

    private fun loadLiveArtistTracks(id: String) {
        _liveArtistState.value = LiveArtistState(loading = true)
        viewModelScope.launch {
            _liveArtistState.value = try {
                LiveArtistState(songs = liveMusicRepository.artistTracks(id))
            } catch (e: Exception) {
                LiveArtistState(error = true)
            }
        }
    }

    // ----------------------------------------------------------- streams

    fun addStream(name: String, url: String) {
        viewModelScope.launch { streamsRepository.add(name, url) }
    }

    fun deleteStream(stream: Stream) {
        viewModelScope.launch { streamsRepository.delete(stream) }
    }
}

/** UI state for the online (live) song catalog. */
data class LiveMusicState(
    val loading: Boolean = false,
    val error: Boolean = false,
    val query: String = "",
    val songs: List<LiveSong> = emptyList(),
)

/** UI state for an Audius artist page. */
data class LiveArtistState(
    val loading: Boolean = false,
    val error: Boolean = false,
    val songs: List<LiveSong> = emptyList(),
)
