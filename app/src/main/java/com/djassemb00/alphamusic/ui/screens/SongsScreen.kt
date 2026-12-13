package com.djassemb00.alphamusic.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.Artwork
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.ui.components.SongRowWithMenu
import com.djassemb00.alphamusic.util.audioPermission
import com.djassemb00.alphamusic.util.hasAudioPermission
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel

/** Mood filter chips shown above the songs list. */
private enum class Mood(@StringRes val labelRes: Int) {
    ALL(R.string.filter_all),
    LIGHT(R.string.filter_light),
    ENERGETIC(R.string.filter_energetic),
    CALM(R.string.filter_calm),
}

// Genre keywords (MediaStore genre names are usually English, sometimes Arabic).
private val CALM_KEYS = listOf(
    "classical", "ambient", "soundtrack", "lounge", "jazz", "instrumental",
    "new age", "chill", "relax", "sleep", "piano", "كلاسيك", "هادئ", "أكواستيك",
)
private val ENERGETIC_KEYS = listOf(
    "rock", "metal", "electronic", "dance", "techno", "house", "hip hop",
    "hip-hop", "rap", "punk", "edm", "drum", "heavy", "روك", "إلكتروني", "حماسي",
)
private val LIGHT_KEYS = listOf(
    "pop", "folk", "country", "indie", "acoustic", "soul", "funk", "reggae",
    "latin", "world", "خفيف", "بوب", "شعبي",
)

/**
 * Assigns a song to exactly one mood bucket: genre tags when available,
 * otherwise a duration-based partition so the chips always return results.
 */
private fun moodBucket(song: Song): Mood {
    val genres = song.genres.joinToString(" ").lowercase()
    if (genres.isNotBlank()) {
        if (CALM_KEYS.any { genres.contains(it) }) return Mood.CALM
        if (ENERGETIC_KEYS.any { genres.contains(it) }) return Mood.ENERGETIC
        if (LIGHT_KEYS.any { genres.contains(it) }) return Mood.LIGHT
    }
    return when {
        song.durationMs <= 210_000L -> Mood.LIGHT      // up to 3:30
        song.durationMs >= 300_000L -> Mood.ENERGETIC  // 5:00 and longer
        else -> Mood.CALM
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongsScreen(
    library: LibraryViewModel,
    playback: PlaybackUiState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(hasAudioPermission(context)) }
    var searchActive by remember { mutableStateOf(false) }
    var mood by rememberSaveable { mutableStateOf(Mood.ALL) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> hasPermission = granted }

    val songs by library.filteredSongs.collectAsState()
    val recents by library.recentSongs.collectAsState()
    val query by library.query.collectAsState()

    val displayed = remember(songs, mood) {
        if (mood == Mood.ALL) songs else songs.filter { moodBucket(it) == mood }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            if (searchActive) {
                TopAppBar(
                    title = {
                        OutlinedTextField(
                            value = query,
                            onValueChange = library::onQueryChange,
                            placeholder = { Text(stringResource(R.string.search_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            library.onQueryChange("")
                            searchActive = false
                        }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(R.string.nav_songs)) },
                    actions = {
                        IconButton(onClick = { searchActive = true }) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search_hint))
                        }
                    },
                )
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (!hasPermission) {
                PermissionCard(
                    onGrant = { permissionLauncher.launch(audioPermission()) },
                    onRequestSettings = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        )
                        runCatching { context.startActivity(intent) }
                    },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    if (query.isBlank()) {
                        item(key = "chips") {
                            MoodChipsRow(
                                selected = mood,
                                onSelect = { mood = it },
                            )
                        }
                        if (recents.isNotEmpty()) {
                            item(key = "recent-header") {
                                SectionTitle(stringResource(R.string.section_recent))
                            }
                            item(key = "recent-row") {
                                RecentRow(
                                    songs = recents,
                                    onClick = { song ->
                                        val index = recents.indexOfFirst { it.id == song.id }
                                        library.playerController.playSongs(
                                            recents,
                                            index.coerceAtLeast(0),
                                        )
                                    },
                                )
                            }
                        }
                        item(key = "list-header") {
                            SectionTitle(stringResource(R.string.section_recommended))
                        }
                    }

                    if (displayed.isEmpty()) {
                        item(key = "empty") {
                            Box(Modifier.height(340.dp)) {
                                when {
                                    query.isNotBlank() -> EmptyState(
                                        title = stringResource(R.string.search_hint),
                                        text = stringResource(R.string.songs_empty_text),
                                    )

                                    mood == Mood.ALL -> EmptyState(
                                        title = stringResource(R.string.songs_empty_title),
                                        text = stringResource(R.string.songs_empty_text),
                                    )

                                    else -> EmptyState(
                                        title = stringResource(mood.labelRes),
                                        text = stringResource(R.string.no_mood_songs),
                                    )
                                }
                            }
                        }
                    } else {
                        items(displayed, key = { it.id }) { song ->
                            SongRowWithMenu(
                                song = song,
                                library = library,
                                isCurrent = playback.mediaId == song.mediaId,
                                onClick = {
                                    val index = displayed.indexOfFirst { it.id == song.id }
                                    library.playerController.playSongs(displayed, index.coerceAtLeast(0))
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoodChipsRow(
    selected: Mood,
    onSelect: (Mood) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Mood.entries.forEach { mood ->
            FilterChip(
                selected = mood == selected,
                onClick = { onSelect(mood) },
                label = { Text(stringResource(mood.labelRes)) },
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
    )
}

@Composable
private fun RecentRow(
    songs: List<Song>,
    onClick: (Song) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(songs, key = { it.id }) { song ->
            Column(
                modifier = Modifier
                    .width(120.dp)
                    .clickable { onClick(song) },
            ) {
                Artwork(artworkUri = song.artworkUri, size = 120)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = song.title.ifBlank { "—" },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = song.artist.ifBlank { "—" },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(
    onGrant: () -> Unit,
    onRequestSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
        ) {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(20.dp).size(48.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.permission_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.permission_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onGrant) {
                Text(stringResource(R.string.grant_permission))
            }
        }
        Spacer(Modifier.height(12.dp))
        // Fallback when the permission dialog can no longer be shown.
        TextButton(onClick = onRequestSettings) {
            Text(stringResource(R.string.open_settings))
        }
    }
}
