package com.djassemb00.alphamusic.ui.components

import com.djassemb00.alphamusic.ui.components.CoachMark
import com.djassemb00.alphamusic.ui.components.CoachSide
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel

/**
 * [SongRow] with a favorite toggle and a "more" menu (seed radio, add to
 * playlist, edit tags, share, optionally remove from the current playlist).
 */
@Composable
fun SongRowWithMenu(
    song: Song,
    library: LibraryViewModel,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onRemove: (() -> Unit)? = null,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var addToPlaylistOpen by remember { mutableStateOf(false) }
    var tagEditorOpen by remember { mutableStateOf(false) }
    var shareToSharedOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val favoriteIds by library.favoriteIds.collectAsState()
    val playlists by library.playlists.collectAsState()
    val isFavorite = song.id in favoriteIds

    SongRow(
        song = song,
        isCurrent = isCurrent,
        onClick = onClick,
        modifier = modifier,
        subtitle = subtitle,
        onLongClick = onLongClick,
        trailing = if (selectionMode) {
            {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onClick() },
                )
            }
        } else {
            {
            Box {
CoachMark(
    id = "coach_fav",
    text = stringResource(R.string.coach_fav),
    side = CoachSide.Bottom,
) {
                IconButton(onClick = { library.toggleFavorite(song) }) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = stringResource(
                            if (isFavorite) R.string.remove_from_favorites else R.string.add_to_favorites,
                        ),
                        tint = if (isFavorite) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
}
            }
            Box {
CoachMark(
    id = "coach_song_menu",
    text = stringResource(R.string.coach_song_menu),
    side = CoachSide.Bottom,
) {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.more_actions),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
}
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.play_radio)) },
                        leadingIcon = {
                            Icon(Icons.Default.Radio, contentDescription = null)
                        },
                        onClick = {
                            menuOpen = false
                            library.startSeedRadio(song)
                        },
                    )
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
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit_tags)) },
                        leadingIcon = {
                            Icon(Icons.Default.Edit, contentDescription = null)
                        },
                        onClick = {
                            menuOpen = false
                            tagEditorOpen = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.share_song)) },
                        leadingIcon = {
                            Icon(Icons.Default.Share, contentDescription = null)
                        },
                        onClick = {
                            menuOpen = false
                            val artist = song.artist.takeIf {
                                it.isNotBlank() && it != "<unknown>"
                            }
                            val text = if (artist != null) {
                                "${song.title} — $artist"
                            } else {
                                song.title
                            }
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(
                                Intent.createChooser(
                                    send,
                                    context.getString(R.string.share_song),
                                ),
                            )
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.shared_add_to)) },
                        leadingIcon = {
                            Icon(Icons.Default.Group, contentDescription = null)
                        },
                        onClick = {
                            menuOpen = false
                            shareToSharedOpen = true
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
            }
        },
    )

    if (addToPlaylistOpen) {
        AddToPlaylistDialog(
            playlists = playlists,
            onDismiss = { addToPlaylistOpen = false },
            onCreatePlaylist = { name -> library.createPlaylist(name) },
            onAddToPlaylist = { playlistId -> library.addSongToPlaylist(playlistId, song) },
        )
    }

    if (tagEditorOpen) {
        TagEditorDialog(
            song = song,
            library = library,
            onDismiss = { tagEditorOpen = false },
        )
    }

    if (shareToSharedOpen) {
        AddToSharedDialog(
            song = song,
            library = library,
            onDismiss = { shareToSharedOpen = false },
        )
    }
}
