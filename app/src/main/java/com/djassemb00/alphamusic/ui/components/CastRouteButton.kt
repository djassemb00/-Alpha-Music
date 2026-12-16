package com.djassemb00.alphamusic.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.mediarouter.app.MediaRouteButton

/**
 * Cast device picker (R28) — wraps the platform MediaRouteButton so it
 * can sit in a Compose TopAppBar. Shows available Cast routes and the
 * active session state on its own.
 */
@Composable
fun CastRouteButton(modifier: Modifier = Modifier) {
    AndroidView(
        factory = { context -> MediaRouteButton(context) },
        modifier = modifier,
    )
}
