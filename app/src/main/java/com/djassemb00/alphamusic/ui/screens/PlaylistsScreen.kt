package com.djassemb00.alphamusic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.djassemb00.alphamusic.data.db.PlaylistWithCount
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.CoachMark
import com.djassemb00.alphamusic.ui.components.CoachSide
import com.djassemb00.alphamusic.ui.components.Artwork
import com.djassemb00.alphamusic.ui.components.ConfirmDialog
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    library: LibraryViewModel,
    playback: PlaybackUiState,
    onOpenPlaylist: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playlists by library.playlists.collectAsState()
    // Two-pane layout on tablets (#28): grid on the left, detail on the right.
    val twoPane = LocalConfiguration.current.screenWidthDp >= 840
    var selectedPlaylistId by remember { mutableStateOf(-1L) }
    var createDialogOpen by remember { mutableStateOf(false) }
    var playlistToDelete by remember { mutableStateOf<PlaylistWithCount?>(null) }
    var sharedView by remember { mutableStateOf(false) }

    // M3U import / export (#10).
    val context = androidx.compose.ui.platform.LocalContext.current
    var exportingPlaylist by remember { mutableStateOf<PlaylistWithCount?>(null) }

    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            library.importM3u(uri) { added, skipped ->
                val message = if (added < 0) {
                    context.getString(R.string.m3u_import_failed)
                } else {
                    context.getString(R.string.m3u_import_result, added, skipped)
                }
                android.widget.Toast.makeText(
                    context,
                    message,
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("audio/x-mpegurl"),
    ) { uri ->
        val playlist = exportingPlaylist
        if (uri != null && playlist != null) {
            library.exportPlaylist(playlist.id, uri) { count ->
                val message = if (count == null) {
                    context.getString(R.string.m3u_export_failed)
                } else {
                    context.getString(R.string.m3u_export_done, count)
                }
                android.widget.Toast.makeText(
                    context,
                    message,
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
        exportingPlaylist = null
    }

    if (sharedView) {
        SharedPlaylistsScreen(
            library = library,
            playback = playback,
            onBack = { sharedView = false },
            modifier = modifier,
        )
        return
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_playlists)) },
                actions = {
                    IconButton(onClick = { sharedView = true }) {
                        Icon(
                            imageVector = Icons.Default.Group,
                            contentDescription = stringResource(R.string.shared_section),
                        )
                    }
                    CoachMark(
                        id = "coach_m3u",
                        text = stringResource(R.string.coach_m3u),
                        side = CoachSide.Bottom,
                    ) {
                        IconButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                            Icon(
                                imageVector = Icons.Default.FileOpen,
                                contentDescription = stringResource(R.string.import_m3u),
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
CoachMark(
    id = "coach_create",
    text = stringResource(R.string.coach_create),
    side = CoachSide.Bottom,
) {
            FloatingActionButton(onClick = { createDialogOpen = true }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.new_playlist))
            }
}
        },
    ) { padding ->
        val gridPane: @Composable (Modifier) -> Unit = { paneModifier ->
            if (playlists.isEmpty()) {
                Column(paneModifier) {
                    EmptyState(
                        title = stringResource(R.string.playlists_empty_title),
                        text = stringResource(R.string.playlists_empty_text),
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(130.dp),
                    modifier = paneModifier,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(playlists, key = { it.id }) { playlist ->
                        PlaylistTile(
                            playlist = playlist,
                            library = library,
                            onClick = {
                                if (twoPane) {
                                    selectedPlaylistId = playlist.id
                                } else {
                                    onOpenPlaylist(playlist.id)
                                }
                            },
                            onDelete = { playlistToDelete = playlist },
                            onExport = {
                                exportingPlaylist = playlist
                                exportLauncher.launch("${playlist.name}.m3u")
                            },
                        )
                    }
                }
            }
        }
        if (twoPane) {
            Row(Modifier.padding(padding).fillMaxSize()) {
                gridPane(Modifier.weight(0.45f).fillMaxSize())
                Box(Modifier.weight(1f).fillMaxSize()) {
                    if (selectedPlaylistId > 0) {
                        PlaylistDetailScreen(
                            playlistId = selectedPlaylistId,
                            library = library,
                            playback = playback,
                            onBack = { selectedPlaylistId = -1 },
                        )
                    } else {
                        EmptyState(
                            title = stringResource(R.string.nav_playlists),
                            text = stringResource(R.string.select_playlist_hint),
                        )
                    }
                }
            }
        } else {
            gridPane(Modifier.padding(padding).fillMaxSize())
        }
    }

    if (createDialogOpen) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { createDialogOpen = false },
            title = { Text(stringResource(R.string.new_playlist)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.playlist_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        library.createPlaylist(name)
                        createDialogOpen = false
                    },
                    enabled = name.isNotBlank(),
                ) {
                    Text(stringResource(R.string.create))
                }
            },
            dismissButton = {
                TextButton(onClick = { createDialogOpen = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    playlistToDelete?.let { playlist ->
        ConfirmDialog(
            title = stringResource(R.string.delete_playlist),
            text = "${playlist.name}\n\n${stringResource(R.string.delete_playlist_text)}",
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                library.deletePlaylist(playlist.id)
                playlistToDelete = null
            },
            onDismiss = { playlistToDelete = null },
        )
    }
}

@Composable
private fun PlaylistTile(
    playlist: PlaylistWithCount,
    library: LibraryViewModel,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit,
) {
    // Cover = artwork of the playlist's first song (when it has one).
    var artworkUri by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(playlist.id) {
        artworkUri = library.playlistFirstArtwork(playlist.id)
    }
    // Scaled for the pane width on large screens (#28), capped so tiles fit.
    val artSize = (((LocalConfiguration.current.screenWidthDp - 44) / 2) - 24)
        .coerceAtMost(150)

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(artSize.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                if (artworkUri != null) {
                    Artwork(artworkUri = artworkUri, size = artSize)
                } else {
                    Icon(
                        imageVector = Icons.Default.QueueMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp),
                    )
                }
CoachMark(
    id = "coach_m3u",
    text = stringResource(R.string.coach_m3u),
    side = CoachSide.Bottom,
) {
                IconButton(
                    onClick = onExport,
                    modifier = Modifier.align(Alignment.TopStart).padding(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringResource(R.string.export_m3u),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
}
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.align(Alignment.TopEnd).padding(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.size(10.dp))
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (playlist.songCount == 1) {
                    stringResource(R.string.songs_count_one)
                } else {
                    stringResource(R.string.songs_count_many, playlist.songCount)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
