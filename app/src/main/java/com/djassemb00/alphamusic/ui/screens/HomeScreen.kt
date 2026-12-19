package com.djassemb00.alphamusic.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WifiOff
import com.djassemb00.alphamusic.data.analysis.DaylistGenerator
import com.djassemb00.alphamusic.ui.components.CoachMark
import com.djassemb00.alphamusic.ui.components.CoachSide
import com.djassemb00.alphamusic.ui.components.DaylistCard
import com.djassemb00.alphamusic.ui.icons.AlphaIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.db.PlaylistWithCount
import com.djassemb00.alphamusic.data.model.LiveSong
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.data.model.toSong
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.Artwork
import com.djassemb00.alphamusic.ui.components.CarouselCard
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.ui.components.LiveCarousel
import com.djassemb00.alphamusic.ui.components.LiveSongRowWithMenu
import com.djassemb00.alphamusic.ui.components.SongRowWithMenu
import com.djassemb00.alphamusic.util.audioPermission
import com.djassemb00.alphamusic.util.filterOffline
import com.djassemb00.alphamusic.util.hasAudioPermission
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel
import java.time.LocalTime

/**
 * Home screen in the style of Spotify/VIVI: a time-based greeting, quick
 * shortcut tiles, horizontal carousels (recent, favorites, trending live)
 * and the full local song list with search and mood filters.
 *
 * @param onOpenTab switches the main tab, e.g. from a shortcut tile.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    library: LibraryViewModel,
    playback: PlaybackUiState,
    onOpenTab: (String) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenLiveArtist: (LiveSong) -> Unit,
    onOpenArtist: (name: String) -> Unit,
    onOpenAlbum: (name: String) -> Unit,
    onOpenTools: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(hasAudioPermission(context)) }
    var searchActive by remember { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var mood by rememberSaveable { mutableStateOf(Mood.ALL) }
    var sortMode by rememberSaveable { mutableStateOf(SortMode.DEFAULT) }

    // Duplicate songs dialog (#9).
    var duplicatesOpen by rememberSaveable { mutableStateOf(false) }
    var duplicateGroups by remember { mutableStateOf(emptyList<List<Song>>()) }

    // Multi-select deletion of local songs (long-press to enter).
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> hasPermission = granted }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            selectedIds = emptySet()
            selectionMode = false
        }
    }

    val songs by library.filteredSongs.collectAsState()
    val recents by library.recentSongs.collectAsState()
    val favorites by library.favorites.collectAsState()
    val live by library.live.collectAsState()
    val liveFavorites by library.liveFavorites.collectAsState()
    val searchLive by library.searchLive.collectAsState()
    val playlists by library.playlists.collectAsState()
    val query by library.query.collectAsState()
    val isOnline by library.isOnline.collectAsState()
    // Online-only search hits are dropped while offline (R17).
    val liveSearchResults = remember(searchLive.songs, isOnline) {
        filterOffline(searchLive.songs, isOnline) { true }
    }

    // Playlists whose name matches the current search query.
    val matchedPlaylists = remember(playlists, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            emptyList()
        } else {
            playlists.filter { it.name.contains(trimmed, ignoreCase = true) }
        }
    }

    // R70 — unified search also covers artists, albums, shared, podcasts, stations.
    val allSongs by library.songs.collectAsState()
    val stations by library.stations.collectAsState()
    val sharedPlaylists by library.sharedPlaylistsRepository.playlists.collectAsState()
    val podcastSubs by library.podcastRepository.subscriptions.collectAsState()
    val matchedArtists = remember(allSongs, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            emptyList()
        } else {
            allSongs.map { it.artist.trim() }.distinct()
                .filter { it.isNotBlank() && it.contains(trimmed, ignoreCase = true) }
                .sorted()
                .take(8)
        }
    }
    val matchedAlbums = remember(allSongs, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            emptyList()
        } else {
            allSongs.map { it.album.trim() }.distinct()
                .filter { it.isNotBlank() && it.contains(trimmed, ignoreCase = true) }
                .sorted()
                .take(8)
        }
    }
    val matchedShared = remember(sharedPlaylists, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) emptyList()
        else sharedPlaylists.filter { it.name.contains(trimmed, ignoreCase = true) }.take(6)
    }
    val matchedPodcasts = remember(podcastSubs, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) emptyList()
        else podcastSubs.filter { it.title.contains(trimmed, ignoreCase = true) }.take(6)
    }
    val matchedStations = remember(stations, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) emptyList()
        else stations.filter { it.name.contains(trimmed, ignoreCase = true) }.take(6)
    }

    val favoriteSongs = remember(favorites) { favorites.map { it.toSong() } }

    val displayed = remember(songs, mood, sortMode) {
        val filtered = if (mood == Mood.ALL) songs else songs.filter { moodBucket(it) == mood }
        when (sortMode) {
            SortMode.TITLE -> filtered.sortedBy { it.title.lowercase() }
            SortMode.ARTIST -> filtered.sortedBy { it.artist.lowercase() }
            SortMode.DURATION -> filtered.sortedBy { it.durationMs }
            SortMode.DATE_ADDED -> filtered.sortedByDescending { it.dateAdded }
            SortMode.ALBUM -> filtered.sortedWith(
                compareBy(
                    { it.album.lowercase() },
                    { it.track },
                    { it.title.lowercase() },
                ),
            )
            SortMode.TRACK -> filtered.sortedWith(
                compareBy({ it.track }, { it.title.lowercase() }),
            )
            SortMode.BITRATE -> filtered.sortedByDescending { it.bitrateKbps }
            SortMode.DEFAULT -> filtered
        }
    }

    val greeting = when (LocalTime.now().hour) {
        in 5..11 -> stringResource(R.string.home_greeting_morning)
        in 12..16 -> stringResource(R.string.home_greeting_afternoon)
        else -> stringResource(R.string.home_greeting_evening)
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            if (searchActive) {
                TopAppBar(
                    title = {
                        OutlinedTextField(
                            value = query,
                            onValueChange = {
                                library.onQueryChange(it)
                                library.onSearchLiveQuery(it)
                            },
                            placeholder = { Text(stringResource(R.string.search_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            library.onQueryChange("")
                            library.onSearchLiveQuery("")
                            searchActive = false
                        }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = greeting,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenTools) {
                            Icon(
                                imageVector = AlphaIcons.sparkle,
                                contentDescription = stringResource(
                                    R.string.tools_title,
                                ),
                            )
                        }
                        IconButton(
                            onClick = {
                                duplicateGroups = library.findDuplicates()
                                duplicatesOpen = true
                            },
                        ) {
                            Icon(
                                imageVector = AlphaIcons.duplicates,
                                contentDescription = stringResource(R.string.duplicates_title),
                            )
                        }
CoachMark(
    id = "coach_sort",
    text = stringResource(R.string.coach_sort),
    side = CoachSide.Bottom,
) {
                        IconButton(onClick = { sortMenuOpen = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = stringResource(R.string.sort),
                            )
                        }
}
                        DropdownMenu(
                            expanded = sortMenuOpen,
                            onDismissRequest = { sortMenuOpen = false },
                        ) {
                            SortMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(mode.labelRes)) },
                                    onClick = {
                                        sortMode = mode
                                        sortMenuOpen = false
                                    },
                                    trailingIcon = {
                                        if (mode == sortMode) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                                                CoachMark(
                            id = "coach_search",
                            text = stringResource(R.string.coach_search),
                            side = CoachSide.Bottom,
                        ) {
IconButton(onClick = { searchActive = true }) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search_hint))
                        }
                        }
                    },
                )
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (!hasPermission) {
                PermissionCard(
                    onGrant = { permissionLauncher.launch(audioPermission()) },
                    onRequestSettings = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        )
                        runCatching { context.startActivity(intent) }
                    },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    if (!isOnline) {
                        item(key = "offline-banner") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WifiOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.offline_banner),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    if (query.isBlank()) {
                        // -------------------------------------- shortcuts
                        item(key = "shortcuts") {
CoachMark(
    id = "coach_shortcuts",
    text = stringResource(R.string.coach_shortcuts),
    side = CoachSide.Bottom,
) {
                            ShortcutsGrid(onOpenTab = onOpenTab)
}
                        }

                        // -------------------------------------- favorites
                        if (favoriteSongs.isNotEmpty()) {
                            item(key = "fav-header") {
                                SectionTitle(stringResource(R.string.nav_favorites))
                            }
                            item(key = "fav-row") {
                                SongCarousel(
                                    songs = favoriteSongs,
                                    onClick = { song ->
                                        val index = favoriteSongs.indexOfFirst { it.id == song.id }
                                        library.playerController.playSongs(
                                            favoriteSongs,
                                            index.coerceAtLeast(0),
                                        )
                                    },
                                )
                            }
                        }

                        // ---------------------------------- live favorites
                        if (isOnline && liveFavorites.isNotEmpty()) {
                            item(key = "live-fav-header") {
                                SectionTitle(stringResource(R.string.live_favorites))
                            }
                            item(key = "live-fav-row") {
                                LiveCarousel(
                                    songs = liveFavorites,
                                    onClick = { song ->
                                        val index = liveFavorites.indexOfFirst { it.id == song.id }
                                        library.playerController.playLiveSongs(
                                            liveFavorites,
                                            index.coerceAtLeast(0),
                                        )
                                    },
                                )
                            }
                        }

                        // --------------------------------------- trending
                        if (isOnline && live.songs.isNotEmpty()) {
                            item(key = "trending-header") {
                                CarouselHeader(
                                    title = stringResource(R.string.section_trending),
                                    actionLabel = stringResource(R.string.see_all),
                                    onAction = { onOpenTab("streams") },
                                )
                            }
                            item(key = "trending-row") {
                                LiveCarousel(
                                    songs = live.songs,
                                    onClick = { song ->
                                        val index = live.songs.indexOfFirst { it.id == song.id }
                                        library.playerController.playLiveSongs(
                                            live.songs,
                                            index.coerceAtLeast(0),
                                        )
                                    },
                                )
                            }
                        }

                        // --------------------------------------- recents
                        if (recents.isNotEmpty()) {
                            item(key = "recent-header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SectionTitle(stringResource(R.string.section_recent))
                                    TextButton(onClick = onOpenHistory) {
                                        Text(stringResource(R.string.show_all))
                                    }
                                }
                            }
                            item(key = "recent-row") {
                                SongCarousel(
                                    songs = recents,
                                    onClick = { song ->
                                        val index = recents.indexOfFirst { it.id == song.id }
                                        library.playerController.playSongs(
                                            recents,
                                            index.coerceAtLeast(0),
                                        )
                                    },
                                )
                            }
                        }


                        // ----------------------------------------- chips
                        item(key = "chips") {
                            CoachMark(
                                id = "coach_mood",
                                text = stringResource(R.string.coach_mood),
                                side = CoachSide.Bottom,
                            ) {
                                MoodChipsRow(
                                    selected = mood,
                                    onSelect = { mood = it },
                                )
                            }
                        }
                        // R37 — local Daylist card (deterministic per slot).
                        item(key = "daylist") {
                            val favIds by library.favoriteIds.collectAsState()
                            val recentList by library.recentSongs.collectAsState()
                            val slot = remember {
                                DaylistGenerator.slotFor(System.currentTimeMillis())
                            }
                            val mix = remember(allSongs, favIds, recentList, slot) {
                                DaylistGenerator.build(allSongs, favIds, recentList, slot)
                            }
                            val labelRes = when (slot) {
                                0 -> R.string.daylist_morning
                                1 -> R.string.daylist_afternoon
                                2 -> R.string.daylist_evening
                                else -> R.string.daylist_night
                            }
CoachMark(
    id = "coach_daylist",
    text = stringResource(R.string.coach_daylist),
    side = CoachSide.Bottom,
) {
                            DaylistCard(
                                slotLabel = stringResource(labelRes),
                                trackCount = mix.size,
                                onPlay = {
                                    if (mix.isNotEmpty()) {
                                        library.playerController.playSongs(mix)
                                    }
                                },
                            )
}
                        }

                        item(key = "list-header") {
                            SectionTitle(stringResource(R.string.section_recommended))
                        }

                        // Full local list below the carousels.
                        if (displayed.isEmpty()) {
                            item(key = "empty") {
                                Box(Modifier.height(340.dp)) {
                                    if (mood == Mood.ALL) {
                                        EmptyState(
                                            title = stringResource(R.string.songs_empty_title),
                                            text = stringResource(R.string.songs_empty_text),
                                        )
                                    } else {
                                        EmptyState(
                                            title = stringResource(mood.labelRes),
                                            text = stringResource(R.string.no_mood_songs),
                                        )
                                    }
                                }
                            }
                        } else {
                        items(displayed, key = { it.id }) { song ->
                            SongRowWithMenu(
                                song = song,
                                library = library,
                                isCurrent = playback.mediaId == song.mediaId,
                                selectionMode = selectionMode,
                                selected = song.id in selectedIds,
                                onLongClick = {
                                    selectionMode = true
                                    selectedIds = selectedIds + song.id
                                },
                                onClick = {
                                    if (selectionMode) {
                                        selectedIds = if (song.id in selectedIds) {
                                            selectedIds - song.id
                                        } else {
                                            selectedIds + song.id
                                        }
                                        if (selectedIds.isEmpty()) selectionMode = false
                                    } else {
                                        val index = displayed.indexOfFirst { it.id == song.id }
                                        library.playerController.playSongs(
                                            displayed,
                                            index.coerceAtLeast(0),
                                        )
                                    }
                                },
                            )
                        }
                        }
                    } else {
                        // Unified search: this device + live catalog + playlists.
                        if (searchLive.loading && isOnline) {
                            item(key = "s-loading") {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }
                        if (displayed.isNotEmpty()) {
                            item(key = "s-local-header") {
                                SectionTitle(stringResource(R.string.search_section_local))
                            }
                            items(displayed, key = { "s-local-${it.id}" }) { song ->
                                SongRowWithMenu(
                                    song = song,
                                    library = library,
                                    isCurrent = playback.mediaId == song.mediaId,
                                    onClick = {
                                        val index = displayed.indexOfFirst { it.id == song.id }
                                        library.playerController.playSongs(displayed, index.coerceAtLeast(0))
                                    },
                                )
                            }
                        }
                        if (liveSearchResults.isNotEmpty()) {
                            item(key = "s-live-header") {
                                SectionTitle(stringResource(R.string.live_section))
                            }
                            items(liveSearchResults, key = { "s-live-${it.id}" }) { song ->
                                LiveSongRowWithMenu(
                                    song = song,
                                    library = library,
                                    isCurrent = playback.mediaId == song.mediaId,
                                    onClick = {
                                        val index = liveSearchResults.indexOfFirst {
                                            it.id == song.id
                                        }
                                        library.playerController.playLiveSongs(
                                            liveSearchResults,
                                            index.coerceAtLeast(0),
                                        )
                                    },
                                    showDuration = false,
                                    onOpenArtist = { onOpenLiveArtist(song) },
                                )
                            }
                        }
                        if (matchedPlaylists.isNotEmpty()) {
                            item(key = "s-playlists-header") {
                                SectionTitle(stringResource(R.string.nav_playlists))
                            }
                            items(matchedPlaylists, key = { "s-playlist-${it.id}" }) { playlist ->
                                PlaylistSearchRow(
                                    playlist = playlist,
                                    onClick = { onOpenPlaylist(playlist.id) },
                                )
                            }
                        }
                        if (matchedArtists.isNotEmpty()) {
                            item(key = "s-artists-header") {
                                SectionTitle(stringResource(R.string.nav_artists))
                            }
                            items(matchedArtists, key = { "s-artist-$it" }) { name ->
                                SearchLinkRow(name, Icons.Default.Person) { onOpenArtist(name) }
                            }
                        }
                        if (matchedAlbums.isNotEmpty()) {
                            item(key = "s-albums-header") {
                                SectionTitle(stringResource(R.string.nav_albums))
                            }
                            items(matchedAlbums, key = { "s-album-$it" }) { name ->
                                SearchLinkRow(name, Icons.Default.Album) { onOpenAlbum(name) }
                            }
                        }
                        if (matchedShared.isNotEmpty()) {
                            item(key = "s-shared-header") {
                                SectionTitle(stringResource(R.string.shared_section))
                            }
                            items(matchedShared, key = { "s-shared-${it.id}" }) { playlist ->
                                SearchLinkRow(playlist.name, Icons.Default.Group) {
                                    onOpenTab("shared_playlists")
                                }
                            }
                        }
                        if (matchedPodcasts.isNotEmpty()) {
                            item(key = "s-podcasts-header") {
                                SectionTitle(stringResource(R.string.podcast_section))
                            }
                            items(matchedPodcasts, key = { "s-podcast-${it.feedUrl}" }) { podcast ->
                                SearchLinkRow(podcast.title, Icons.Default.Podcasts) {
                                    onOpenTab("podcasts")
                                }
                            }
                        }
                        if (matchedStations.isNotEmpty()) {
                            item(key = "s-stations-header") {
                                SectionTitle(stringResource(R.string.world_stations))
                            }
                            items(matchedStations, key = { "s-station-${it.url}" }) { station ->
                                SearchLinkRow(station.name, Icons.Default.Radio) {
                                    library.playerController.playStream(
                                        com.djassemb00.alphamusic.data.model.Stream(
                                            id = station.url.hashCode().toLong(),
                                            name = station.name,
                                            url = station.url,
                                            isPreset = false,
                                        ),
                                    )
                                }
                            }
                        }
                        if (displayed.isEmpty() && searchLive.songs.isEmpty() &&
                            matchedPlaylists.isEmpty() && matchedArtists.isEmpty() &&
                            matchedAlbums.isEmpty() && matchedShared.isEmpty() &&
                            matchedPodcasts.isEmpty() && matchedStations.isEmpty() &&
                            !searchLive.loading
                        ) {
                            item(key = "s-empty") {
                                Box(Modifier.height(300.dp)) {
                                    EmptyState(
                                        title = stringResource(R.string.search_hint),
                                        text = stringResource(R.string.songs_empty_text),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Floating action bar while multi-select is active.
            if (selectionMode) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = {
                            selectionMode = false
                            selectedIds = emptySet()
                        }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.cancel),
                            )
                        }
                        Text(
                            text = stringResource(R.string.selected_count, selectedIds.size),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.width(16.dp))
                        IconButton(onClick = {
                            val sender = library.deleteLocalSongs(selectedIds.toList())
                            if (sender != null) {
                                deleteLauncher.launch(
                                    IntentSenderRequest.Builder(sender).build(),
                                )
                            } else {
                                selectedIds = emptySet()
                                selectionMode = false
                            }
                        }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = stringResource(R.string.delete),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    if (duplicatesOpen) {
        AlertDialog(
            onDismissRequest = { duplicatesOpen = false },
            title = { Text(stringResource(R.string.duplicates_title)) },
            text = {
                if (duplicateGroups.isEmpty()) {
                    Text(stringResource(R.string.duplicates_empty))
                } else {
                    val extraCopies = duplicateGroups.sumOf { it.size - 1 }
                    Column {
                        Text(
                            text = stringResource(
                                R.string.duplicates_summary,
                                duplicateGroups.size,
                                extraCopies,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(8.dp))
                        Column(
                            modifier = Modifier
                                .height(240.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            duplicateGroups.forEach { group ->
                                val song = group.first()
                                Text(
                                    text = "${song.title} — ${song.artist}  ×${group.size}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        duplicatesOpen = false
                        library.removeDuplicates { sender ->
                            if (sender != null) {
                                deleteLauncher.launch(
                                    IntentSenderRequest.Builder(sender).build(),
                                )
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.duplicates_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { duplicatesOpen = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun SearchLinkRow(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
