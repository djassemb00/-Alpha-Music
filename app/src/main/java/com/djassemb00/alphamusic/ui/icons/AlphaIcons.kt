package com.djassemb00.alphamusic.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Exclusive stroke-family icons for Alpha Music (design round): every
 * glyph sits on the same 24dp grid with a 2dp round-cap/round-join
 * outline, so the rail, tools and dialogs read as one coherent set.
 * Tinting works like Material icons (Icon applies the tint afterwards).
 */
object AlphaIcons {

    private const val STROKE = 2f

    /** Home: house outline with a note-shaped arched door. */
    val home: ImageVector by lazy { build("AlphaHome") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(3.5f, 10.5f)
            lineTo(12f, 3.5f)
            lineTo(20.5f, 10.5f)
            verticalLineTo(19.5f)
            horizontalLineTo(3.5f)
            close()
            // Arched door (note-head inspired).
            moveTo(9.5f, 19.5f)
            verticalLineTo(15f)
            quadTo(9.5f, 12.5f, 12f, 12.5f)
            quadTo(14.5f, 12.5f, 14.5f, 15f)
            verticalLineTo(19.5f)
        }
    } }

    /** Streams: broadcast dot with two waves per side. */
    val streams: ImageVector by lazy { build("AlphaStreams") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // Center dot.
            moveTo(13.4f, 12f)
            arcTo(1.4f, 1.4f, 0f, false, true, 10.6f, 12f)
            arcTo(1.4f, 1.4f, 0f, false, true, 13.4f, 12f)
            // Inner waves.
            moveTo(15.8f, 8.6f)
            quadTo(18.4f, 12f, 15.8f, 15.4f)
            moveTo(8.2f, 8.6f)
            quadTo(5.6f, 12f, 8.2f, 15.4f)
            // Outer waves.
            moveTo(18.6f, 5.8f)
            quadTo(22.2f, 12f, 18.6f, 18.2f)
            moveTo(5.4f, 5.8f)
            quadTo(1.8f, 12f, 5.4f, 18.2f)
        }
    } }

    /** Favorites: heart outline carrying a three-bar sound wave. */
    val favorites: ImageVector by lazy { build("AlphaFavorites") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 20.3f)
            curveTo(9f, 17.4f, 4.3f, 14.4f, 4.3f, 10.2f)
            curveTo(4.3f, 7.4f, 6.5f, 5.4f, 9.1f, 5.4f)
            curveTo(10.7f, 5.4f, 12f, 6.5f, 12f, 7.7f)
            curveTo(12f, 6.5f, 13.3f, 5.4f, 14.9f, 5.4f)
            curveTo(17.5f, 5.4f, 19.7f, 7.4f, 19.7f, 10.2f)
            curveTo(19.7f, 14.4f, 15f, 17.4f, 12f, 20.3f)
            close()
            // Sound wave inside.
            moveTo(9.6f, 10.8f)
            verticalLineTo(13.6f)
            moveTo(12f, 9.8f)
            verticalLineTo(14.6f)
            moveTo(14.4f, 10.8f)
            verticalLineTo(13.6f)
        }
    } }

    /** Playlists: three list rows with a trailing eighth note. */
    val playlists: ImageVector by lazy { build("AlphaPlaylists") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(4f, 7f)
            horizontalLineTo(14f)
            moveTo(4f, 12f)
            horizontalLineTo(14f)
            moveTo(4f, 17f)
            horizontalLineTo(10f)
            // Eighth note.
            moveTo(19f, 16.5f)
            arcTo(2f, 2f, 0f, false, true, 15f, 16.5f)
            arcTo(2f, 2f, 0f, false, true, 19f, 16.5f)
            moveTo(19f, 16.5f)
            verticalLineTo(8f)
            quadTo(21.4f, 9f, 21f, 11.6f)
        }
    } }

    /** History: clock face with hands. */
    val history: ImageVector by lazy { build("AlphaHistory") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(19.5f, 12f)
            arcTo(7.5f, 7.5f, 0f, false, true, 4.5f, 12f)
            arcTo(7.5f, 7.5f, 0f, false, true, 19.5f, 12f)
            moveTo(12f, 7.4f)
            verticalLineTo(12f)
            lineTo(15.4f, 14.2f)
        }
    } }

    /** Downloads: tray with a down arrow (offline library). */
    val downloads: ImageVector by lazy { build("AlphaDownloads") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(3.5f, 15f)
            verticalLineTo(19.5f)
            horizontalLineTo(20.5f)
            verticalLineTo(15f)
            moveTo(12f, 4f)
            verticalLineTo(13.5f)
            moveTo(8f, 9.8f)
            lineTo(12f, 13.8f)
            lineTo(16f, 9.8f)
        }
    } }

    /** Settings: three slider rails with handle ticks. */
    val settings: ImageVector by lazy { build("AlphaSettings") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(4f, 6.5f)
            horizontalLineTo(20f)
            moveTo(4f, 12f)
            horizontalLineTo(20f)
            moveTo(4f, 17.5f)
            horizontalLineTo(20f)
            moveTo(9f, 4.5f)
            verticalLineTo(8.5f)
            moveTo(15f, 10f)
            verticalLineTo(14f)
            moveTo(7f, 15.5f)
            verticalLineTo(19.5f)
        }
    } }

    /** Tools: four-point sparkle with a tiny companion star. */
    val sparkle: ImageVector by lazy { build("AlphaSparkle") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(11f, 3.5f)
            quadTo(12.2f, 10.4f, 19f, 11.5f)
            quadTo(12.2f, 12.6f, 11f, 19.5f)
            quadTo(9.8f, 12.6f, 3f, 11.5f)
            quadTo(9.8f, 10.4f, 11f, 3.5f)
            close()
            moveTo(18.5f, 16.5f)
            quadTo(19.1f, 18.6f, 21f, 19.2f)
            quadTo(19.1f, 19.8f, 18.5f, 21.5f)
            quadTo(17.9f, 19.8f, 16f, 19.2f)
            quadTo(17.9f, 18.6f, 18.5f, 16.5f)
            close()
        }
    } }

    /** Duplicates: two offset rounded squares (copies of one file). */
    val duplicates: ImageVector by lazy { build("AlphaDuplicates") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // Front square.
            moveTo(7f, 3.5f)
            horizontalLineTo(13f)
            quadTo(15f, 3.5f, 15f, 5.5f)
            verticalLineTo(13f)
            quadTo(15f, 15f, 13f, 15f)
            horizontalLineTo(7f)
            quadTo(5f, 15f, 5f, 13f)
            verticalLineTo(5.5f)
            quadTo(5f, 3.5f, 7f, 3.5f)
            close()
            // Back square (offset).
            moveTo(11f, 8.5f)
            horizontalLineTo(17f)
            quadTo(19f, 8.5f, 19f, 10.5f)
            verticalLineTo(18f)
            quadTo(19f, 20f, 17f, 20f)
            horizontalLineTo(11f)
            quadTo(9f, 20f, 9f, 18f)
            verticalLineTo(10.5f)
            quadTo(9f, 8.5f, 11f, 8.5f)
            close()
        }
    } }

    /** Updates: refresh circle with a gap and a down arrow inside. */
    val updates: ImageVector by lazy { build("AlphaUpdates") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // Refresh circle (quad approximation) with a top-right gap.
            moveTo(15.2f, 4.6f)
            quadTo(11f, 3.2f, 7.6f, 5.6f)
            quadTo(4f, 8f, 3.6f, 12.4f)
            quadTo(3.4f, 16.8f, 6.4f, 19.6f)
            quadTo(9.6f, 22.4f, 14f, 21.4f)
            quadTo(18.2f, 20.4f, 20.2f, 16.6f)
            quadTo(21.8f, 13.4f, 21f, 10.2f)
            // Arrowhead at the gap.
            moveTo(17.8f, 8.6f)
            lineTo(21.2f, 10f)
            lineTo(19f, 13.2f)
            // Down arrow in the middle.
            moveTo(12f, 8f)
            lineTo(12f, 15.4f)
            moveTo(8.8f, 12.4f)
            lineTo(12f, 15.6f)
            lineTo(15.2f, 12.4f)
        }
    } }

    /** Account: person silhouette (head + shoulders). */
    val account: ImageVector by lazy { build("AlphaAccount") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // Head.
            moveTo(12f, 4.5f)
            quadTo(15f, 4.5f, 15f, 7.5f)
            quadTo(15f, 10.5f, 12f, 10.5f)
            quadTo(9f, 10.5f, 9f, 7.5f)
            quadTo(9f, 4.5f, 12f, 4.5f)
            // Shoulders.
            moveTo(4.5f, 20f)
            quadTo(4.5f, 14.5f, 12f, 14.5f)
            quadTo(19.5f, 14.5f, 19.5f, 20f)
        }
    } }

    private fun build(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()
}
