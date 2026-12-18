package com.djassemb00.alphamusic.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.model.LiveSong
import com.djassemb00.alphamusic.data.model.Stream
import com.djassemb00.alphamusic.data.repository.RadioStation
import com.djassemb00.alphamusic.data.repository.StreamsRepository
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.CoachMark
import com.djassemb00.alphamusic.ui.components.CoachSide
import com.djassemb00.alphamusic.ui.components.Artwork
import com.djassemb00.alphamusic.ui.components.ConfirmDialog
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.ui.components.LiveCarousel
import com.djassemb00.alphamusic.ui.components.LiveSongRowWithMenu
import com.djassemb00.alphamusic.util.formatPlayCount
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel
import java.net.URI

/**
 * The live (streams) page, redesigned as a layered feed:
 * search card → personal + discovery carousels → full result rows →
 * radio → world stations. All controls of the previous layout are kept.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamsScreen(
    library: LibraryViewModel,
    playback: PlaybackUiState,
    onOpenLiveArtist: (LiveSong) -> Unit,
    modifier: Modifier = Modifier,
) {
    val streams by library.streams.collectAsState()
    val live by library.live.collectAsState()
    val liveFavorites by library.liveFavorites.collectAsState()
    val recentLive by library.recentLive.collectAsState()
    val liveSource by library.liveSource.collectAsState()
    val stations by library.stations.collectAsState()
    val stationsLoading by library.stationsLoading.collectAsState()
    val isOnline by library.isOnline.collectAsState()
    var stationQuery by remember { mutableStateOf("") }

    // Top played worldwide, derived from the trending payload (#13).
    val globalTop = remember(live.songs, live.query) {
        if (live.query.isNotBlank()) {
            emptyList()
        } else {
            live.songs
                .filter { it.playCount > 0 }
                .sortedByDescending { it.playCount }
                .take(10)
        }
    }
    val browsing = live.query.isBlank()
    var addDialogOpen by remember { mutableStateOf(false) }
    var streamToDelete by remember { mutableStateOf<Stream?>(null) }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_streams)) }) },
        floatingActionButton = {
CoachMark(
    id = "coach_add_stream",
    text = stringResource(R.string.coach_add_stream),
    side = CoachSide.Bottom,
) {
            FloatingActionButton(onClick = { addDialogOpen = true }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_stream))
            }
}
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(bottom = 88.dp),
        ) {
            // ------------------------------------------- offline notice (R17)
            if (!isOnline) {
                item(key = "offline-notice") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.WifiOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.offline_streams_empty),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }

            // ------------------------------------------- unified search card
            if (isOnline) {
                item(key = "search-card") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
CoachMark(
    id = "coach_live_search",
    text = stringResource(R.string.coach_live_search),
    side = CoachSide.Bottom,
) {
                            OutlinedTextField(
                                value = live.query,
                                onValueChange = library::onLiveQueryChange,
                                placeholder = { Text(stringResource(R.string.live_search_hint)) },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null)
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
}
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 8.dp),
                            ) {
                                FilterChip(
                                    selected = liveSource == LibraryViewModel.LiveSource.AUDIUS,
                                    onClick = {
                                        library.setLiveSource(LibraryViewModel.LiveSource.AUDIUS)
                                    },
                                    label = { Text(stringResource(R.string.audius_source)) },
                                )
                                FilterChip(
                                    selected = liveSource == LibraryViewModel.LiveSource.ARCHIVE,
                                    onClick = {
                                        library.setLiveSource(LibraryViewModel.LiveSource.ARCHIVE)
                                    },
                                    label = { Text(stringResource(R.string.archive_source)) },
                                )
                            }
                        }
                    }
                }
            }
            if (live.loading) {
                item(key = "live-loading") {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            if (live.error) {
                item(key = "live-error") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.live_error),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { library.refreshLive() }) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                }
            }
            if (!live.loading && !live.error && live.songs.isEmpty() && live.query.isNotBlank()) {
                item(key = "live-empty") {
                    Text(
                        text = stringResource(R.string.live_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }

            // ------------------------------------- personal favorites carousel
            if (isOnline && browsing && liveFavorites.isNotEmpty()) {
                item(key = "live-fav-header") {
                    SectionHeader(stringResource(R.string.live_favorites))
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

            // -------------------------------------- worldwide top carousel
            if (globalTop.isNotEmpty()) {
                item(key = "global-top-header") {
                    SectionHeader(stringResource(R.string.global_top_played))
                }
                item(key = "global-top-row") {
                    LiveCarousel(
                        songs = globalTop,
                        onClick = { song ->
                            val index = globalTop.indexOfFirst { it.id == song.id }
                            library.playerController.playLiveSongs(
                                globalTop,
                                index.coerceAtLeast(0),
                            )
                        },
                    )
                }
            }

            // ------------------------------------------- main live results
            item(key = "live-header") {
                LiveSectionHeader(
                    showActions = live.songs.isNotEmpty(),
                    onPlayAll = {
                        library.playerController.playLiveSongs(live.songs, 0)
                    },
                    onShuffleAll = {
                        library.playerController.playLiveSongs(live.songs, 0, shuffle = true)
                    },
                )
            }
            items(live.songs, key = { "live-${it.id}" }) { song ->
                LiveSongRowWithMenu(
                    song = song,
                    library = library,
                    isCurrent = playback.mediaId == song.mediaId,
                    onClick = {
                        val index = live.songs.indexOfFirst { it.id == song.id }
                        library.playerController.playLiveSongs(
                            live.songs,
                            index.coerceAtLeast(0),
                        )
                    },
                    onOpenArtist = { onOpenLiveArtist(song) },
                    playCountLabel = if (browsing) formatPlayCount(song.playCount) else null,
                )
            }

            // ------------------------------------- recently played carousel
            if (browsing && recentLive.isNotEmpty()) {
                item(key = "recent-live-header") {
                    SectionHeader(stringResource(R.string.recent_live))
                }
                item(key = "recent-live-row") {
                    LiveCarousel(
                        songs = recentLive,
                        onClick = { song ->
                            val index = recentLive.indexOfFirst { it.id == song.id }
                            library.playerController.playLiveSongs(
                                recentLive,
                                index.coerceAtLeast(0),
                            )
                        },
                    )
                }
            }

            // --------------------------------------------------- radio
            item(key = "radio-header") {
                SectionHeader(stringResource(R.string.radio_section))
            }
            if (streams.isEmpty()) {
                item(key = "radio-empty") {
                    EmptyState(
                        title = stringResource(R.string.streams_empty_title),
                        text = stringResource(R.string.streams_empty_text),
                        modifier = Modifier.height(260.dp),
                    )
                }
            } else {
                items(streams, key = { "stream-${it.id}" }) { stream ->
                    StreamRow(
                        stream = stream,
                        isPlaying = playback.mediaId == "stream-${stream.id}" && playback.isPlaying,
                        onPlay = { library.playerController.playStream(stream) },
                        onDelete = { streamToDelete = stream },
                    )
                }
            }

            // -------------------------------------- world stations (R12)
            item(key = "stations-header") {
                SectionHeader(stringResource(R.string.world_stations))
            }
            if (isOnline) {
                item(key = "stations-search") {
                    OutlinedTextField(
                        value = stationQuery,
                        onValueChange = {
                            stationQuery = it
                            library.onStationQueryChange(it)
                        },
                        placeholder = { Text(stringResource(R.string.station_search_hint)) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
            if (stationsLoading) {
                item(key = "stations-loading") {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            if (stationQuery.isNotBlank() && !stationsLoading && stations.isEmpty()) {
                item(key = "stations-empty") {
                    Text(
                        text = stringResource(R.string.stations_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            items(stations, key = { "st-${it.url}" }) { station ->
                StationRow(
                    station = station,
                    onPlay = {
                        library.playerController.playStream(
                            Stream(
                                id = station.url.hashCode().toLong(),
                                name = station.name,
                                url = station.url,
                                isPreset = false,
                            ),
                        )
                    },
                    onAdd = { library.addStream(station.name, station.url) },
                )
            }
        }
    }

    if (addDialogOpen) {
        AddStreamDialog(
            onDismiss = { addDialogOpen = false },
            onSave = { name, url ->
                library.addStream(name, url)
                addDialogOpen = false
            },
        )
    }

    streamToDelete?.let { stream ->
        ConfirmDialog(
            title = stringResource(R.string.delete_stream),
            text = stream.url,
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                library.deleteStream(stream)
                streamToDelete = null
            },
            onDismiss = { streamToDelete = null },
        )
    }
}

@Composable
private fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
    )
}

/** Section header with play-all / shuffle-all actions for live songs. */
@Composable
private fun LiveSectionHeader(
    showActions: Boolean,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.live_section),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (showActions) {
            IconButton(onClick = onShuffleAll) {
                Icon(
                    imageVector = Icons.Default.Shuffle,
                    contentDescription = stringResource(R.string.shuffle),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(onClick = onPlayAll) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.play),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun StreamRow(
    stream: Stream,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (isPlaying) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
            ) {
                Icon(
                    imageVector = Icons.Default.Radio,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(10.dp).size(24.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stream.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (isPlaying) {
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LiveTv,
                                    contentDescription = null,
                                    modifier = Modifier.size(10.dp),
                                    tint = MaterialTheme.colorScheme.onSecondary,
                                )
                                Text(
                                    text = stringResource(R.string.live),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondary,
                                )
                            }
                        }
                    }
                }
                Text(
                    text = hostOf(stream.url),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (stream.isPreset) {
                    Text(
                        text = stringResource(R.string.preset_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            IconButton(onClick = onPlay) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.play),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            if (!stream.isPreset) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AddStreamDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, url: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_stream)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.stream_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        showError = false
                    },
                    label = { Text(stringResource(R.string.stream_url)) },
                    singleLine = true,
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(stringResource(R.string.invalid_url)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (StreamsRepository.isValidUrl(url)) {
                        onSave(
                            name.ifBlank { hostOf(url) },
                            url.trim(),
                        )
                    } else {
                        showError = true
                    }
                },
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** One world-station result: name, meta info, save + play actions (R12). */
@Composable
private fun StationRow(
    station: RadioStation,
    onPlay: () -> Unit,
    onAdd: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
            ) {
                Icon(
                    imageVector = Icons.Default.Radio,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(8.dp).size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val meta = listOf(
                    station.country,
                    if (station.bitrate > 0) "${station.bitrate} kbps" else "",
                    station.tags,
                ).filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onAdd) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.station_add),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onPlay) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.play),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private fun hostOf(url: String): String = runCatching { URI(url.trim()).host ?: url }.getOrDefault(url)
