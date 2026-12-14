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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.djassemb00.alphamusic.data.db.RecentPlayEntity
import com.djassemb00.alphamusic.data.model.isLive
import com.djassemb00.alphamusic.data.model.toLiveSong
import com.djassemb00.alphamusic.data.model.toSong
import com.djassemb00.alphamusic.playback.Playable
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.Artwork
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.util.formatTime
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel

/**
 * Full listening history: total listening time, the most-played songs and
 * the complete "recently played" list (local + online).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    library: LibraryViewModel,
    playback: PlaybackUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val history by library.recentHistory.collectAsState()
    val topPlayed by library.topPlayed.collectAsState()
    val totalMs by library.totalListeningMs.collectAsState()

    // Ordered playable queue mirroring the full history list.
    val playables = remember(history) {
        history.map { entity ->
            if (entity.isLive) {
                Playable.Online(entity.toLiveSong())
            } else {
                Playable.Local(entity.toSong())
            }
        }
    }

    fun playAt(mediaId: String) {
        val index = playables.indexOfFirst { it.mediaId == mediaId }
        library.playerController.playMixed(playables, index.coerceAtLeast(0))
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.history_title)) },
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
        if (history.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.history_empty_title),
                text = stringResource(R.string.history_empty_text),
                modifier = Modifier.padding(padding),
            )
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                // ------------------------------------------- stats
                item(key = "stats") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        StatCard(
                            label = stringResource(R.string.total_listening),
                            value = formatTime(totalMs),
                            modifier = Modifier.weight(1f),
                        )
                        StatCard(
                            label = stringResource(R.string.most_played),
                            value = topPlayed.firstOrNull()?.title ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // -------------------------------------- most played
                if (topPlayed.isNotEmpty()) {
                    item(key = "top-header") {
                        SectionHeader(stringResource(R.string.most_played))
                    }
                    items(topPlayed, key = { "top-${it.mediaId}" }) { entity ->
                        HistoryRow(
                            entity = entity,
                            subtitle = stringResource(R.string.plays_count, entity.playCount),
                            onClick = { playAt(entity.mediaId) },
                        )
                    }
                }

                // ------------------------------------ recently played
                item(key = "recent-header") {
                    SectionHeader(stringResource(R.string.section_recent))
                }
                items(history, key = { "hist-${it.mediaId}" }) { entity ->
                    HistoryRow(
                        entity = entity,
                        subtitle = formatTime(entity.durationMs),
                        onClick = { playAt(entity.mediaId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
    )
}

@Composable
private fun HistoryRow(
    entity: RecentPlayEntity,
    subtitle: String,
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
            Artwork(artworkUri = entity.artworkUri, size = 46)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = entity.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = listOf(entity.artist, subtitle)
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
