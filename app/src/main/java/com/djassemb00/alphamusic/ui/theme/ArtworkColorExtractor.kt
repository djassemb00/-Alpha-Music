package com.djassemb00.alphamusic.ui.theme

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Extracts an accent color from the current album artwork so the interface
 * can adapt its primary color to what is playing (Material You style).
 */
object ArtworkColorExtractor {

    suspend fun extract(context: Context, artworkUri: String?): Color? =
        withContext(Dispatchers.IO) {
            if (artworkUri.isNullOrBlank()) return@withContext null
            val bitmap = runCatching {
                context.contentResolver.openInputStream(Uri.parse(artworkUri))?.use { stream ->
                    BitmapFactory.decodeStream(
                        stream,
                        null,
                        BitmapFactory.Options().apply { inSampleSize = 4 },
                    )
                }
            }.getOrNull() ?: return@withContext null

            try {
                val palette = Palette.from(bitmap).generate()
                val swatch = listOfNotNull(
                    palette.vibrantSwatch,
                    palette.dominantSwatch,
                    palette.darkVibrantSwatch,
                    palette.mutedSwatch,
                    palette.lightVibrantSwatch,
                ).maxByOrNull { score(it) } ?: return@withContext null
                vivid(Color(swatch.rgb))
            } finally {
                bitmap.recycle()
            }
        }

    /** Favours saturated colors with a comfortable brightness. */
    private fun score(swatch: Palette.Swatch): Float {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(swatch.rgb, hsv)
        val saturationBonus = 0.5f + hsv[1]
        val brightnessBonus = if (hsv[2] in 0.25f..0.92f) 1.2f else 0.7f
        return swatch.population * saturationBonus * brightnessBonus
    }

    /** Slightly boosts saturation and lifts very dark colors. */
    private fun vivid(color: Color): Color {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(color.toArgb(), hsv)
        hsv[1] = (hsv[1] * 1.2f).coerceAtMost(1f)
        if (hsv[2] < 0.4f) hsv[2] = 0.6f
        return Color(AndroidColor.HSVToColor(hsv))
    }
}
