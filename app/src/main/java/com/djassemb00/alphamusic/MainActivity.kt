package com.djassemb00.alphamusic

import com.djassemb00.alphamusic.ui.components.CoachMark
import com.djassemb00.alphamusic.ui.components.CoachSide
import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import com.djassemb00.alphamusic.ui.icons.AlphaIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.djassemb00.alphamusic.data.repository.SettingsRepository
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.MiniPlayer
import com.djassemb00.alphamusic.ui.screens.AccountsScreen
import com.djassemb00.alphamusic.ui.screens.AlbumDetailScreen
import com.djassemb00.alphamusic.ui.screens.AlbumsScreen
import com.djassemb00.alphamusic.ui.screens.ArtistDetailScreen
import com.djassemb00.alphamusic.ui.screens.ArtistsScreen
import com.djassemb00.alphamusic.ui.screens.LiveArtistScreen
import com.djassemb00.alphamusic.ui.screens.FavoritesScreen
import com.djassemb00.alphamusic.ui.screens.HistoryScreen
import com.djassemb00.alphamusic.ui.screens.HomeScreen
import com.djassemb00.alphamusic.ui.screens.JamScreen
import com.djassemb00.alphamusic.ui.screens.FoldersScreen
import com.djassemb00.alphamusic.ui.screens.LibraryToolsScreen
import com.djassemb00.alphamusic.ui.screens.NowPlayingScreen
import com.djassemb00.alphamusic.ui.screens.OfflineScreen
import com.djassemb00.alphamusic.ui.screens.PlaylistDetailScreen
import com.djassemb00.alphamusic.ui.screens.PlaylistsScreen
import com.djassemb00.alphamusic.ui.screens.PodcastsScreen
import com.djassemb00.alphamusic.ui.screens.RadioScreen
import com.djassemb00.alphamusic.ui.screens.SettingsScreen
import com.djassemb00.alphamusic.ui.screens.SharedPlaylistsScreen
import com.djassemb00.alphamusic.ui.screens.StreamsScreen
import com.djassemb00.alphamusic.ui.theme.AlphaMusicTheme
import com.djassemb00.alphamusic.util.audioPermission
import com.djassemb00.alphamusic.util.notificationPermissionOrNull
import androidx.core.util.Consumer
import com.djassemb00.alphamusic.data.update.UpdateChecker
import kotlinx.coroutines.launch
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel
import com.djassemb00.alphamusic.viewmodel.PlayerViewModel

class MainActivity : androidx.fragment.app.FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppRoot()
            CrashReportDialog()
        }
    }
}

/**
 * R45 — shows the previous run's crash log (if any) so the stack can be
 * shared instead of the process dying silently with no dialog.
 */
@Composable
private fun CrashReportDialog() {
    val context = LocalContext.current
    var crashText by remember { mutableStateOf(CrashRecorder.pending(context)) }
    val scroll = rememberScrollState()
    if (crashText != null) {
        AlertDialog(
            onDismissRequest = {
                CrashRecorder.clear(context)
                crashText = null
            },
            title = { Text(stringResource(R.string.crash_title)) },
            text = {
                Text(
                    text = crashText.orEmpty().take(2_000),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scroll),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, crashText.orEmpty())
                        }
                        context.startActivity(Intent.createChooser(send, null))
                    },
                ) { Text(stringResource(R.string.crash_share)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        CrashRecorder.clear(context)
                        crashText = null
                    },
                ) { Text(stringResource(R.string.crash_close)) }
            },
        )
    }
}

/** Actions delivered by the app icon long-press shortcuts (see res/xml/shortcuts.xml). */
private const val ACTION_PLAY_RANDOM = "com.djassemb00.alphamusic.ACTION_PLAY_RANDOM"
private const val ACTION_SHOW_FAVORITES = "com.djassemb00.alphamusic.ACTION_SHOW_FAVORITES"

private data class NavTab(
    val route: String,
    val icon: ImageVector,
    @StringRes val labelRes: Int,
)

/** Destinations of the vertical side rail (pinned to the right edge). */
private val navTabs = listOf(
    NavTab(Routes.HOME, AlphaIcons.home, R.string.nav_home),
    NavTab(Routes.FAVORITES, AlphaIcons.favorites, R.string.nav_favorites),
    NavTab(Routes.HISTORY, AlphaIcons.history, R.string.nav_history),
    NavTab(Routes.OFFLINE, AlphaIcons.downloads, R.string.nav_downloads),
    NavTab(Routes.ACCOUNTS, AlphaIcons.account, R.string.nav_accounts),
    NavTab(Routes.SETTINGS, AlphaIcons.settings, R.string.nav_settings),
)

private object Routes {
    const val HOME = "home"
    const val STREAMS = "streams"
    const val RADIO = "radio"
    const val FAVORITES = "favorites"
    const val PLAYLISTS = "playlists"
    const val SETTINGS = "settings"
    const val PLAYLIST_DETAIL = "playlist/{playlistId}"
    const val HISTORY = "history"
    const val OFFLINE = "offline"
    const val ACCOUNTS = "accounts"
    const val TOOLS = "tools"
    const val FOLDERS = "folders"
    const val ARTISTS = "artists"
    const val ARTIST_DETAIL = "artist"
    const val ALBUMS = "albums"
    const val ALBUM_DETAIL = "album"
    const val NOW_PLAYING = "now_playing"
    const val LIVE_ARTIST = "live-artist"
    const val PODCASTS = "podcasts"
    const val SHARED_PLAYLISTS = "shared_playlists"
    const val JAM = "jam"
    fun playlist(id: Long) = "playlist/$id"
}

@Composable
private fun AppRoot() {
    val library: LibraryViewModel = viewModel()
    val player: PlayerViewModel = viewModel()

    // Auto backup (R55): refresh the picked Drive/local folder copy when
    // leaving the app, at most once every six hours.
    val lifecycleContext = LocalContext.current
    DisposableEffect(Unit) {
        val owner = lifecycleContext as? androidx.lifecycle.LifecycleOwner
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                library.autoBackupIfDue()
            }
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) {
                UpdateChecker.checkIfDue(
                    lifecycleContext.applicationContext,
                    (lifecycleContext.applicationContext as AlphaMusicApp)
                        .container.settingsRepository,
                )
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }

    val playback by player.playback.collectAsState()
    val dynamicColor by player.dynamicColor.collectAsState()

    val settings = (LocalContext.current.applicationContext as AlphaMusicApp)
        .container.settingsRepository
    val themeMode by settings.themeMode.collectAsState()
    val dynamicColorsOn by settings.dynamicColors.collectAsState()
    val accentHex by settings.accentColor.collectAsState()
    val nightEnabled by settings.nightScheduleEnabled.collectAsState()
    val nightStartMin by settings.nightStartMin.collectAsState()
    val nightEndMin by settings.nightEndMin.collectAsState()

    // Update found (R60): the dialog opens from the rail/settings; the
    // rail badge keeps showing while an update stays pending.
    val showUpdateDialog by UpdateChecker.dialogOpen.collectAsState()
    val pendingUpdate by UpdateChecker.pending.collectAsState()
    if (showUpdateDialog) {
        pendingUpdate?.let { found ->
            AlertDialog(
                onDismissRequest = { UpdateChecker.dialogOpen.value = false },
                title = { Text(stringResource(R.string.update_found_title)) },
                text = {
                    Column {
                        Text(stringResource(R.string.update_found_msg, found.name))
                        if (!found.notes.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                found.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .heightIn(max = 180.dp)
                                    .verticalScroll(rememberScrollState()),
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        UpdateChecker.dialogOpen.value = false
                        UpdateChecker.installAsync(lifecycleContext, found)
                    }) {
                        Text(stringResource(R.string.update_install))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { UpdateChecker.dialogOpen.value = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
            )
        }
    }

    // Re-evaluate the night schedule every minute (#26).
    var minuteOfDay by remember {
        mutableStateOf(
            java.util.Calendar.getInstance().let {
                it.get(java.util.Calendar.HOUR_OF_DAY) * 60 +
                    it.get(java.util.Calendar.MINUTE)
            },
        )
    }
    LaunchedEffect(nightEnabled) {
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            val now = java.util.Calendar.getInstance()
            minuteOfDay = now.get(java.util.Calendar.HOUR_OF_DAY) * 60 +
                now.get(java.util.Calendar.MINUTE)
        }
    }
    val withinNight = if (nightStartMin <= nightEndMin) {
        minuteOfDay in nightStartMin until nightEndMin
    } else {
        minuteOfDay >= nightStartMin || minuteOfDay < nightEndMin
    }

    val darkTheme = when (themeMode) {
        SettingsRepository.MODE_LIGHT -> false
        SettingsRepository.MODE_DARK, SettingsRepository.MODE_AMOLED -> true
        else -> isSystemInDarkTheme() || (nightEnabled && withinNight)
    }

    // Manual accent color (#25): dynamic artwork color still wins above.
    val accentColor = accentHex.takeIf { it.isNotBlank() }?.let { hex ->
        runCatching { Color(android.graphics.Color.parseColor("#$hex")) }.getOrNull()
    }

    AlphaMusicTheme(
        darkTheme = darkTheme,
        dynamicColor = if (dynamicColorsOn) dynamicColor else null,
        amoled = themeMode == SettingsRepository.MODE_AMOLED,
        accentColor = accentColor,
    ) {
        AppContent(library, player, playback, settings)
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AppContent(
    library: LibraryViewModel,
    player: PlayerViewModel,
    playback: PlaybackUiState,
    settings: SettingsRepository,
) {
    // Ask for the audio + notification permissions once, on first launch.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { }
    LaunchedEffect(Unit) {
        val permissions = buildList {
            add(audioPermission())
            notificationPermissionOrNull()?.let { add(it) }
            // Writing downloads to the shared Music folder (#14) needs the
            // legacy storage permission below Android 10 only.
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
                add(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }

    // One-time MediaStore write consent for the rename engine (Android 11+):
    // MediaStore.createWriteRequest() resolves through this launcher.
    val appContainer = (LocalContext.current.applicationContext as AlphaMusicApp).container
    val writeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        appContainer.completeMediaWriteGrant(
            result.resultCode == android.app.Activity.RESULT_OK,
        )
    }
    DisposableEffect(appContainer) {
        appContainer.launchWriteRequest = { pending ->
            writeLauncher.launch(
                androidx.activity.result.IntentSenderRequest.Builder(pending.intentSender)
                    .build(),
            )
        }
        onDispose { appContainer.launchWriteRequest = null }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // The rail (and mini player) hide while the full-screen player is open.
    val showNavRail = currentRoute != Routes.NOW_PLAYING

    // Long-press app icon shortcuts (#29): play random / open favorites.
    val activity = LocalContext.current as? ComponentActivity
    fun handleShortcutIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_PLAY_RANDOM -> library.playRandomLocal()
            ACTION_SHOW_FAVORITES -> navController.navigate(Routes.FAVORITES) {
                launchSingleTop = true
            }
        }
        activity?.setIntent(Intent())
    }
    LaunchedEffect(activity) {
        handleShortcutIntent(activity?.intent)
    }
    DisposableEffect(activity) {
        val listener = Consumer<Intent> { handleShortcutIntent(it) }
        activity?.addOnNewIntentListener(listener)
        onDispose { activity?.removeOnNewIntentListener(listener) }
    }

    // Rail state: expanded (with labels) or collapsed to the right edge.
    var railExpanded by rememberSaveable { mutableStateOf(true) }
    val railWidth by animateDpAsState(
        targetValue = if (railExpanded && showNavRail) 84.dp else 0.dp,
        label = "railWidth",
    )

    val layoutDirection = LocalLayoutDirection.current
    val onRightSide = layoutDirection == LayoutDirection.Ltr
    // Pin the rail to the visual right edge in both LTR and RTL.
    val railAlignment =
        if (onRightSide) Alignment.CenterEnd else Alignment.CenterStart
    val contentPadding =
        if (onRightSide) PaddingValues(end = railWidth) else PaddingValues(start = railWidth)
    val miniPlayerAlignment =
        if (onRightSide) Alignment.BottomStart else Alignment.BottomEnd
    val miniPlayerPadding =
        if (onRightSide) {
            PaddingValues(start = 16.dp, end = 16.dp + railWidth, bottom = 16.dp)
        } else {
            PaddingValues(start = 16.dp + railWidth, end = 16.dp, bottom = 16.dp)
        }

    val openTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
        // Shared scope for the mini-player ⇄ full-screen artwork expansion.
        val sharedScope = this
        Box(Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    library = library,
                    playback = playback,
                    onOpenTab = openTab,
                    onOpenPlaylist = { id -> navController.navigate(Routes.playlist(id)) },
                    onOpenHistory = { navController.navigate(Routes.HISTORY) },
                    onOpenLiveArtist = { song ->
                        library.openLiveArtist(song)
                        navController.navigate(Routes.LIVE_ARTIST)
                    },
                    onOpenTools = { navController.navigate(Routes.TOOLS) },
                    onOpenArtist = { name ->
                        library.openArtist(name)
                        navController.navigate(Routes.ARTIST_DETAIL)
                    },
                    onOpenAlbum = { name ->
                        library.openAlbum(name)
                        navController.navigate(Routes.ALBUM_DETAIL)
                    },
                )
            }
            composable(Routes.STREAMS) {
                StreamsScreen(
                    library = library,
                    playback = playback,
                    onBack = { navController.popBackStack() },
                    onOpenLiveArtist = { song ->
                        library.openLiveArtist(song)
                        navController.navigate(Routes.LIVE_ARTIST)
                    },
                )
            }
            composable(Routes.RADIO) {
                RadioScreen(
                    library = library,
                    playback = playback,
                    onOpenLive = { navController.navigate(Routes.STREAMS) },
                )
            }
            composable(Routes.PODCASTS) {
                PodcastsScreen(
                    library = library,
                    playback = playback,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.SHARED_PLAYLISTS) {
                SharedPlaylistsScreen(
                    library = library,
                    playback = playback,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.JAM) {
                JamScreen(
                    library = library,
                    playback = playback,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.FAVORITES) {
                FavoritesScreen(library = library, playback = playback)
            }
            composable(Routes.PLAYLISTS) {
                PlaylistsScreen(
                    library = library,
                    playback = playback,
                    onOpenPlaylist = { id -> navController.navigate(Routes.playlist(id)) },
                    onOpenShared = { navController.navigate(Routes.SHARED_PLAYLISTS) },
                )
            }
            composable(Routes.HISTORY) {
                HistoryScreen(
                    library = library,
                    playback = playback,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.OFFLINE) {
                OfflineScreen(library = library, playback = playback)
            }
            composable(Routes.TOOLS) {
                LibraryToolsScreen(
                    library = library,
                    onBack = { navController.popBackStack() },
                    onOpenFolders = { navController.navigate(Routes.FOLDERS) },
                )
            }
            composable(Routes.FOLDERS) {
                FoldersScreen(
                    library = library,
                    playback = playback,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.ARTISTS) {
                ArtistsScreen(
                    library = library,
                    playback = playback,
                    onBack = { navController.popBackStack() },
                    onOpenAlbums = { navController.navigate(Routes.ALBUMS) },
                    onOpenArtist = { name ->
                        library.openArtist(name)
                        navController.navigate(Routes.ARTIST_DETAIL)
                    },
                )
            }
            composable(Routes.ARTIST_DETAIL) {
                ArtistDetailScreen(
                    library = library,
                    playback = playback,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.ALBUMS) {
                AlbumsScreen(
                    library = library,
                    playback = playback,
                    onBack = { navController.popBackStack() },
                    onOpenAlbum = { name ->
                        library.openAlbum(name)
                        navController.navigate(Routes.ALBUM_DETAIL)
                    },
                )
            }
            composable(Routes.ALBUM_DETAIL) {
                AlbumDetailScreen(
                    library = library,
                    playback = playback,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    settings = settings,
                    onOpenTools = { navController.navigate(Routes.TOOLS) },
                )
            }
            composable(Routes.ACCOUNTS) {
                AccountsScreen(
                    settings = settings,
                    onOpenShared = { navController.navigate(Routes.SHARED_PLAYLISTS) },
                    onOpenJam = { navController.navigate(Routes.JAM) },
                )
            }
            composable(
                route = Routes.PLAYLIST_DETAIL,
                arguments = listOf(navArgument("playlistId") { type = NavType.LongType }),
            ) { entry ->
                val playlistId = entry.arguments?.getLong("playlistId") ?: return@composable
                PlaylistDetailScreen(
                    playlistId = playlistId,
                    library = library,
                    playback = playback,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.NOW_PLAYING) {
                NowPlayingScreen(
                    player = player,
                    library = library,
                    onBack = { navController.popBackStack() },
                    sharedTransitionScope = sharedScope,
                    animatedVisibilityScope = this@composable,
                )
            }
            composable(Routes.LIVE_ARTIST) {
                LiveArtistScreen(
                    library = library,
                    playback = playback,
                    onBack = { navController.popBackStack() },
                )
            }
        }

        if (showNavRail) {
CoachMark(
    id = "coach_mini",
    text = stringResource(R.string.coach_mini),
    side = CoachSide.Top,
    modifier = Modifier
        .align(miniPlayerAlignment)
        .padding(miniPlayerPadding),
) {
            MiniPlayer(
                state = playback,
                onTogglePlay = player::playPause,
                onNext = player::next,
                onOpenNowPlaying = {
                    navController.navigate(Routes.NOW_PLAYING) {
                        launchSingleTop = true
                    }
                },
                sharedTransitionScope = sharedScope,
            )
}

            val railContext = LocalContext.current
            val railScope = rememberCoroutineScope()
            SideNavRail(
                expanded = railExpanded,
                currentRoute = currentRoute,
                onSelect = openTab,
                onToggle = { railExpanded = false },
                onUpdates = {
                    if (UpdateChecker.pending.value != null) {
                        UpdateChecker.dialogOpen.value = true
                    } else {
                        railScope.launch {
                            if (!UpdateChecker.checkNow(railContext, settings)) {
                                android.widget.Toast.makeText(
                                    railContext,
                                    R.string.update_none,
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }
                },
                modifier = Modifier.align(railAlignment),
            )

            // Small handle that brings the rail back when it is hidden.
            AnimatedVisibility(
                visible = !railExpanded,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(railAlignment)
                    .padding(8.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    tonalElevation = 3.dp,
                    modifier = Modifier.clickable { railExpanded = true },
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = stringResource(R.string.sidebar_show),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(12.dp).size(24.dp),
                    )
                }
            }
        }
    }
    }
}

/**
 * Vertical navigation rail pinned to the right side of the screen.
 * Collapsing animates its width to zero; the content re-flows to reclaim
 * the space, and a floating handle brings it back.
 */
@Composable
private fun SideNavRail(
    expanded: Boolean,
    currentRoute: String?,
    onSelect: (String) -> Unit,
    onToggle: () -> Unit,
    onUpdates: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val width by animateDpAsState(
        targetValue = if (expanded) 84.dp else 0.dp,
        label = "railWidth",
    )

    Surface(
        modifier = modifier
            .width(width)
            .fillMaxHeight()
            .clipToBounds(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
    ) {
        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // Keep the rail's controls clear of the status bar.
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                IconButton(onClick = onToggle) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuOpen,
                        contentDescription = stringResource(R.string.sidebar_hide),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(4.dp))

                navTabs.forEachIndexed { index, tab ->
                    if (index == navTabs.lastIndex) {
                        // Updates entry sits above the bottom-anchored settings (R60).
                        UpdatesRailItem(onClick = onUpdates)
                        Spacer(Modifier.height(4.dp))
                        // Push the settings entry to the bottom of the rail.
                        Spacer(Modifier.weight(1f))
                    }
                    val selected = currentRoute == tab.route
                    if (index == 0) {
                        CoachMark(
                            id = "coach_rail",
                            text = stringResource(R.string.coach_rail),
                            side = CoachSide.Bottom,
                        ) {
                            RailTabItem(
                                tab = tab,
                                selected = selected,
                                onClick = { onSelect(tab.route) },
                            )
                        }
                    } else {
                        RailTabItem(
                            tab = tab,
                            selected = selected,
                            onClick = { onSelect(tab.route) },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

/**
 * Rail entry for app updates (R60): opens the pending-install dialog or
 * runs a check; a red dot badges it while an update is waiting.
 */
@Composable
private fun UpdatesRailItem(onClick: () -> Unit) {
    val pending by UpdateChecker.pending.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BadgedBox(
            badge = {
                if (pending != null) {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.error,
                        content = {},
                    )
                }
            },
        ) {
            Icon(
                imageVector = AlphaIcons.updates,
                contentDescription = stringResource(R.string.nav_updates),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.nav_updates),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RailTabItem(
    tab: NavTab,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val contentColor =
        if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                } else {
                    Color.Transparent
                },
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(tab.labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
