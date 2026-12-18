package com.djassemb00.alphamusic.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.db.PlaylistEntity
import com.djassemb00.alphamusic.data.model.isLive
import com.djassemb00.alphamusic.data.model.toLiveSong
import com.djassemb00.alphamusic.data.model.toSong
import com.djassemb00.alphamusic.playback.DownloadState
import com.djassemb00.alphamusic.playback.Playable
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.CoachMark
import com.djassemb00.alphamusic.ui.components.CoachSide
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.ui.components.LiveSongRowWithMenu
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

    // Offline bulk download state for this playlist's online songs (R15).
    val downloadStates by library.downloadStates.collectAsState()
    val liveSongs = remember(storedSongs) {
        storedSongs.filter { it.isLive }
            .map { it.toLiveSong() }
            .filter { it.isDownloadable }
    }
    val playlistUrls = remember(liveSongs) { liveSongs.map { it.streamUrl } }
    val activeDownloadCount = playlistUrls.count { url ->
        val state = downloadStates[url]
        state is DownloadState.Queued || state is DownloadState.Downloading
    }
    val downloadProgress = remember(downloadStates, playlistUrls) {
        if (playlistUrls.isEmpty()) {
            0f
        } else {
            playlistUrls.map { url ->
                when (val state = downloadStates[url]) {
                    DownloadState.Done -> 1f
                    is DownloadState.Downloading ->
                        state.percent.coerceAtLeast(0) / 100f
                    else -> 0f
                }
            }.average().toFloat()
        }
    }

    LaunchedEffect(playlistId) {
        playlist = library.getPlaylist(playlistId)
    }

    // Unified queue: local files and online songs keep their stored order.
    val playables = remember(storedSongs) {
        storedSongs.map { entity ->
            if (entity.isLive) {
                Playable.Online(entity.toLiveSong())
            } else {
                Playable.Local(entity.toSong())
            }
        }
    }

    fun playAt(mediaId: String) {
        val index = playables.indexOfFirst { it.mediaId == mediaId }
        library.playerController.playMixed(playables, index.coerceAtLeast(0))
    }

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
                    if (playables.isNotEmpty()) {
                        IconButton(
                            onClick = { library.playerController.playMixed(playables, 0) },
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = stringResource(R.string.play_all),
                            )
                        }
CoachMark(
    id = "coach_shuffle",
    text = stringResource(R.string.coach_shuffle),
    side = CoachSide.Bottom,
) {
                        FilledTonalIconButton(
                            onClick = {
                                library.playerController.playMixed(playables, 0)
                                library.playerController.toggleShuffle()
                            },
                            modifier = Modifier.padding(horizontal = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = stringResource(R.string.shuffle_play),
                            )
                        }
}
                        if (liveSongs.isNotEmpty()) {
                            CoachMark(
                                id = "coach_download",
                                text = stringResource(R.string.coach_download),
                                side = CoachSide.Bottom,
                            ) {
                                IconButton(
                                    onClick = { library.downloadSongsForOffline(liveSongs) },
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = stringResource(
                                            R.string.offline_download_playlist,
                                        ),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                },
            )
        },
        bottomBar = {
            if (activeDownloadCount > 0) {
                LinearProgressIndicator(
                    progress = { downloadProgress },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) { padding ->
        if (playables.isEmpty()) {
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
                items(storedSongs, key = { it.mediaId }) { entity ->
                    if (entity.isLive) {
                        LiveSongRowWithMenu(
                            song = entity.toLiveSong(),
                            library = library,
                            isCurrent = playback.mediaId == entity.mediaId,
                            onClick = { playAt(entity.mediaId) },
                            onRemove = {
                                library.removeSongFromPlaylist(playlistId, entity.mediaId)
                            },
                        )
                    } else {
                        SongRowWithMenu(
                            song = entity.toSong(),
                            library = library,
                            isCurrent = playback.mediaId == entity.mediaId,
                            onClick = { playAt(entity.mediaId) },
                            onRemove = {
                                library.removeSongFromPlaylist(playlistId, entity.mediaId)
                            },
                        )
                    }
                }
            }
        }
    }
}
