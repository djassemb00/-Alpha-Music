package com.djassemb00.alphamusic.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.db.PlaylistEntity
import com.djassemb00.alphamusic.data.model.toSong
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.ui.components.SongRowWithMenu
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlistId: Long,
    library: LibraryViewModel,
    playback: PlaybackUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var playlist by remember { mutableStateOf<PlaylistEntity?>(null) }
    val storedSongs by library.playlistSongs(playlistId)
        .collectAsState(initial = emptyList())

    LaunchedEffect(playlistId) {
        playlist = library.getPlaylist(playlistId)
    }

    val songs = remember(storedSongs) { storedSongs.map { it.toSong() } }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(playlist?.name ?: stringResource(R.string.nav_playlists)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.previous),
                        )
                    }
                },
                actions = {
                    if (songs.isNotEmpty()) {
                        IconButton(
                            onClick = { library.playerController.playSongs(songs, 0) },
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = stringResource(R.string.play_all),
                            )
                        }
                        FilledTonalIconButton(
                            onClick = {
                                library.playerController.playSongs(songs, 0)
                                library.playerController.toggleShuffle()
                            },
                            modifier = Modifier.padding(horizontal = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = stringResource(R.string.shuffle_play),
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                },
            )
        },
    ) { padding ->
        if (songs.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.playlist_empty_title),
                text = stringResource(R.string.playlist_empty_text),
                modifier = Modifier.padding(padding),
            )
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                items(songs, key = { it.id }) { song ->
                    SongRowWithMenu(
                        song = song,
                        library = library,
                        isCurrent = playback.mediaId == song.mediaId,
                        onClick = {
                            val index = songs.indexOfFirst { it.id == song.id }
                            library.playerController.playSongs(songs, index.coerceAtLeast(0))
                        },
                        onRemove = {
                            library.removeSongFromPlaylist(playlistId, song.id)
                        },
                    )
                }
            }
        }
    }
}
