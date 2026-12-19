package com.djassemb00.alphamusic.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.data.repository.SharedPlaylistsRepository.SharedPlaylist
import com.djassemb00.alphamusic.data.repository.SharedPlaylistsRepository.SharedSong
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.CoachMark
import com.djassemb00.alphamusic.ui.components.CoachSide
import com.djassemb00.alphamusic.ui.components.ConfirmDialog
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel
import kotlinx.coroutines.launch

/**
 * R41 — shared (collaborative) playlists: browse everything the signed-in
 * user can see, create new ones, open a list and play the tracks that
 * exist in this device's library (matched by title + artist).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedPlaylistsScreen(
    library: LibraryViewModel,
    playback: PlaybackUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val repo = library.sharedPlaylistsRepository
    val session by library.accountRepository.session.collectAsState()
    val playlists by repo.playlists.collectAsState()
    val songMap by repo.songs.collectAsState()
    val loading by repo.loading.collectAsState()
    val localSongs by library.songs.collectAsState()
    var selected by remember { mutableStateOf<SharedPlaylist?>(null) }
    var createOpen by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<SharedPlaylist?>(null) }
    val scope = rememberCoroutineScope()
    val signedIn = session != null

    LaunchedEffect(signedIn) {
        if (signedIn) repo.refresh()
    }
    LaunchedEffect(selected?.id) {
        selected?.let { repo.loadSongs(it.id) }
    }

    /** Plays the shared list, restricted to songs present locally. */
    fun playFrom(list: List<SharedSong>, startIndex: Int = 0) {
        val matched = list.mapNotNull { s ->
            localSongs.firstOrNull { local ->
                local.title.trim().equals(s.title.trim(), ignoreCase = true) &&
                    local.artist.trim().equals(s.artist.trim(), ignoreCase = true)
            }
        }
        if (matched.isNotEmpty()) {
            library.playerController.playSongs(
                matched,
                startIndex.coerceIn(0, matched.size - 1),
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.shared_section)) },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (selected != null) selected = null else onBack()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.previous),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { createOpen = true }) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.shared_create),
                        )
                    }
                },
            )
        },
        modifier = modifier,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            val current = selected
            when {
                current != null -> {
                    val sharedSongs = songMap[current.id].orEmpty()
                    val matched = remember(localSongs, sharedSongs) {
                        sharedSongs.mapNotNull { s ->
                            localSongs.firstOrNull { local ->
                                local.title.trim().equals(s.title.trim(), ignoreCase = true) &&
                                    local.artist.trim().equals(s.artist.trim(), ignoreCase = true)
                            }
                        }
                    }
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item(key = "header") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = current.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { playFrom(sharedSongs) },
                                    enabled = matched.isNotEmpty(),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = stringResource(R.string.play),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        if (loading) {
                            item(key = "loading") {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                        if (sharedSongs.isEmpty() && !loading) {
                            item(key = "empty") {
                                EmptyState(
                                    title = stringResource(R.string.shared_no_songs),
                                    text = stringResource(R.string.shared_add_hint),
                                )
                            }
                        }
                        itemsIndexed(
                            sharedSongs,
                            key = { i, s -> "$i-${s.title}" },
                        ) { _, song ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { playFrom(sharedSongs, songMap[current.id]!!.indexOf(song)) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = song.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
                !signedIn -> {
                    EmptyState(
                        title = stringResource(R.string.shared_section),
                        text = stringResource(R.string.shared_signin_first),
                    )
                }
                playlists.isEmpty() && !loading -> {
CoachMark(
    id = "coach_shared",
    text = stringResource(R.string.coach_shared),
    side = CoachSide.Bottom,
) {
                    EmptyState(
                        title = stringResource(R.string.shared_empty),
                        text = stringResource(R.string.shared_create),
                    )
}
                }
                else -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(playlists, key = { it.id }) { playlist ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selected = playlist }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (playlist.ownerId == session?.userId) {
                                    CoachMark(
                                        id = "coach_delete_shared",
                                        text = stringResource(R.string.coach_delete_shared),
                                        side = CoachSide.Start,
                                    ) {
                                    IconButton(onClick = { deleteTarget = playlist }) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.delete),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (createOpen) {
        val context = androidx.compose.ui.platform.LocalContext.current
        AlertDialog(
            onDismissRequest = { createOpen = false },
            title = { Text(stringResource(R.string.shared_create)) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text(stringResource(R.string.shared_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank() && signedIn,
                    onClick = {
                        val name = newName.trim()
                        scope.launch {
                            val created = repo.create(name)
                            if (created != null) {
                                selected = created
                                newName = ""
                                createOpen = false
                            } else {
                                val detail = com.djassemb00.alphamusic.data.remote.SupabaseClient
                                    .lastRestError?.take(240)
                                val msg = context.getString(R.string.shared_create_failed) +
                                    (detail?.let { ": $it" } ?: "")
                                android.widget.Toast
                                    .makeText(context, msg, android.widget.Toast.LENGTH_LONG)
                                    .show()
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.shared_create))
                }
            },
            dismissButton = {
                TextButton(onClick = { createOpen = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    deleteTarget?.let { playlist ->
        val context = androidx.compose.ui.platform.LocalContext.current
        ConfirmDialog(
            title = stringResource(R.string.delete_playlist),
            text = "${playlist.name}\n\n" + stringResource(R.string.delete_playlist_text),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                scope.launch {
                    if (repo.delete(playlist.id)) {
                        if (selected?.id == playlist.id) selected = null
                    } else {
                        val detail = com.djassemb00.alphamusic.data.remote.SupabaseClient
                            .lastRestError?.take(240)
                        val msg = context.getString(R.string.shared_delete_failed) +
                            (detail?.let { ": $it" } ?: "")
                        android.widget.Toast
                            .makeText(context, msg, android.widget.Toast.LENGTH_LONG)
                            .show()
                    }
                }
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}
