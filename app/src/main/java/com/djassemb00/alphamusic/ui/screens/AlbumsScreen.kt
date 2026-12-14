package com.djassemb00.alphamusic.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.Artwork
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.ui.components.SongRowWithMenu
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel

/** A group of local songs sharing one album. */
internal data class AlbumGroup(
    val name: String,
    val artistLabel: String,
    val artwork: Any?,
    val songs: List<Song>,
)

/**
 * Groups local songs by album (case-insensitive; blanks and MediaStore's
 * "<unknown>" are skipped), sorted alphabetically. Online songs carry no
 * album metadata, so they are not part of this grouping.
 */
internal fun albumGroups(local: List<Song>, unknownArtist: String): List<AlbumGroup> {
    val groups = LinkedHashMap<String, MutableList<Song>>()
    val names = HashMap<String, String>()
    local.forEach { song ->
        val raw = song.album.trim()
        if (raw.isEmpty() || raw.equals("<unknown>", ignoreCase = true)) return@forEach
        val key = raw.lowercase()
        groups.getOrPut(key) { mutableListOf() }.add(song)
        names.putIfAbsent(key, raw)
    }
    return groups.map { (key, songs) ->
        val artists = songs.map { it.artist.trim() }
            .filter { it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true) }
            .distinct()
        AlbumGroup(
            name = names.getValue(key),
            artistLabel = artists.joinToString(" · ").ifEmpty { unknownArtist },
            artwork = songs.firstOrNull()?.artworkUri,
            songs = songs,
        )
    }.sortedBy { it.name.lowercase() }
}

/** Albums list: local songs grouped by album. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumsScreen(
    library: LibraryViewModel,
    playback: PlaybackUiState,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val songs by library.songs.collectAsState()
    val unknownArtist = stringResource(R.string.unknown_artist)
    val groups = remember(songs, unknownArtist) { albumGroups(songs, unknownArtist) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_albums)) },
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
        if (groups.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.songs_empty_title),
                text = stringResource(R.string.songs_empty_text),
                modifier = Modifier.padding(padding),
            )
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(groups, key = { it.name.lowercase() }) { group ->
                    AlbumRow(
                        group = group,
                        onClick = { onOpenAlbum(group.name) },
                    )
                }
            }
        }
    }
}

/** One album inside the albums list. */
@Composable
private fun AlbumRow(
    group: AlbumGroup,
    onClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(artworkUri = group.artwork, size = 46)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = group.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = listOf(
                        group.artistLabel,
                        if (group.songs.size == 1) {
                            stringResource(R.string.songs_count_one)
                        } else {
                            stringResource(R.string.songs_count_many, group.songs.size)
                        },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A single album's page: cover header with play actions + its songs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumDetailScreen(
    library: LibraryViewModel,
    playback: PlaybackUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val albumName = library.selectedAlbum.orEmpty()
    val songs by library.songs.collectAsState()
    val unknownArtist = stringResource(R.string.unknown_artist)
    val group = remember(albumName, songs, unknownArtist) {
        albumGroups(songs, unknownArtist).firstOrNull {
            it.name.equals(albumName, ignoreCase = true)
        }
    }
    val albumSongs = group?.songs ?: emptyList()

    fun playAt(mediaId: String) {
        val index = albumSongs.indexOfFirst { it.mediaId == mediaId }
        library.playerController.playSongs(albumSongs, index.coerceAtLeast(0))
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(albumName.ifEmpty { stringResource(R.string.nav_albums) }) },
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
        if (group == null) {
            EmptyState(
                title = stringResource(R.string.songs_empty_title),
                text = stringResource(R.string.songs_empty_text),
                modifier = Modifier.padding(padding),
            )
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                item(key = "header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Artwork(artworkUri = group.artwork, size = 96)
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = group.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = listOf(
                                    group.artistLabel,
                                    if (group.songs.size == 1) {
                                        stringResource(R.string.songs_count_one)
                                    } else {
                                        stringResource(R.string.songs_count_many, group.songs.size)
                                    },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.size(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IconButton(
                                    onClick = { library.playerController.playSongs(albumSongs, 0) },
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = stringResource(R.string.play_all),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        library.playerController.playSongs(albumSongs, 0)
                                        library.playerController.toggleShuffle()
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Shuffle,
                                        contentDescription = stringResource(R.string.shuffle_play),
                                    )
                                }
                            }
                        }
                    }
                }
                items(albumSongs, key = { it.mediaId }) { song ->
                    SongRowWithMenu(
                        song = song,
                        library = library,
                        isCurrent = playback.mediaId == song.mediaId,
                        onClick = { playAt(song.mediaId) },
                    )
                }
            }
        }
    }
}
