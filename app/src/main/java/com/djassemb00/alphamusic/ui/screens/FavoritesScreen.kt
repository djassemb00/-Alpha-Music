package com.djassemb00.alphamusic.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.model.toSong
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.ui.components.SongRowWithMenu
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    library: LibraryViewModel,
    playback: PlaybackUiState,
    modifier: Modifier = Modifier,
) {
    val favorites by library.favorites.collectAsState()

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_favorites)) }) },
    ) { padding ->
        if (favorites.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.favorites_empty_title),
                text = stringResource(R.string.favorites_empty_text),
                modifier = Modifier.padding(padding),
            )
        } else {
            val songs = favorites.map { it.toSong() }
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(vertical = 4.dp),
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
                    )
                }
            }
        }
    }
}
