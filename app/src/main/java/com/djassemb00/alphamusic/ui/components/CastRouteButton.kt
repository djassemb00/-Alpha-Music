package com.djassemb00.alphamusic.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.djassemb00.alphamusic.R
import androidx.compose.ui.viewinterop.AndroidView
import androidx.mediarouter.app.MediaRouteButton
import android.view.ContextThemeWrapper
import com.google.android.gms.cast.framework.CastButtonFactory

/**
 * Cast device picker (R28) — wraps the platform MediaRouteButton so it
 * can sit in a Compose TopAppBar. Shows available Cast routes and the
 * active session state on its own.
 *
 * R47: the button's theme helper crashes ("background can not be
 * translucent: #0") against a context whose appcompat `colorPrimary` is
 * undefined, so it is constructed inside an opaque MediaRouter theme;
 * the route selector is wired through CastButtonFactory afterwards.
 */
@Composable
fun CastRouteButton(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    AndroidView(
        factory = { ctx ->
            val themed = ContextThemeWrapper(ctx, R.style.Theme_AlphaMusic_MediaRouter)
            MediaRouteButton(themed)
        },
        update = { button ->
            runCatching { CastButtonFactory.setUpMediaRouteButton(context, button) }
        },
        modifier = modifier,
    )
}
