package com.djassemb00.alphamusic.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.Artwork
import com.djassemb00.alphamusic.ui.components.LiveSongRowWithMenu
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel

/**
 * Audius artist page: every public track by one artist, loaded straight
 * from the catalog (`/users/{id}/tracks`) with play-all and shuffle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveArtistScreen(
    library: LibraryViewModel,
    playback: PlaybackUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by library.liveArtistState.collectAsState()
    val artistName = library.selectedLiveArtistName.orEmpty()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = artistName.ifEmpty { stringResource(R.string.artist_page) },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.previous),
                        )
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.loading -> LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(padding)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            state.error -> Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(R.string.live_error),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = library::retryLiveArtist) {
                    Text(stringResource(R.string.retry))
                }
            }

            state.songs.isEmpty() -> Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(R.string.songs_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.songs_empty_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                item(key = "header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Artwork(artworkUri = state.songs.firstOrNull()?.artworkUrl, size = 84)
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = artistName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (state.songs.size == 1) {
                                    stringResource(R.string.songs_count_one)
                                } else {
                                    stringResource(R.string.songs_count_many, state.songs.size)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { library.playerController.playLiveSongs(state.songs, 0) },
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = stringResource(R.string.play_all),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        FilledTonalIconButton(
                            onClick = {
                                library.playerController.playLiveSongs(
                                    state.songs,
                                    0,
                                    shuffle = true,
                                )
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = stringResource(R.string.shuffle),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                itemsIndexed(state.songs, key = { _, song -> "la-${song.id}" }) { index, song ->
                    LiveSongRowWithMenu(
                        song = song,
                        library = library,
                        isCurrent = playback.mediaId == song.mediaId,
                        onClick = {
                            library.playerController.playLiveSongs(state.songs, index)
                        },
                    )
                }
            }
        }
    }
}
