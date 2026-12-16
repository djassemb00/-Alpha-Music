package com.djassemb00.alphamusic.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.analysis.RenameOutcome
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.data.tags.TagValues
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel
import kotlinx.coroutines.launch

/**
 * Full tag editor dialog (R25): title, artist, album, track, year and
 * genre for one local song. Saves through the MediaStore (with the
 * one-time write consent for foreign files) and reports the outcome.
 */
@Composable
fun TagEditorDialog(
    song: Song,
    library: LibraryViewModel,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var title by remember(song.id) { mutableStateOf(song.title) }
    var artist by remember(song.id) { mutableStateOf(song.artist) }
    var album by remember(song.id) { mutableStateOf(song.album) }
    var track by remember(song.id) { mutableStateOf(song.track.takeIf { it > 0 }?.toString() ?: "") }
    var year by remember(song.id) { mutableStateOf("") }
    var genre by remember(song.id) { mutableStateOf(song.genres.firstOrNull().orEmpty()) }

    // The year is not part of the Song model — load it once from MediaStore.
    LaunchedEffect(song.id) {
        year = library.readTags(song).year.takeIf { it > 0 }?.toString() ?: ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_tags)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.tag_field_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text(stringResource(R.string.tag_field_artist)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = album,
                    onValueChange = { album = it },
                    label = { Text(stringResource(R.string.tag_field_album)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = track,
                    onValueChange = { track = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.tag_field_track)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = year,
                    onValueChange = { year = it.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.tag_field_year)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = genre,
                    onValueChange = { genre = it },
                    label = { Text(stringResource(R.string.tag_field_genre)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launch {
                        val outcome = library.saveTags(
                            song,
                            TagValues(
                                title = title.ifBlank { song.title },
                                artist = artist.ifBlank { song.artist },
                                album = album.ifBlank { song.album },
                                track = track.toIntOrNull() ?: 0,
                                year = year.toIntOrNull() ?: 0,
                                genre = genre.trim(),
                            ),
                        )
                        Toast.makeText(
                            context,
                            context.getString(
                                if (outcome == RenameOutcome.OK) {
                                    R.string.tags_saved
                                } else {
                                    R.string.rename_restricted
                                },
                            ),
                            Toast.LENGTH_SHORT,
                        ).show()
                        onDismiss()
                    }
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
