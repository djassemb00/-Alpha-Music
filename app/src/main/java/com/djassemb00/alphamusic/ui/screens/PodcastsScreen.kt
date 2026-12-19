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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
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
import com.djassemb00.alphamusic.data.model.LiveSong
import com.djassemb00.alphamusic.data.repository.Podcast
import com.djassemb00.alphamusic.data.repository.PodcastEpisode
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.CoachMark
import com.djassemb00.alphamusic.ui.components.CoachSide
import com.djassemb00.alphamusic.ui.components.Artwork
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * R38 — podcasts: keyless iTunes discovery + RSS subscriptions + episode
 * playback through the existing online-stream pipeline.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodcastsScreen(
    library: LibraryViewModel,
    playback: PlaybackUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val repo = library.podcastRepository
    val subscriptions by repo.subscriptions.collectAsState()
    val episodeMap by repo.episodes.collectAsState()
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<Podcast>>(emptyList()) }
    var showResults by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Podcast?>(null) }
    var loadingFeed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    fun runSearch() {
        if (query.isBlank() || searching) return
        searching = true
        showResults = true
        scope.launch {
            results = repo.search(query)
            searching = false
        }
    }

    fun openFeed(podcast: Podcast) {
        selected = podcast
        loadingFeed = true
        scope.launch {
            repo.refresh(podcast.feedUrl)
            loadingFeed = false
        }
    }

    fun playEpisodes(eps: List<PodcastEpisode>, index: Int) {
        val songs = eps.map { ep ->
            LiveSong(
                id = "pod:${ep.audioUrl.hashCode()}",
                title = ep.title,
                artist = ep.podcastTitle,
                durationMs = ep.durationMs,
                artworkUrl = ep.artworkUrl,
                streamUrl = ep.audioUrl,
            )
        }
        library.playerController.playLiveSongs(songs, index)
    }

    fun feedSubtitle(p: Podcast): String = p.artist

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.podcast_section)) },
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
            )
        },
        modifier = modifier,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
CoachMark(
    id = "coach_podcast",
    text = stringResource(R.string.coach_podcast),
    side = CoachSide.Bottom,
) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.podcast_search_hint)) },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (query.isNotBlank()) {
                        IconButton(onClick = { runSearch() }) {
                            Icon(
                                imageVector = Icons.Default.Podcasts,
                                contentDescription = stringResource(R.string.podcast_section),
                            )
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
}

            val feed = selected
            when {
                feed != null -> {
                    val eps = episodeMap[feed.feedUrl].orEmpty()
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item(key = "feed-header") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                Artwork(artworkUri = feed.artworkUrl, size = 56)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 12.dp),
                                ) {
                                    Text(
                                        text = feed.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = feed.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        loadingFeed = true
                                        scope.launch {
                                            repo.refresh(feed.feedUrl)
                                            loadingFeed = false
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = stringResource(R.string.podcast_refresh),
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        repo.unsubscribe(feed.feedUrl)
                                        selected = null
                                    },
                                ) {
                                    Text(stringResource(R.string.podcast_unsubscribe))
                                }
                            }
                        }
                        if (loadingFeed) {
                            item(key = "loading") {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        if (eps.isEmpty() && !loadingFeed) {
                            item(key = "feed-empty") {
                                EmptyState(
                                    title = stringResource(R.string.podcast_no_results),
                                    text = stringResource(R.string.podcast_search_hint),
                                )
                            }
                        }
                        itemsIndexed(eps, key = { _, ep -> ep.audioUrl }) { index, ep ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { playEpisodes(eps, index) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ep.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = buildString {
                                        if (ep.publishedAt > 0) {
                                            append(dateFormat.format(Date(ep.publishedAt)))
                                        }
                                        if (ep.durationMs > 0) {
                                            if (isNotEmpty()) append(" · ")
                                            val totalSec = ep.durationMs / 1000
                                            val h = totalSec / 3600
                                            val m = (totalSec % 3600) / 60
                                            val s = totalSec % 60
                                            if (h > 0) {
                                                append(String.format(Locale.US, "%d:%02d:%02d", h, m, s))
                                            } else {
                                                append(String.format(Locale.US, "%d:%02d", m, s))
                                            }
                                        }
                                    }
                                    if (meta.isNotEmpty()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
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
                showResults || searching -> {
                    if (searching) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else if (results.isEmpty()) {
                        EmptyState(
                            title = stringResource(R.string.podcast_no_results),
                            text = stringResource(R.string.podcast_search_hint),
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(results, key = { it.feedUrl }) { p ->
                                PodcastRow(
                                    podcast = p,
                                    subscribed = subscriptions.any { it.feedUrl == p.feedUrl },
                                    onClick = { openFeed(p) },
                                    onToggleSubscribe = {
                                        if (repo.isSubscribed(p.feedUrl)) {
                                            repo.unsubscribe(p.feedUrl)
                                        } else {
                                            repo.subscribe(p)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                else -> {
                    if (subscriptions.isEmpty()) {
                        EmptyState(
                            title = stringResource(R.string.podcast_empty),
                            text = stringResource(R.string.podcast_search_hint),
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(subscriptions, key = { it.feedUrl }) { p ->
                                PodcastRow(
                                    podcast = p,
                                    subscribed = true,
                                    onClick = { openFeed(p) },
                                    onToggleSubscribe = { repo.unsubscribe(p.feedUrl) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PodcastRow(
    podcast: Podcast,
    subscribed: Boolean,
    onClick: () -> Unit,
    onToggleSubscribe: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Artwork(artworkUri = podcast.artworkUrl, size = 48)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = podcast.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = podcast.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(onClick = onToggleSubscribe) {
            Text(
                stringResource(
                    if (subscribed) R.string.podcast_unsubscribe
                    else R.string.podcast_subscribe,
                ),
            )
        }
    }
}
