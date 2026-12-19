package com.djassemb00.alphamusic.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.playback.OfflineManager
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.CoachMark
import com.djassemb00.alphamusic.ui.components.CoachSide
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.ui.components.SongRowWithMenu
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel

/**
 * Everything the app downloaded for offline playback (R16): resolves the
 * recorded MediaStore ids to full local songs, shows count + storage
 * used, and offers play all / shuffle / delete all.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineScreen(
    library: LibraryViewModel,
    playback: PlaybackUiState,
    modifier: Modifier = Modifier,
) {
    val downloads by library.appDownloads.collectAsState(initial = emptyList())
    val allSongs by library.songs.collectAsState()
    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) {
        // MediaStore refresh re-emits library.songs on its own.
    }

    // Downloaded files, resolved to full local songs (artwork, duration).
    val songs = remember(downloads, allSongs) {
        val ids = downloads.map { it.mediaStoreId }.toSet()
        allSongs.filter { it.id in ids }
    }
    val totalBytes = remember(downloads) { downloads.sumOf { it.sizeBytes } }

    // Drop vanished files and surface damaged ones (R18).
    var corruptCount by remember { mutableStateOf(0) }
    LaunchedEffect(downloads) {
        if (downloads.isNotEmpty()) {
            corruptCount = library.sweepIntegrity()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_downloads)) }) },
    ) { padding ->
        if (downloads.isEmpty()) {
CoachMark(
    id = "coach_offline",
    text = stringResource(R.string.coach_offline),
    side = CoachSide.Bottom,
) {
            EmptyState(
                title = stringResource(R.string.offline_empty_title),
                text = stringResource(R.string.offline_empty_text),
                modifier = Modifier.padding(padding),
            )
}
        } else {
            Column(
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.offline_count, songs.size),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(
                                R.string.offline_total_size,
                                OfflineManager.formatSize(totalBytes),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = {
                            if (songs.isNotEmpty()) {
                                library.playerController.playSongs(songs, 0)
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.play_all),
                        )
                    }
                    FilledTonalIconButton(
                        onClick = {
                            if (songs.isNotEmpty()) {
                                library.playerController.playSongs(
                                    songs,
                                    songs.indices.random(),
                                )
                                if (!library.playerController.state.value.shuffleEnabled) {
                                    library.playerController.toggleShuffle()
                                }
                            }
                        },
                        modifier = Modifier.padding(horizontal = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = stringResource(R.string.shuffle_play),
                        )
                    }
                    IconButton(
                        onClick = {
                            val ids = downloads.map { it.mediaStoreId }
                            library.deleteAppDownloads(ids)?.let { sender ->
                                deleteLauncher.launch(
                                    IntentSenderRequest.Builder(sender).build(),
                                )
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.delete_all),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (corruptCount > 0) {
                    Text(
                        text = stringResource(R.string.offline_corrupt_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(songs, key = { it.id }) { song ->
                        SongRowWithMenu(
                            song = song,
                            library = library,
                            isCurrent = playback.mediaId == song.mediaId,
                            onClick = {
                                val index = songs.indexOfFirst { it.id == song.id }
                                library.playerController.playSongs(
                                    songs,
                                    index.coerceAtLeast(0),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}
