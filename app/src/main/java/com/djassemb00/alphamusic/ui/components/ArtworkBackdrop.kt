package com.djassemb00.alphamusic.ui.components

import android.os.Build
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage

/**
 * Full-bleed blurred artwork backdrop: a heavily blurred, cropped copy of
 * the current artwork fills its bounds on API 31+ (RenderEffect blur).
 * On older devices or with no artwork it draws nothing, so callers can
 * keep a plain gradient as the fallback layer.
 */
@Composable
fun ArtworkBackdrop(
    artworkUri: Any?,
    modifier: Modifier = Modifier,
) {
    if (artworkUri == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    AsyncImage(
        model = artworkUri,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                // Slight overscan keeps blurred edges out of view.
                scaleX = 1.1f
                scaleY = 1.1f
                renderEffect = android.graphics.RenderEffect
                    .createBlurEffect(48f, 48f, android.graphics.Shader.TileMode.CLAMP)
                    .asComposeRenderEffect()
            },
    )
}
