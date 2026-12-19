package com.djassemb00.alphamusic.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.djassemb00.alphamusic.data.model.LiveSong
import com.djassemb00.alphamusic.playback.DownloadState
import com.djassemb00.alphamusic.util.formatTime
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel

/**
 * Row for an online (live) song with a favorite toggle and a "more" menu
 * (artist page, add to playlist, optionally remove from the current playlist).
 */
@Composable
fun LiveSongRowWithMenu(
    song: LiveSong,
    library: LibraryViewModel,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDuration: Boolean = true,
    onRemove: (() -> Unit)? = null,
    onOpenArtist: (() -> Unit)? = null,
    playCountLabel: String? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var addToPlaylistOpen by remember { mutableStateOf(false) }

    val liveFavorites by library.liveFavorites.collectAsState()
    val playlists by library.playlists.collectAsState()
    val downloadStates by library.downloadStates.collectAsState()
    val downloadState = downloadStates[song.streamUrl]
    val isFavorite = liveFavorites.any { it.id == song.id }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (isCurrent) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(artworkUri = song.artworkUrl, size = 46)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    color = if (isCurrent) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (playCountLabel != null) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = playCountLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (showDuration && song.durationMs > 0) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatTime(song.durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (downloadState) {
                DownloadState.Queued,
                is DownloadState.Downloading,
                -> {
                    Spacer(Modifier.width(8.dp))
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                    )
                }
                DownloadState.Done -> {
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = stringResource(R.string.download_done),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
                DownloadState.Failed -> {
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = stringResource(R.string.download_failed),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(14.dp),
                    )
                }
                null -> Unit
            }
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = { library.toggleLiveFavorite(song) }) {
                Icon(
                    imageVector = if (isFavorite) {
                        Icons.Default.Favorite
                    } else {
                        Icons.Default.FavoriteBorder
                    },
                    contentDescription = stringResource(
                        if (isFavorite) {
                            R.string.remove_from_favorites
                        } else {
                            R.string.add_to_favorites
                        },
                    ),
                    tint = if (isFavorite) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp),
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.more_actions),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (onOpenArtist != null && song.artistId != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.artist_page)) },
                            leadingIcon = {
                                Icon(Icons.Default.Person, contentDescription = null)
                            },
                            onClick = {
                                menuOpen = false
                                onOpenArtist()
                            },
                        )
                    }
                    when {
                        !song.isDownloadable -> Unit
                        downloadState == null -> {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.download_song)) },
                                leadingIcon = {
                                    Icon(Icons.Default.Download, contentDescription = null)
                                },
                                onClick = {
                                    menuOpen = false
                                    library.downloadLiveSong(song)
                                },
                            )
                        }
                        downloadState is DownloadState.Queued ||
                            downloadState is DownloadState.Downloading -> {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.download_cancel)) },
                                leadingIcon = {
                                    Icon(Icons.Default.Download, contentDescription = null)
                                },
                                onClick = {
                                    menuOpen = false
                                    library.cancelDownload(song.streamUrl)
                                },
                            )
                        }
                        downloadState is DownloadState.Failed -> {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.download_retry)) },
                                leadingIcon = {
                                    Icon(Icons.Default.Download, contentDescription = null)
                                },
                                onClick = {
                                    menuOpen = false
                                    library.downloadLiveSong(song)
                                },
                            )
                        }
                        else -> Unit
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.add_to_playlist)) },
                        leadingIcon = {
                            Icon(Icons.Default.PlaylistAdd, contentDescription = null)
                        },
                        onClick = {
                            menuOpen = false
                            addToPlaylistOpen = true
                        },
                    )
                    if (onRemove != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete)) },
                            leadingIcon = {
                                Icon(Icons.Default.Delete, contentDescription = null)
                            },
                            onClick = {
                                menuOpen = false
                                onRemove()
                            },
                        )
                    }
                }
            }
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = stringResource(R.string.play),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }

    if (addToPlaylistOpen) {
        AddToPlaylistDialog(
            playlists = playlists,
            onDismiss = { addToPlaylistOpen = false },
            onCreatePlaylist = { name -> library.createPlaylist(name) },
            onAddToPlaylist = { playlistId -> library.addLiveSongToPlaylist(playlistId, song) },
        )
    }
}
