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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.model.toSong
import com.djassemb00.alphamusic.playback.Playable
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.ui.components.LiveSongRowWithMenu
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
    val liveFavorites by library.liveFavorites.collectAsState()

    // Local favorites (Room) and online favorites (SharedPreferences) are
    // one list: live songs get the same treatment as local ones, played as
    // a single mixed queue like the artist and history screens do.
    val playables = remember(favorites, liveFavorites) {
        buildList {
            favorites.forEach { add(Playable.Local(it.toSong())) }
            liveFavorites.forEach { add(Playable.Online(it)) }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_favorites)) }) },
    ) { padding ->
        if (playables.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.favorites_empty_title),
                text = stringResource(R.string.favorites_empty_text),
                modifier = Modifier.padding(padding),
            )
        } else {
            fun playAt(mediaId: String) {
                val index = playables.indexOfFirst { it.mediaId == mediaId }
                library.playerController.playMixed(playables, index.coerceAtLeast(0))
            }
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(playables, key = { it.mediaId }) { playable ->
                    when (playable) {
                        is Playable.Local -> SongRowWithMenu(
                            song = playable.song,
                            library = library,
                            isCurrent = playback.mediaId == playable.mediaId,
                            onClick = { playAt(playable.mediaId) },
                        )

                        is Playable.Online -> LiveSongRowWithMenu(
                            song = playable.song,
                            library = library,
                            isCurrent = playback.mediaId == playable.mediaId,
                            onClick = { playAt(playable.mediaId) },
                        )
                    }
                }
            }
        }
    }
}
