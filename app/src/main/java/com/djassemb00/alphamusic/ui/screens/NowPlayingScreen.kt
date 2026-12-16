package com.djassemb00.alphamusic.ui.screens

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.repository.Lyrics
import com.djassemb00.alphamusic.playback.DownloadState
import com.djassemb00.alphamusic.playback.QueueEntry
import com.djassemb00.alphamusic.ui.components.Artwork
import com.djassemb00.alphamusic.ui.components.ArtworkBackdrop
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.ui.components.EqualizerDialog
import com.djassemb00.alphamusic.util.formatTime
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel
import com.djassemb00.alphamusic.viewmodel.PlayerViewModel
import kotlin.math.roundToInt

/**
 * Full-screen player with an immersive, artwork-driven design:
 * a vertical color gradient backdrop, a large shadowed artwork that
 * breathes while playing (swipe to skip, double-tap to favorite),
 * a title row with an animated heart, a styled seek bar with live
 * time preview, transport controls with active-state pills, and an
 * "up next" card.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun NowPlayingScreen(
    player: PlayerViewModel,
    library: LibraryViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val playback by player.playback.collectAsState()
    val sleepRemainingMs by player.sleepRemainingMs.collectAsState()
    val dynamicColor by player.dynamicColor.collectAsState()
    val songs by library.songs.collectAsState()
    val favoriteIds by library.favoriteIds.collectAsState()
    val liveFavorites by library.liveFavorites.collectAsState()
    val lyrics by player.lyrics.collectAsState()
    val lyricsLoading by player.lyricsLoading.collectAsState()
    val lyricsNotFound by player.lyricsNotFound.collectAsState()

    // Fetch lyrics whenever the current song changes.
    LaunchedEffect(playback.mediaId, playback.title) {
        player.loadLyrics(
            mediaId = playback.mediaId,
            title = playback.title,
            artist = playback.artist,
            durationMs = playback.durationMs,
        )
    }

    var sleepDialogOpen by remember { mutableStateOf(false) }
    var eqDialogOpen by remember { mutableStateOf(false) }
    var queueOpen by remember { mutableStateOf(false) }
    var speedMenuOpen by remember { mutableStateOf(false) }
    var queueEntries by remember { mutableStateOf<List<QueueEntry>>(emptyList()) }
    var seekPosition by remember { mutableStateOf<Float?>(null) }
    val showRemainingTime by player.showRemainingTime.collectAsState()
    var lyricsExpanded by remember { mutableStateOf(false) }

    // Backdrop tinted with the color extracted from the album artwork.
    val bgTarget = dynamicColor?.let { accent ->
        blend(MaterialTheme.colorScheme.background, accent, if (isSystemInDarkTheme()) 0.30f else 0.12f)
    } ?: MaterialTheme.colorScheme.background
    val containerColor by animateColorAsState(bgTarget, label = "playerBackdrop")

    // Subtle "breathing" motion on the artwork while playing.
    val breathScale by rememberInfiniteTransition(label = "artwork").animateFloat(
        initialValue = 1f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breath",
    )

    val currentSong = songs.firstOrNull { it.mediaId == playback.mediaId }
    // Online songs live outside the local library — resolve them from the
    // last live queue so the heart works for them too.
    val currentLiveSong = if (playback.mediaId?.startsWith("live-") == true) {
        player.controller.liveQueue.firstOrNull { it.mediaId == playback.mediaId }
    } else {
        null
    }
    val liveFavoriteIds = remember(liveFavorites) { liveFavorites.mapTo(HashSet()) { it.id } }
    val isFavorite = (currentSong != null && currentSong.id in favoriteIds) ||
        (currentLiveSong != null && currentLiveSong.id in liveFavoriteIds)
    val toggleFavorite: () -> Unit = {
        when {
            currentSong != null -> library.toggleFavorite(currentSong)
            currentLiveSong != null -> library.toggleLiveFavorite(currentLiveSong)
        }
    }
    val durationMs = playback.durationMs
    val progress = seekPosition ?: if (durationMs > 0) {
        (playback.positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }

    // Queue facts for the position label and the "up next" card.
    val queueSnapshot = remember(playback.mediaId, playback.queueSize) {
        player.controller.queueSnapshot()
    }
    val currentIndex = queueSnapshot.indexOfFirst { it.isCurrent }
    val upNext = if (currentIndex in 0 until queueSnapshot.size - 1) {
        queueSnapshot[currentIndex + 1]
    } else {
        null
    }

    // One gentle pulse of the heart whenever a song becomes a favorite.
    val heartPulse = remember { Animatable(1f) }
    LaunchedEffect(isFavorite) {
        if (isFavorite) {
            heartPulse.snapTo(1.35f)
            heartPulse.animateTo(1f, tween(280))
        }
    }

    // Artwork sized to the screen: big, but always fully visible.
    val artworkSize = (LocalConfiguration.current.screenWidthDp - 64).coerceIn(220, 360)

    // Shared-element link with the mini player (cinematic expansion).
    val artworkSharedModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                state = rememberSharedContentState("artwork-${playback.mediaId}"),
                animatedVisibilityScope = animatedVisibilityScope,
            )
        }
    } else {
        Modifier
    }

    Scaffold(
        modifier = modifier,
        containerColor = containerColor,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.now_playing)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.previous),
                        )
                    }
                },
                actions = {
                    val downloadStates by library.downloadStates.collectAsState()
                    val downloadUrl = playback.streamUrl
                    if (downloadUrl != null) {
                        val downloadState = downloadStates[downloadUrl]
                        if (downloadState is DownloadState.Queued ||
                            downloadState is DownloadState.Downloading
                        ) {
                            IconButton(onClick = { library.cancelDownload(downloadUrl) }) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                )
                            }
                        } else if (downloadState is DownloadState.Done) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = stringResource(R.string.download_done),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 14.dp),
                            )
                        } else {
                            IconButton(onClick = {
                                library.downloadSong(
                                    url = downloadUrl,
                                    title = playback.title.orEmpty(),
                                    artist = playback.artist.orEmpty(),
                                )
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = stringResource(R.string.download_song),
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { speedMenuOpen = true }) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = stringResource(R.string.playback_speed),
                                tint = if (playback.playbackSpeed == 1f) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                        DropdownMenu(
                            expanded = speedMenuOpen,
                            onDismissRequest = { speedMenuOpen = false },
                        ) {
                            listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (speed % 1f == 0f) {
                                                "${speed.toInt()}×"
                                            } else {
                                                "${speed}×"
                                            },
                                        )
                                    },
                                    onClick = {
                                        player.controller.setPlaybackSpeed(speed)
                                        speedMenuOpen = false
                                    },
                                    trailingIcon = {
                                        if (playback.playbackSpeed == speed) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                    com.djassemb00.alphamusic.ui.components.CastRouteButton()

                    IconButton(
                        onClick = {
                            queueEntries = player.controller.queueSnapshot()
                            queueOpen = true
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Default.QueueMusic,
                            contentDescription = stringResource(R.string.queue_title),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // Immersive backdrop: blurred artwork (API 31+) tinted by the
            // animated color; where the blur is unavailable (older devices
            // or no artwork) the plain gradient shows through unchanged.
            Box(modifier = Modifier.fillMaxSize()) {
                ArtworkBackdrop(artworkUri = playback.artworkUri)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    containerColor.copy(alpha = 0.55f),
                                    MaterialTheme.colorScheme.background,
                                ),
                            ),
                        ),
                )
            }

            if (!playback.hasMedia) {
                EmptyState(
                    title = stringResource(R.string.nothing_playing),
                    text = stringResource(R.string.nothing_playing_text),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.size(12.dp))

                    // Large shadowed artwork: swipe to skip, double-tap to like.
                    Box(
                        modifier = Modifier
                            .size(artworkSize.dp)
                            .shadow(18.dp, RoundedCornerShape(percent = 20)),
                    ) {
                        Artwork(
                            artworkUri = playback.artworkUri,
                            size = artworkSize,
                            modifier = artworkSharedModifier
                                .graphicsLayer {
                                    scaleX = breathScale
                                    scaleY = breathScale
                                }
                                .pointerInput(currentSong?.mediaId ?: currentLiveSong?.mediaId ?: playback.mediaId) {
                                    detectTapGestures(
                                        onDoubleTap = { toggleFavorite() },
                                    )
                                }
                                .pointerInput(Unit) {
                                    var dragTotal = 0f
                                    detectHorizontalDragGestures(
                                        onDragEnd = {
                                            when {
                                                dragTotal > 64f -> player.next()
                                                dragTotal < -64f -> player.previous()
                                            }
                                            dragTotal = 0f
                                        },
                                        onHorizontalDrag = { _, amount -> dragTotal += amount },
                                    )
                                },
                        )
                    }

                    Spacer(Modifier.size(24.dp))

                    // Title block: text on the left, animated heart on the right.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = playback.title.orEmpty(),
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.size(4.dp))
                            Text(
                                text = playback.artist.orEmpty(),
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (currentIndex >= 0 && queueSnapshot.size > 1) {
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    text = "${currentIndex + 1} / ${queueSnapshot.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                )
                            }
                        }
                        if (currentSong != null || currentLiveSong != null) {
                            IconButton(onClick = toggleFavorite) {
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
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = heartPulse.value
                                        scaleY = heartPulse.value
                                    },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.size(16.dp))

                    // Seek bar with a live time preview while dragging.
                    Slider(
                        value = progress,
                        onValueChange = { seekPosition = it },
                        onValueChangeFinished = {
                            val target = seekPosition
                            if (target != null && durationMs > 0) {
                                player.seekTo((target * durationMs).toLong())
                            }
                            seekPosition = null
                        },
                        enabled = durationMs > 0,
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = formatTime(
                                seekPosition?.let { (it * durationMs).toLong() }
                                    ?: playback.positionMs,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = when {
                                durationMs <= 0 -> "—"
                                showRemainingTime -> "−" + formatTime(
                                    (durationMs - (seekPosition?.let {
                                        (it * durationMs).toLong()
                                    } ?: playback.positionMs)).coerceAtLeast(0L),
                                )
                                else -> formatTime(durationMs)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.size(14.dp))

                    // Transport controls with pill highlights on active modes.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (playback.shuffleEnabled) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                Color.Transparent
                            },
                        ) {
                            IconButton(onClick = player::toggleShuffle) {
                                Icon(
                                    imageVector = Icons.Default.Shuffle,
                                    contentDescription = stringResource(R.string.shuffle),
                                    tint = if (playback.shuffleEnabled) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                        IconButton(onClick = player::previous) {
                            Icon(
                                imageVector = Icons.Default.SkipPrevious,
                                contentDescription = stringResource(R.string.previous),
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        FilledIconButton(
                            onClick = player::playPause,
                            modifier = Modifier.size(76.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            val castPlaying by player.controller.cast.castPlaying.collectAsState()
                            val playing = playback.isPlaying ||
                                (player.controller.cast.casting.value && castPlaying)
                            Icon(
                                imageVector = if (playing) {
                                    Icons.Default.Pause
                                } else {
                                    Icons.Default.PlayArrow
                                },
                                contentDescription = if (playing) {
                                    stringResource(R.string.pause)
                                } else {
                                    stringResource(R.string.play)
                                },
                                modifier = Modifier.size(42.dp),
                            )
                        }
                        IconButton(onClick = player::next) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = stringResource(R.string.next),
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (playback.repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                Color.Transparent
                            },
                        ) {
                            IconButton(onClick = player::cycleRepeatMode) {
                                Icon(
                                    imageVector = if (playback.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) {
                                        Icons.Default.RepeatOne
                                    } else {
                                        Icons.Default.Repeat
                                    },
                                    contentDescription = stringResource(R.string.repeat),
                                    tint = when (playback.repeatMode) {
                                        androidx.media3.common.Player.REPEAT_MODE_OFF -> {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                        else -> MaterialTheme.colorScheme.primary
                                    },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.size(14.dp))

                    // "Up next" card — tap to skip straight to it.
                    if (upNext != null) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { player.next() },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.up_next),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = listOf(upNext.title, upNext.artist)
                                            .filter { it.isNotBlank() && it != "—" }
                                            .joinToString(" · "),
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.size(12.dp))
                    }

                    // Lyrics card: synced lines highlight with playback.
                    if (lyricsLoading || lyrics != null || lyricsNotFound) {
                        LyricsCard(
                            lyrics = lyrics,
                            notFound = lyricsNotFound,
                            positionMs = playback.positionMs,
                            expanded = lyricsExpanded,
                            onToggleExpanded = { lyricsExpanded = !lyricsExpanded },
                            onSaveManual = player::saveManualLyrics,
                        )
                        Spacer(Modifier.size(12.dp))
                    }

                    // Utility row: equalizer + sleep timer.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { eqDialogOpen = true }) {
                            Icon(
                                imageVector = Icons.Default.Equalizer,
                                contentDescription = stringResource(R.string.equalizer),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { sleepDialogOpen = true }) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = stringResource(R.string.sleep_timer),
                                tint = if (sleepRemainingMs != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (sleepRemainingMs != null) {
                                    formatTime(sleepRemainingMs ?: 0L)
                                } else {
                                    stringResource(R.string.sleep_timer)
                                },
                                color = if (sleepRemainingMs != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }

                    if (sleepRemainingMs != null) {
                        Text(
                            text = stringResource(
                                R.string.sleep_timer_set,
                                formatTime(sleepRemainingMs ?: 0L),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    Spacer(Modifier.size(24.dp))
                }
            }
        }
    }

    if (sleepDialogOpen) {
        SleepTimerDialog(
            hasTimer = sleepRemainingMs != null,
            onDismiss = { sleepDialogOpen = false },
            onSelect = { minutes ->
                if (minutes != null) player.startSleepTimer(minutes) else player.cancelSleepTimer()
                sleepDialogOpen = false
            },
        )
    }

    if (eqDialogOpen) {
        EqualizerDialog(onDismiss = { eqDialogOpen = false })
    }

    if (queueOpen) {
        ModalBottomSheet(
            onDismissRequest = { queueOpen = false },
        ) {
            Text(
                text = stringResource(R.string.queue_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Text(
                text = stringResource(R.string.queue_reorder_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            // Drag & drop state shared by every row of the sheet.
            val rowHeightPx = with(LocalDensity.current) { 64.dp.toPx() }
            var dragIndex by remember { mutableStateOf(-1) }
            var dragOffsetPx by remember { mutableStateOf(0f) }
            val dragTarget = if (dragIndex >= 0) {
                (dragIndex + dragOffsetPx / rowHeightPx)
                    .roundToInt()
                    .coerceIn(0, (queueEntries.size - 1).coerceAtLeast(0))
            } else {
                -1
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
            ) {
                items(queueEntries, key = { it.index }) { entry ->
                    val index = entry.index
                    val translationY = when {
                        dragIndex < 0 -> 0f
                        index == dragIndex -> dragOffsetPx
                        dragIndex < dragTarget &&
                            index in (dragIndex + 1)..dragTarget -> -rowHeightPx
                        dragIndex > dragTarget &&
                            index in dragTarget until dragIndex -> rowHeightPx
                        else -> 0f
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .graphicsLayer {
                                this.translationY = translationY
                                if (index == dragIndex) {
                                    shadowElevation = 6.dp.toPx()
                                }
                            }
                            .pointerInput(index, queueEntries.size) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        if (queueEntries.size > 1) {
                                            dragIndex = index
                                            dragOffsetPx = 0f
                                        }
                                    },
                                    onDragEnd = {
                                        val from = dragIndex
                                        val to = (from + dragOffsetPx / rowHeightPx)
                                            .roundToInt()
                                            .coerceIn(0, (queueEntries.size - 1).coerceAtLeast(0))
                                        dragIndex = -1
                                        dragOffsetPx = 0f
                                        if (from in 0 until queueEntries.size && from != to) {
                                            player.controller.moveQueueItem(from, to)
                                            queueEntries = player.controller.queueSnapshot()
                                        }
                                    },
                                    onDragCancel = {
                                        dragIndex = -1
                                        dragOffsetPx = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffsetPx += amount.y
                                    },
                                )
                            }
                            .clickable {
                                player.controller.seekToItem(entry.index)
                                queueOpen = false
                            }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (entry.isCurrent) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                        } else {
                            Text(
                                text = (entry.index + 1).toString(),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp),
                                textAlign = TextAlign.Center,
                            )
                        }
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (entry.isCurrent) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                            if (entry.artist.isNotBlank()) {
                                Text(
                                    text = entry.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * Prefills the manual lyrics editor: synced lyrics round-trip back to
 * LRC timestamps, plain lyrics stay as they are.
 */
private fun lyricsTextFor(lyrics: Lyrics?): String = when {
    lyrics == null -> ""
    lyrics.isSynced -> lyrics.lines.joinToString("\n") { line ->
        val mm = (line.timeMs / 60_000).toString().padStart(2, '0')
        val ss = ((line.timeMs / 1000) % 60).toString().padStart(2, '0')
        val cs = ((line.timeMs % 1000) / 10).toString().padStart(2, '0')
        "[$mm:$ss.$cs]${line.text}"
    }
    else -> lyrics.plain.orEmpty()
}

/**
 * Lyrics card: a loading bar while fetching, synced lines that
 * highlight and auto-scroll with playback, or plain collapsible text.
 * Includes a manual editor for lyrics no service can find.
 */
@Composable
private fun LyricsCard(
    lyrics: Lyrics?,
    notFound: Boolean,
    positionMs: Long,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSaveManual: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editOpen by remember { mutableStateOf(false) }
    var draft by remember(lyrics) { mutableStateOf(lyricsTextFor(lyrics)) }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.lyrics),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (lyrics != null || notFound) {
                    IconButton(onClick = { editOpen = true }) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.lyrics_manual_add),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (lyrics != null && (lyrics.isSynced || (lyrics.plain?.length ?: 0) > 360)) {
                    TextButton(onClick = onToggleExpanded) {
                        Text(
                            stringResource(if (expanded) R.string.show_less else R.string.show_more),
                        )
                    }
                }
            }
            Spacer(Modifier.size(4.dp))

            when {
                lyrics == null && notFound -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.lyrics_not_found),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                lyrics == null -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }

                lyrics.isSynced -> {
                    SyncedLyrics(
                        lyrics = lyrics,
                        positionMs = positionMs,
                        expanded = expanded,
                    )
                }

                else -> {
                    Text(
                        text = lyrics.plain.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        maxLines = if (expanded) Int.MAX_VALUE else 8,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    if (editOpen) {
        AlertDialog(
            onDismissRequest = { editOpen = false },
            title = { Text(stringResource(R.string.lyrics_manual_add)) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text(stringResource(R.string.lyrics_manual_hint)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    textStyle = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveManual(draft)
                        editOpen = false
                    },
                    enabled = draft.isNotBlank(),
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editOpen = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun SyncedLyrics(
    lyrics: Lyrics,
    positionMs: Long,
    expanded: Boolean,
) {
    // Index of the line currently being sung (lines are time-sorted).
    val currentIndex = remember(lyrics, positionMs) {
        var index = -1
        for (i in lyrics.lines.indices) {
            if (lyrics.lines[i].timeMs <= positionMs) index = i else break
        }
        index
    }
    val listState = rememberLazyListState()
    LaunchedEffect(currentIndex) {
        if (currentIndex >= 0) {
            listState.animateScrollToItem(currentIndex)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = if (expanded) 420.dp else 240.dp),
    ) {
        itemsIndexed(lyrics.lines) { index, line ->
            val active = index == currentIndex
            Text(
                text = line.text.ifBlank { "♪" },
                style = if (active) {
                    MaterialTheme.typography.titleMedium
                } else {
                    MaterialTheme.typography.bodyLarge
                },
                color = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                },
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun SleepTimerDialog(
    hasTimer: Boolean,
    onDismiss: () -> Unit,
    onSelect: (minutes: Int?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sleep_timer)) },
        text = {
            Column {
                listOf(15, 30, 45, 60).forEach { minutes ->
                    TextButton(onClick = { onSelect(minutes) }) {
                        Text(
                            text = when (minutes) {
                                15 -> stringResource(R.string.minutes_15)
                                30 -> stringResource(R.string.minutes_30)
                                45 -> stringResource(R.string.minutes_45)
                                else -> stringResource(R.string.minutes_60)
                            },
                        )
                    }
                }
                if (hasTimer) {
                    TextButton(onClick = { onSelect(null) }) {
                        Text(
                            text = stringResource(R.string.cancel_timer),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** Linear blend of two colors: [amount] of [tint] over [base]. */
private fun blend(base: Color, tint: Color, amount: Float): Color = Color(
    red = base.red + (tint.red - base.red) * amount,
    green = base.green + (tint.green - base.green) * amount,
    blue = base.blue + (tint.blue - base.blue) * amount,
)
