package com.djassemb00.alphamusic.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel
import kotlinx.coroutines.launch

/**
 * R41 — pick a shared playlist for a song (or create one inline).
 * Requires a signed-in session; otherwise shows a hint.
 */
@Composable
fun AddToSharedDialog(
    song: Song,
    library: LibraryViewModel,
    onDismiss: () -> Unit,
) {
    val repo = library.sharedPlaylistsRepository
    val session by library.accountRepository.session.collectAsState()
    val playlists by repo.playlists.collectAsState()
    var newName by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val signedIn = session != null

    LaunchedEffect(signedIn) {
        if (signedIn) repo.refresh()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.shared_add_to)) },
        text = {
            if (!signedIn) {
                Text(
                    text = stringResource(R.string.shared_signin_first),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            placeholder = { Text(stringResource(R.string.shared_name_hint)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            enabled = newName.isNotBlank(),
                            onClick = {
                                val name = newName.trim()
                                scope.launch {
                                    if (repo.create(name) != null) newName = ""
                                }
                            },
                        ) {
                            Text(stringResource(R.string.shared_create))
                        }
                    }
                    if (playlists.isEmpty()) {
                        Text(
                            text = stringResource(R.string.shared_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    playlists.forEach { playlist ->
                        TextButton(
                            onClick = {
                                scope.launch {
                                    repo.addSong(playlist.id, song)
                                    onDismiss()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = playlist.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
