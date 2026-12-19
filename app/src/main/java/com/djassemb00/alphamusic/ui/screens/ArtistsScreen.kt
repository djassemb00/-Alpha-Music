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
import androidx.compose.material.icons.filled.Album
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
import com.djassemb00.alphamusic.data.model.LiveSong
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.playback.Playable
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.Artwork
import com.djassemb00.alphamusic.ui.components.CoachMark
import com.djassemb00.alphamusic.ui.components.CoachSide
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.ui.components.LiveSongRowWithMenu
import com.djassemb00.alphamusic.ui.components.SongRowWithMenu
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel

/** A group of songs sharing one artist. */
internal data class ArtistGroup(val name: String, val songs: List<Playable>)

/** Artwork of any playable item, for rows and headers. */
internal fun Playable.artwork(): Any? = when (this) {
    is Playable.Local -> song.artworkUri
    is Playable.Online -> song.artworkUrl
}

/**
 * Groups local + online songs by artist (case-insensitive; blanks and
 * MediaStore's "<unknown>" are skipped), sorted alphabetically.
 */
internal fun artistGroups(
    local: List<Song>,
    live: List<LiveSong>,
    liveFavorites: List<LiveSong>,
): List<ArtistGroup> {
    val groups = LinkedHashMap<String, MutableList<Playable>>()
    val names = HashMap<String, String>()
    fun add(artist: String, item: Playable) {
        val raw = artist.trim()
        if (raw.isEmpty() || raw.equals("<unknown>", ignoreCase = true)) return
        val key = raw.lowercase()
        groups.getOrPut(key) { mutableListOf() }.add(item)
        names.putIfAbsent(key, raw)
    }
    local.forEach { add(it.artist, Playable.Local(it)) }
    (live + liveFavorites).distinctBy { it.id }.forEach { add(it.artist, Playable.Online(it)) }
    return groups.map { (key, songs) -> ArtistGroup(names.getValue(key), songs) }
        .sortedBy { it.name.lowercase() }
}

/** Artists list: local + online songs grouped by artist. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistsScreen(
    library: LibraryViewModel,
    playback: PlaybackUiState,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbums: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val songs by library.songs.collectAsState()
    val live by library.live.collectAsState()
    val liveFavorites by library.liveFavorites.collectAsState()
    val groups = remember(songs, live.songs, liveFavorites) {
        artistGroups(songs, live.songs, liveFavorites)
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_artists_albums)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.previous),
                        )
                    }
                },
                actions = {
                    CoachMark(
                        id = "coach_open_albums",
                        text = stringResource(R.string.coach_open_albums),
                        side = CoachSide.Bottom,
                    ) {
                    IconButton(onClick = onOpenAlbums) {
                        Icon(
                            imageVector = Icons.Default.Album,
                            contentDescription = stringResource(R.string.nav_albums),
                        )
                    }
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
                    ArtistRow(
                        group = group,
                        onClick = { onOpenArtist(group.name) },
                    )
                }
            }
        }
    }
}

/** One artist inside the artists list. */
@Composable
private fun ArtistRow(
    group: ArtistGroup,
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
            Artwork(artworkUri = group.songs.firstOrNull()?.artwork(), size = 46)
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
                    text = if (group.songs.size == 1) {
                        stringResource(R.string.songs_count_one)
                    } else {
                        stringResource(R.string.songs_count_many, group.songs.size)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A single artist's page: header with play actions + their songs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistDetailScreen(
    library: LibraryViewModel,
    playback: PlaybackUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val artistName = library.selectedArtist.orEmpty()
    val songs by library.songs.collectAsState()
    val live by library.live.collectAsState()
    val liveFavorites by library.liveFavorites.collectAsState()
    val group = remember(artistName, songs, live.songs, liveFavorites) {
        artistGroups(songs, live.songs, liveFavorites).firstOrNull {
            it.name.equals(artistName, ignoreCase = true)
        }
    }
    val playables = group?.songs ?: emptyList()

    fun playAt(mediaId: String) {
        val index = playables.indexOfFirst { it.mediaId == mediaId }
        library.playerController.playMixed(playables, index.coerceAtLeast(0))
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(artistName.ifEmpty { stringResource(R.string.nav_artists) })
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
                        Artwork(artworkUri = group.songs.firstOrNull()?.artwork(), size = 96)
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = group.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (group.songs.size == 1) {
                                    stringResource(R.string.songs_count_one)
                                } else {
                                    stringResource(R.string.songs_count_many, group.songs.size)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.size(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IconButton(
                                    onClick = { library.playerController.playMixed(playables, 0) },
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = stringResource(R.string.play_all),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        library.playerController.playMixed(playables, 0)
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
