package com.djassemb00.alphamusic.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.djassemb00.alphamusic.AlphaMusicApp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.db.FavoriteEntity
import com.djassemb00.alphamusic.data.db.PlaylistSongEntity
import com.djassemb00.alphamusic.data.analysis.AnalysisCounts
import com.djassemb00.alphamusic.data.analysis.RecognitionService
import com.djassemb00.alphamusic.data.analysis.SongAnalyzer
import com.djassemb00.alphamusic.data.db.PlaylistWithCount
import com.djassemb00.alphamusic.data.db.SongAnalysisEntity
import com.djassemb00.alphamusic.data.db.RecentPlayEntity
import com.djassemb00.alphamusic.data.model.LiveSong
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.data.model.Stream
import com.djassemb00.alphamusic.data.model.isLive
import com.djassemb00.alphamusic.data.model.toLiveSong
import com.djassemb00.alphamusic.data.model.toSong
import com.djassemb00.alphamusic.data.repository.RadioStation
import com.djassemb00.alphamusic.playback.DownloadState
import com.djassemb00.alphamusic.playback.OfflineManager
import com.djassemb00.alphamusic.util.wifiOnlyBlocks
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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

    /** R38 — podcast feeds (iTunes discovery + RSS playback). */
    val podcastRepository get() = container.podcastRepository

    /** R41 — shared playlists and the account session (for dialogs). */
    val sharedPlaylistsRepository get() = container.sharedPlaylistsRepository
    val accountRepository get() = container.accountRepository
    private val playlistsRepository = container.playlistsRepository
    private val streamsRepository = container.streamsRepository
    private val historyRepository = container.historyRepository
    private val liveMusicRepository = container.liveMusicRepository
    private val liveFavoritesRepository = container.liveFavoritesRepository
    private val offlineManager = container.offlineManager
    val playerController = container.playerController

    /** True while the device has a working internet connection (R17). */
    val isOnline = container.connectivityObserver.isOnline

    /** Live download states keyed by stream url (R14). */
    val downloadStates: StateFlow<Map<String, DownloadState>> = offlineManager.states

    private var lastDownloadStates: Map<String, DownloadState> = emptyMap()

    init {
        // Toasts when a queued download finishes or fails (#14).
        viewModelScope.launch {
            offlineManager.states.collect { current ->
                current.forEach { (url, state) ->
                    val previous = lastDownloadStates[url]
                    when {
                        state is DownloadState.Done &&
                            previous !is DownloadState.Done ->
                            toast(R.string.download_done)
                        state is DownloadState.Failed &&
                            previous !is DownloadState.Failed ->
                            toast(R.string.download_failed)
                    }
                }
                lastDownloadStates = current
            }
        }
    }

    private fun toast(messageRes: Int) {
        val app = getApplication<Application>()
        android.widget.Toast.makeText(
            app,
            app.getString(messageRes),
            android.widget.Toast.LENGTH_SHORT,
        ).show()
    }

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

    /**
     * Songs similar to what the listener plays most (#15): artists are
     * weighted by how often they appear in the play history (live plays
     * count too), and tracks played recently are excluded so the section
     * always offers something new.
     */
    val recommended: StateFlow<List<Song>> =
        combine(songs, topPlayed) { library, history ->
            if (library.isEmpty() || history.isEmpty()) return@combine emptyList()
            val weights = mutableMapOf<String, Int>()
            history.forEach { row ->
                val key = row.artist.trim().lowercase()
                if (key.isNotEmpty()) {
                    weights[key] = (weights[key] ?: 0) + row.playCount
                }
            }
            val playedRecently = history.map { it.mediaId }.toSet()
            library.asSequence()
                .filter { it.mediaId !in playedRecently }
                .map { song -> song to (weights[song.artist.trim().lowercase()] ?: 0) }
                .filter { it.second > 0 }
                .sortedByDescending { it.second }
                .take(10)
                .map { it.first }
                .toList()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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
            when (_liveSource.value) {
                LiveSource.AUDIUS ->
                    if (query.isEmpty()) liveMusicRepository.trending()
                    else liveMusicRepository.search(query)
                LiveSource.ARCHIVE ->
                    if (query.isEmpty()) archiveRepository.popular()
                    else archiveRepository.search(query)
            }
        }
        _live.value = _live.value.copy(
            loading = false,
            songs = result.getOrElse { emptyList() },
            error = result.isFailure,
        )
    }

    // --------------------------------------------- extra sources (round 12)

    private val radioRepository = container.radioRepository
    private val archiveRepository = container.archiveRepository

    /** Catalog source for the Live tab: Audius or the Internet Archive. */
    enum class LiveSource { AUDIUS, ARCHIVE }

    private val _liveSource = MutableStateFlow(LiveSource.AUDIUS)
    val liveSource: StateFlow<LiveSource> = _liveSource.asStateFlow()

    fun setLiveSource(source: LiveSource) {
        if (source == _liveSource.value) return
        _liveSource.value = source
        refreshLive()
    }

    // World radio stations from the open Radio Browser directory.
    private val _stations = MutableStateFlow<List<RadioStation>>(emptyList())
    val stations: StateFlow<List<RadioStation>> = _stations.asStateFlow()
    private val _stationsLoading = MutableStateFlow(false)
    val stationsLoading: StateFlow<Boolean> = _stationsLoading.asStateFlow()
    private var stationsJob: Job? = null

    fun onStationQueryChange(query: String) {
        stationsJob?.cancel()
        stationsJob = viewModelScope.launch {
            delay(400) // debounce while typing
            if (query.isBlank()) {
                _stations.value = emptyList()
                return@launch
            }
            _stationsLoading.value = true
            val result = runCatching { radioRepository.search(query) }
            _stationsLoading.value = false
            _stations.value = result.getOrElse { emptyList() }
        }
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
            // R40 — best-effort favorites sync when a session exists.
            if (container.accountRepository.isSignedIn) {
                runCatching { container.syncRepository.syncFavorites() }
            }
            // R42 — apply followed Jam states to the local player.
            com.djassemb00.alphamusic.data.repository.JamCenter.attach { s ->
                // R45 — the poll invokes this on IO; hop to the main
                // thread before touching the player and never let a
                // failed apply escape into the poll loop.
                viewModelScope.launch { runCatching { applyJamState(s) } }
            }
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
                    runCatching {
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
    }

    /**
     * R42 — applies a followed Jam state: starts the media when it
     * changed (local match first, direct stream as fallback), toggles
     * play/pause, and re-seeks when the drift exceeds2.5 s.
     */
    private fun applyJamState(
        s: com.djassemb00.alphamusic.data.repository.JamCenter.JamSession,
    ) {
        val media = s.media ?: return
        val current = playerController.state.value
        val sameSong = current.title == media.title && current.artist == media.artist
        if (sameSong) {
            if (s.isPlaying != current.isPlaying) playerController.playPause()
            val drift = kotlin.math.abs(current.positionMs - s.positionMs)
            if (drift > 2_500L) playerController.seekTo(s.positionMs)
            return
        }
        val local = songs.value.firstOrNull {
            it.title.trim().equals(media.title.trim(), ignoreCase = true) &&
                it.artist.trim().equals(media.artist.trim(), ignoreCase = true)
        }
        when {
            local != null -> playerController.playSongs(listOf(local), 0)
            !media.streamUrl.isNullOrBlank() -> playerController.playLiveSongs(
                listOf(
                    LiveSong(
                        id = "jam-${media.title.hashCode()}",
                        title = media.title,
                        artist = media.artist,
                        durationMs = 0L,
                        artworkUrl = media.artworkUrl,
                        streamUrl = media.streamUrl,
                    ),
                ),
                0,
            )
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

    // ------------------------------------------------------- downloads (#14)

    /**
     * Queues an online song into the offline download worker; toasts on
     * enqueue, when offline, and on completion (R14/R15).
     */
    fun downloadLiveSong(song: LiveSong) {
        downloadSong(
            url = song.streamUrl,
            title = song.title,
            artist = song.artist,
        )
    }

    /** Same as [downloadLiveSong] for the song shown on screen (R15). */
    fun downloadSong(url: String, title: String, artist: String) {
        if (!container.connectivityObserver.isOnline.value) {
            toast(R.string.download_needs_network)
            return
        }
        if (wifiOnlyBlocks(
                container.settingsRepository.wifiOnlyDownloads.value,
                container.connectivityObserver.isMetered(),
            )
        ) {
            toast(R.string.download_needs_wifi)
            return
        }
        if (offlineManager.enqueue(url = url, title = title, artist = artist)) {
            toast(R.string.download_queued)
        }
    }

    /** Cancels a queued or running download (row menu, player button). */
    fun cancelDownload(url: String) {
        offlineManager.cancel(url)
    }

    /**
     * Bulk "download playlist" tap (R15): downloadable online songs that
     * are not already queued/running/done, capped at 50 per tap.
     */
    fun downloadSongsForOffline(songs: List<LiveSong>) {
        if (!container.connectivityObserver.isOnline.value) {
            toast(R.string.download_needs_network)
            return
        }
        if (wifiOnlyBlocks(
                container.settingsRepository.wifiOnlyDownloads.value,
                container.connectivityObserver.isMetered(),
            )
        ) {
            toast(R.string.download_needs_wifi)
            return
        }
        val candidates = songs.filter { it.isDownloadable }.map { it.streamUrl }
        val plan = OfflineManager.bulkPlan(
            states = downloadStates.value,
            candidates = candidates,
            cap = BULK_DOWNLOAD_CAP,
        )
        plan.forEach { url ->
            val song = songs.first { it.streamUrl == url }
            offlineManager.enqueue(
                url = song.streamUrl,
                title = song.title,
                artist = song.artist,
            )
        }
        if (plan.isNotEmpty()) {
            val app = getApplication<Application>()
            android.widget.Toast.makeText(
                app,
                app.getString(R.string.download_count, plan.size),
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }

    /** Rows the app recorded for songs downloaded offline (R16). */
    val appDownloads = container.database.downloadDao().observeAll()

    /**
     * Drops the Room bookkeeping and returns the system confirmation
     * sender that removes the actual files — same contract as
     * [deleteLocalSongs] (null on old APIs where rows go directly).
     */
    fun deleteAppDownloads(mediaStoreIds: List<Long>): android.content.IntentSender? {
        viewModelScope.launch {
            val dao = container.database.downloadDao()
            mediaStoreIds.forEach { dao.delete(it) }
        }
        return musicRepository.createDeleteIntentSender(mediaStoreIds)
    }

    /**
     * Integrity sweep for the Downloads screen (R18): drops records
     * whose files vanished and returns how many kept files look damaged.
     */
    suspend fun sweepIntegrity(): Int = container.offlineManager.sweepIntegrity()

    // --- Local analysis pipeline (R19) -------------------------------------

    /** Live progress of the analysis pass for the future tools UI (R21). */
    val analysisRunning: StateFlow<Boolean> = container.analysisManager.running

    /** Counters (total/analyzed/skipped/failed) of the analysis pass. */
    val analysisCounts: StateFlow<AnalysisCounts> = container.analysisManager.counts

    /**
     * Runs the local analysis pass over the current library snapshot.
     * Rows whose DATE_MODIFIED did not change are skipped by the manager.
     */
    fun startAnalysis() {
        val snapshot = songs.value
        if (snapshot.isNotEmpty()) {
            container.analysisManager.analyzeAll(snapshot)
        }
    }

    /**
     * R20 deferral: flush rows analyzed while offline once a real library
     * snapshot exists, then again on every connectivity return.
     */
    init {
        // Flush rows analyzed while offline once a real snapshot exists…
        viewModelScope.launch {
            songs.first { it.isNotEmpty() }.let { snapshot ->
                container.analysisManager.recognizePending(snapshot)
            }
        }
        // …and again on every connectivity return.
        viewModelScope.launch {
            var wasOnline = container.connectivityObserver.isOnline.value
            container.connectivityObserver.isOnline.collect { online ->
                if (online && !wasOnline) {
                    container.analysisManager.recognizePending(songs.value)
                }
                wasOnline = online
            }
        }
        // Auto-analyze new or changed files as they appear (R23). The first
        // snapshot only sets the baseline — bulk analysis stays manual.
        viewModelScope.launch {
            var previous = emptyMap<Long, Long>()
            musicRepository.observeSongs().collect { list ->
                val current = list.associate { it.id to it.dateModified }
                val changed = if (previous.isEmpty()) {
                    emptyList()
                } else {
                    list.filter { previous[it.id] != it.dateModified }
                }
                previous = current
                val enabled = container.settingsRepository.autoAnalyze.value
                if (enabled && changed.isNotEmpty()) {
                    container.analysisManager.analyzeAll(changed)
                }
            }
        }
    }

    // --- Rename suggestions (R21) ------------------------------------------

    /** Pending rename suggestions (recognized but not applied yet). */
    private val _suggestions = MutableStateFlow<List<SongAnalysisEntity>>(emptyList())
    val suggestions: StateFlow<List<SongAnalysisEntity>> = _suggestions.asStateFlow()

    /** Applied renames that are still undoable. */
    private val _renamedSongs = MutableStateFlow<List<SongAnalysisEntity>>(emptyList())
    val renamedSongs: StateFlow<List<SongAnalysisEntity>> = _renamedSongs.asStateFlow()

    /** Reloads the pending/renamed lists after analysis or a rename action. */
    fun refreshRenameLists() {
        viewModelScope.launch {
            _suggestions.value = container.analysisManager.suggestionRows()
            _renamedSongs.value = container.analysisManager.renamedRows()
        }
    }

    /** Applies one suggestion (R21); restricted files are marked, not crashed. */
    fun applyRename(song: Song) {
        viewModelScope.launch {
            container.analysisManager.applyRename(song)
            refreshRenameLists()
        }
    }

    /** Restores the previous name of an applied rename (R21 undo). */
    fun undoRename(song: Song) {
        viewModelScope.launch {
            container.analysisManager.undoRename(song)
            refreshRenameLists()
        }
    }

    // ------------------------------------------------------- tag editor (R25)

    suspend fun readTags(song: Song): com.djassemb00.alphamusic.data.tags.TagValues =
        container.tagEditor.read(song)

    suspend fun saveTags(
        song: Song,
        values: com.djassemb00.alphamusic.data.tags.TagValues,
    ): com.djassemb00.alphamusic.data.analysis.RenameOutcome =
        container.tagEditor.save(song, values)

    // --------------------------------------------------- folder browser (R25)

    /** Local songs grouped by directory for the folder browser. */
    suspend fun folderLibrary(): Map<String, List<Song>> {
        val songs = container.musicRepository.observeSongs().first()
        val paths = container.musicRepository.audioPaths()
        return songs
            .mapNotNull { song ->
                val path = paths[song.id] ?: return@mapNotNull null
                path.substringBeforeLast('/') to song
            }
            .groupBy({ it.first }, { it.second })
    }

    // ---------------------------------------------------------- seed radio (R26)

    /**
     * Builds and plays an extended local queue from one seed song:
     * same album → same artist → same genre → random fill, deduplicated,
     * capped at 50. Fully offline — no streaming backend involved.
     */
    fun startSeedRadio(seed: Song) {
        val all = songs.value
        if (all.isEmpty()) return
        val others = all.filter { it.id != seed.id }
        val sameAlbum = if (seed.album.isNotBlank()) {
            others.filter { it.album == seed.album }
        } else {
            emptyList()
        }
        val sameArtist = if (seed.artist.isNotBlank()) {
            others.filter { it.artist == seed.artist }
        } else {
            emptyList()
        }
        val sameGenre = if (seed.genres.isNotEmpty()) {
            others.filter { other -> seed.genres.any { it in other.genres } }
        } else {
            emptyList()
        }
        val near = (sameAlbum + sameArtist + sameGenre).distinctBy { it.id }.shuffled()
        val nearIds = near.map { it.id }.toSet()
        val rest = others.filter { it.id !in nearIds }.shuffled()
        val cap = 50
        val queue = buildList {
            add(seed)
            addAll(near)
            if (size < cap) addAll(rest.take(cap - size))
        }
        playerController.playSongs(queue, 0)
    }

    /** One-tap batch: applies every suggestion that hits the HIGH tier. */
    fun applyHighConfidence(songs: List<Song>) {
        viewModelScope.launch {
            val byId = songs.associateBy { it.id }
            val targets = container.analysisManager.suggestionRows()
                .filter { it.confidence >= RecognitionService.HIGH_THRESHOLD }
                .mapNotNull { row -> byId[row.mediaStoreId] }
            // One system consent covers every foreign file in the batch;
            // per-row retries are suppressed so a denial asks only once.
            val uris = targets.map { song ->
                android.content.ContentUris.withAppendedId(
                    android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    song.id,
                )
            }
            container.requestMediaWriteAccess(uris)
            targets.forEach { song ->
                container.analysisManager.applyRename(song, requestGrantIfBlocked = false)
            }
            refreshRenameLists()
        }
    }

    private companion object {
        const val BULK_DOWNLOAD_CAP = 50
    }

    fun removeSongFromPlaylist(playlistId: Long, mediaId: String) {
        viewModelScope.launch { playlistsRepository.removeSong(playlistId, mediaId) }
    }

    fun playlistSongs(playlistId: Long): kotlinx.coroutines.flow.Flow<List<PlaylistSongEntity>> =
        playlistsRepository.songsIn(playlistId)

    // ------------------------------------------------------ duplicates (#9)

    /**
     * Groups local songs that look like copies of each other: same
     * normalized title, artist and duration (to the second). Each group is
     * sorted so the lowest MediaStore id is kept as the survivor.
     */
    fun findDuplicates(): List<List<Song>> = songs.value
        .groupBy { song ->
            val title = song.title.trim().lowercase()
            val artist = song.artist.trim().lowercase()
            "$title|$artist|${song.durationMs / 1000}"
        }
        .values
        .filter { it.size > 1 }
        .map { group -> group.sortedBy { it.id } }

    /**
     * Merges playlist and favorite references of every duplicate into its
     * keeper, then asks the system to delete the extra files (#9). The
     * callback receives the confirmation [android.content.IntentSender]
     * (null on old APIs where rows were deleted directly, or when there
     * was nothing to delete).
     */
    fun removeDuplicates(onReady: (android.content.IntentSender?) -> Unit) {
        viewModelScope.launch {
            val duplicateIds = mutableSetOf<Long>()
            findDuplicates().forEach { group ->
                val keeper = group.first()
                group.drop(1).forEach { duplicate ->
                    playlistsRepository.repointToKeeper(keeper, duplicate)
                    val favoriteIds = _favoriteIds.value
                    if (duplicate.id in favoriteIds) {
                        if (keeper.id !in favoriteIds) {
                            favoritesRepository.toggle(keeper, true)
                        }
                        favoritesRepository.toggle(duplicate, false)
                    }
                    duplicateIds += duplicate.id
                }
            }
            _favoriteIds.value = favoritesRepository.favoriteIds()
            onReady(musicRepository.createDeleteIntentSender(duplicateIds.toList()))
        }
    }

    // ------------------------------------- advanced duplicates (R22)

    /**
     * Near-duplicate review groups (R22): normalized-title chains within
     * ±1 s plus byte twins; the best-quality keeper leads each group.
     */
    fun findDuplicatesAdvanced(): List<List<Song>> {
        val current = songs.value
        if (current.isEmpty()) return emptyList()
        val rows = current.map {
            SongAnalyzer.DupKey(
                id = it.id,
                title = it.title,
                artist = it.artist,
                durationMs = it.durationMs,
                sizeBytes = it.sizeBytes,
                bitrateKbps = it.bitrateKbps,
            )
        }
        val rowById = rows.associateBy { it.id }
        val songById = current.associateBy { it.id }
        return SongAnalyzer.groupDuplicateIds(rows).map { ids ->
            val keeperId = SongAnalyzer.pickKeeperId(
                ids.mapNotNull { rowById[it] },
            )
            listOfNotNull(songById[keeperId]) +
                ids.filter { it != keeperId }.mapNotNull { songById[it] }
        }
    }

    /**
     * Deletes every non-keeper of [groups] (keeper must lead each group):
     * repoints playlists/favorites first (#9), then asks the system to
     * delete the extra files.
     */
    fun removeDuplicateGroups(
        groups: List<List<Song>>,
        onReady: (android.content.IntentSender?) -> Unit,
    ) {
        viewModelScope.launch {
            val duplicateIds = mutableSetOf<Long>()
            groups.forEach { group ->
                val keeper = group.firstOrNull() ?: return@forEach
                group.drop(1).forEach { duplicate ->
                    playlistsRepository.repointToKeeper(keeper, duplicate)
                    val favoriteIds = _favoriteIds.value
                    if (duplicate.id in favoriteIds) {
                        if (keeper.id !in favoriteIds) {
                            favoritesRepository.toggle(keeper, true)
                        }
                        favoritesRepository.toggle(duplicate, false)
                    }
                    duplicateIds += duplicate.id
                }
            }
            _favoriteIds.value = favoritesRepository.favoriteIds()
            onReady(
                musicRepository.createDeleteIntentSender(
                    duplicateIds.toList(),
                ),
            )
        }
    }

    /** Genres from tags plus R20 recognition results (R22 browser). */
    suspend fun knownGenres(): List<String> {
        val fromTags = songs.value.flatMap { it.genres }
        val fromRecognition = container.analysisManager.recognizedGenres()
        return (fromTags + fromRecognition)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    /** Songs whose tags OR recognized metadata carry [genre] (R22). */
    suspend fun songsInGenre(genre: String): List<Song> {
        val current = songs.value
        val tagged = current.filter { song ->
            song.genres.any { it.equals(genre, ignoreCase = true) }
        }
        if (tagged.isNotEmpty()) return tagged
        val ids = container.analysisManager.idsWithGenre(genre).toSet()
        return current.filter { it.id in ids }
    }

    // ------------------------------------------------------- M3U files (#10)

    /** Writes a playlist to [uri] as extended M3U; reports songs written. */
    fun exportPlaylist(playlistId: Long, uri: android.net.Uri, onDone: (Int?) -> Unit) {
        viewModelScope.launch {
            val count = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val rows = playlistsRepository.songsIn(playlistId).first()
                    val text = buildString {
                        appendLine(com.djassemb00.alphamusic.data.util.M3u.HEADER)
                        rows.forEach { row ->
                            val location = if (row.mediaId.startsWith("live-")) {
                                row.contentUri
                            } else {
                                row.mediaId.toLongOrNull()
                                    ?.let { musicRepository.pathForId(it) }
                                    ?: return@forEach
                            }
                            appendLine(
                                com.djassemb00.alphamusic.data.util.M3u.renderLine(
                                    durationMs = row.durationMs,
                                    artist = row.artist,
                                    title = row.title,
                                    location = location,
                                ),
                            )
                        }
                    }
                    check(musicRepository.writeText(uri, text)) { "write failed" }
                    text.lineSequence().count { it.isNotBlank() && !it.startsWith("#") }
                }.getOrNull()
            }
            onDone(count)
        }
    }

    /**
     * Reads an M3U picked with SAF: http(s) lines become live entries and
     * local paths are resolved against MediaStore. Creates a playlist named
     * after the file. [onDone] gets (-1, 0) when the file is unusable.
     */
    fun importM3u(uri: android.net.Uri, onDone: (added: Int, skipped: Int) -> Unit) {
        viewModelScope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val text = musicRepository.readText(uri)
                val entries = text?.let {
                    com.djassemb00.alphamusic.data.util.M3u.parse(it)
                }
                if (entries.isNullOrEmpty()) {
                    return@withContext null
                }
                val name = musicRepository.displayName(uri)
                    ?.substringBeforeLast('.')
                    ?.takeIf { it.isNotBlank() }
                    ?: "M3U"
                val playlistId = playlistsRepository.create(name)
                var added = 0
                var skipped = 0
                entries.forEach { entry ->
                    // R48 — https only: cleartext http entries can never
                    // play (Android 9+ blocks them), so treat them as
                    // unresolvable and skip them.
                    val isUrl = entry.path.startsWith("https://")
                    val resolved = if (isUrl) {
                        playlistsRepository.addLiveSong(
                            playlistId,
                            LiveSong(
                                id = "m3u-${entry.path.hashCode()}",
                                title = entry.title ?: entry.path,
                                artist = entry.artist ?: "",
                                durationMs = entry.durationSec.coerceAtLeast(0) * 1000,
                                artworkUrl = null,
                                streamUrl = entry.path,
                            ),
                        )
                        true
                    } else {
                        val song = musicRepository.findByPath(entry.path)
                        if (song != null) {
                            playlistsRepository.addSong(playlistId, song)
                            true
                        } else {
                            false
                        }
                    }
                    if (resolved) added++ else skipped++
                }
                added to skipped
            }
            if (result == null) {
                onDone(-1, 0)
            } else {
                onDone(result.first, result.second)
            }
        }
    }

    // -------------------------------------------------- full backup (R29)

    /** Writes favorites + playlists to [uri] as JSON; reports (playlists, favorites). */
    fun exportBackup(uri: android.net.Uri, onDone: (playlists: Int, favorites: Int) -> Unit) {
        viewModelScope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val favs = favoritesRepository.favorites.first()
                    val lists = playlistsRepository.playlists.first()
                    val json = org.json.JSONObject().apply {
                        put("app", "AlphaMusic")
                        put("version", 1)
                        put("favorites", org.json.JSONArray().apply {
                            favs.forEach { f ->
                                put(org.json.JSONObject().apply {
                                    put("songId", f.songId)
                                    put("title", f.title)
                                    put("artist", f.artist)
                                    put("album", f.album)
                                    put("durationMs", f.durationMs)
                                    put("contentUri", f.contentUri)
                                })
                            }
                        })
                        put("playlists", org.json.JSONArray().apply {
                            lists.forEach { p ->
                                val rows = playlistsRepository.songsIn(p.id).first()
                                put(org.json.JSONObject().apply {
                                    put("name", p.name)
                                    put("songs", org.json.JSONArray().apply {
                                        rows.forEach { row ->
                                            put(org.json.JSONObject().apply {
                                                put("mediaId", row.mediaId)
                                                put("title", row.title)
                                                put("artist", row.artist)
                                                put("album", row.album)
                                                put("artworkUri", row.artworkUri ?: "")
                                                put("durationMs", row.durationMs)
                                                put("contentUri", row.contentUri)
                                            })
                                        }
                                    })
                                })
                            }
                        })
                    }
                    check(musicRepository.writeText(uri, json.toString(2))) { "write failed" }
                    lists.size to favs.size
                }.getOrNull()
            }
            if (result == null) {
                onDone(-1, 0)
            } else {
                onDone(result.first, result.second)
            }
        }
    }

    /**
     * Restores a JSON backup picked with SAF: playlists are matched by
     * name (merged), favorites by song id, live entries rebuilt from
     * their snapshot. Songs missing from the current library are counted
     * as skipped. [onDone] gets (-1, 0) for an unusable file.
     */
    fun importBackup(uri: android.net.Uri, onDone: (added: Int, skipped: Int) -> Unit) {
        viewModelScope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val text = musicRepository.readText(uri)
                    val root = text?.let { org.json.JSONObject(it) } ?: return@runCatching null
                    var added = 0
                    var skipped = 0
                    val libraryById = songs.value.associateBy { it.id }

                    val playlistsArr = root.optJSONArray("playlists")
                    if (playlistsArr != null) {
                        for (i in 0 until playlistsArr.length()) {
                            val p = playlistsArr.getJSONObject(i)
                            val name = p.optString("name").ifBlank { "Imported" }
                            val existing = playlistsRepository.playlists.first()
                                .firstOrNull { it.name == name }
                            val playlistId = existing?.id ?: playlistsRepository.create(name)
                            val songsArr = p.optJSONArray("songs") ?: continue
                            for (j in 0 until songsArr.length()) {
                                val s = songsArr.getJSONObject(j)
                                val mediaId = s.optString("mediaId")
                                if (mediaId.startsWith("live-")) {
                                    playlistsRepository.addLiveSong(
                                        playlistId,
                                        LiveSong(
                                            id = mediaId.removePrefix("live-"),
                                            title = s.optString("title"),
                                            artist = s.optString("artist"),
                                            durationMs = s.optLong("durationMs"),
                                            artworkUrl = s.optString("artworkUri")
                                                .takeIf { it.isNotBlank() },
                                            streamUrl = s.optString("contentUri"),
                                        ),
                                    )
                                    added++
                                } else {
                                    val song = mediaId.toLongOrNull()?.let { libraryById[it] }
                                    if (song != null) {
                                        playlistsRepository.addSong(playlistId, song)
                                        added++
                                    } else {
                                        skipped++
                                    }
                                }
                            }
                        }
                    }

                    val favsArr = root.optJSONArray("favorites")
                    if (favsArr != null) {
                        for (i in 0 until favsArr.length()) {
                            val songId = favsArr.getJSONObject(i).optLong("songId")
                            val song = songId.takeIf { it > 0L }?.let { libraryById[it] }
                            if (song != null) {
                                favoritesRepository.toggle(song, true)
                                added++
                            } else {
                                skipped++
                            }
                        }
                    }
                    added to skipped
                }.getOrNull()
            }
            if (result == null) {
                onDone(-1, 0)
            } else {
                onDone(result.first, result.second)
            }
        }
    }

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
