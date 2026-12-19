package com.djassemb00.alphamusic.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.model.Stream
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.CoachMark
import com.djassemb00.alphamusic.ui.components.CoachSide
import com.djassemb00.alphamusic.ui.components.ConfirmDialog
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.ui.icons.AlphaIcons
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel

/**
 * Radio stations page (R62): user-saved streams + world stations (R12),
 * split out of the live (streams) page. The top-bar action opens «المباشر».
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadioScreen(
    library: LibraryViewModel,
    playback: PlaybackUiState,
    onOpenLive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val streams by library.streams.collectAsState()
    val stations by library.stations.collectAsState()
    val stationsLoading by library.stationsLoading.collectAsState()
    val isOnline by library.isOnline.collectAsState()
    var stationQuery by remember { mutableStateOf("") }
    var addDialogOpen by remember { mutableStateOf(false) }
    var streamToDelete by remember { mutableStateOf<Stream?>(null) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_radio)) },
                actions = {
                    CoachMark(
                        id = "coach_open_live",
                        text = stringResource(R.string.coach_open_live),
                        side = CoachSide.Bottom,
                    ) {
                    IconButton(onClick = onOpenLive) {
                        Icon(
                            imageVector = AlphaIcons.streams,
                            contentDescription = stringResource(R.string.nav_streams),
                        )
                    }
                    }
                },
            )
        },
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
            // ------------------------------------------- my saved streams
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
