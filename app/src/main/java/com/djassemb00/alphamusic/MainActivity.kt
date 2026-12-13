package com.djassemb00.alphamusic

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.djassemb00.alphamusic.ui.components.MiniPlayer
import com.djassemb00.alphamusic.ui.screens.FavoritesScreen
import com.djassemb00.alphamusic.ui.screens.NowPlayingScreen
import com.djassemb00.alphamusic.ui.screens.PlaylistDetailScreen
import com.djassemb00.alphamusic.ui.screens.PlaylistsScreen
import com.djassemb00.alphamusic.ui.screens.SongsScreen
import com.djassemb00.alphamusic.ui.screens.StreamsScreen
import com.djassemb00.alphamusic.ui.theme.AlphaMusicTheme
import com.djassemb00.alphamusic.util.audioPermission
import com.djassemb00.alphamusic.util.notificationPermissionOrNull
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel
import com.djassemb00.alphamusic.viewmodel.PlayerViewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppRoot()
        }
    }
}

private data class BottomTab(
    val route: String,
    val icon: ImageVector,
    @StringRes val labelRes: Int,
)

private val bottomTabs = listOf(
    BottomTab("songs", Icons.Default.LibraryMusic, R.string.nav_songs),
    BottomTab("streams", Icons.Default.Radio, R.string.nav_streams),
    BottomTab("favorites", Icons.Default.Favorite, R.string.nav_favorites),
    BottomTab("playlists", Icons.Default.QueueMusic, R.string.nav_playlists),
)

private object Routes {
    const val SONGS = "songs"
    const val STREAMS = "streams"
    const val FAVORITES = "favorites"
    const val PLAYLISTS = "playlists"
    const val PLAYLIST_DETAIL = "playlist/{playlistId}"
    const val NOW_PLAYING = "now_playing"
    fun playlist(id: Long) = "playlist/$id"
}

@Composable
private fun AppRoot() {
    val library: LibraryViewModel = viewModel()
    val player: PlayerViewModel = viewModel()

    val playback by player.playback.collectAsState()
    val dynamicColor by player.dynamicColor.collectAsState()

    AlphaMusicTheme(dynamicColor = dynamicColor) {
        AppContent(library, player, playback)
    }
}

@Composable
private fun AppContent(
    library: LibraryViewModel,
    player: PlayerViewModel,
    playback: com.djassemb00.alphamusic.playback.PlaybackUiState,
) {
    // Ask for the audio + notification permissions once, on first launch.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { }
    LaunchedEffect(Unit) {
        val permissions = buildList {
            add(audioPermission())
            notificationPermissionOrNull()?.let { add(it) }
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute != Routes.NOW_PLAYING

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                Column {
                    MiniPlayer(
                        state = playback,
                        onTogglePlay = player::playPause,
                        onNext = player::next,
                        onOpenNowPlaying = {
                            navController.navigate(Routes.NOW_PLAYING) {
                                launchSingleTop = true
                            }
                        },
                    )
                    NavigationBar {
                        bottomTabs.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route ||
                                    (tab.route == Routes.PLAYLISTS &&
                                        currentRoute?.startsWith("playlist/") == true),
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(Routes.SONGS) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.SONGS,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(Routes.SONGS) {
                SongsScreen(library = library, playback = playback)
            }
            composable(Routes.STREAMS) {
                StreamsScreen(library = library, playback = playback)
            }
            composable(Routes.FAVORITES) {
                FavoritesScreen(library = library, playback = playback)
            }
            composable(Routes.PLAYLISTS) {
                PlaylistsScreen(
                    library = library,
                    onOpenPlaylist = { id -> navController.navigate(Routes.playlist(id)) },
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
                )
            }
        }
    }
}
