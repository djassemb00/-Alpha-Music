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

    /** Outline triangle carrying the alpha node dot. */
    val play: ImageVector by lazy { build("AlphaPlay") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(8.5f, 5.8f)
            lineTo(18.6f, 12f)
            lineTo(8.5f, 18.2f)
            close()
            moveTo(13.3f, 12f)
            arcTo(1f, 1f, 0f, true, true, 11.3f, 12f)
            arcTo(1f, 1f, 0f, true, true, 13.3f, 12f)
        }
    } }

    /** Two rounded bars. */
    val pause: ImageVector by lazy { build("AlphaPause") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(9.5f, 5.5f)
            lineTo(9.5f, 18.5f)
            moveTo(14.5f, 5.5f)
            lineTo(14.5f, 18.5f)
        }
    } }

    /** Skip next: outline triangle with node dot + bar. */
    val skipNext: ImageVector by lazy { build("AlphaSkipNext") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(6.5f, 5.8f)
            lineTo(15.5f, 12f)
            lineTo(6.5f, 18.2f)
            close()
            moveTo(18.5f, 5.8f)
            lineTo(18.5f, 18.2f)
            moveTo(11.25f, 12f)
            arcTo(0.95f, 0.95f, 0f, true, true, 9.35f, 12f)
            arcTo(0.95f, 0.95f, 0f, true, true, 11.25f, 12f)
        }
    } }

    /** Skip previous: bar + outline triangle with node dot. */
    val skipPrevious: ImageVector by lazy { build("AlphaSkipPrevious") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(17.5f, 5.8f)
            lineTo(8.5f, 12f)
            lineTo(17.5f, 18.2f)
            close()
            moveTo(5.5f, 5.8f)
            lineTo(5.5f, 18.2f)
            moveTo(14.65f, 12f)
            arcTo(0.95f, 0.95f, 0f, true, true, 12.75f, 12f)
            arcTo(0.95f, 0.95f, 0f, true, true, 14.65f, 12f)
        }
    } }

    /** Shuffle: two crossing ribbons with open arrowheads. */
    val shuffle: ImageVector by lazy { build("AlphaShuffle") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(3.5f, 7f)
            horizontalLineTo(7.5f)
            curveTo(11.5f, 7f, 12.5f, 17f, 16.5f, 17f)
            horizontalLineTo(19.3f)
            moveTo(3.5f, 17f)
            horizontalLineTo(7.5f)
            curveTo(11.5f, 17f, 12.5f, 7f, 16.5f, 7f)
            horizontalLineTo(19.3f)
            moveTo(17.3f, 4.9f)
            lineTo(20.4f, 7f)
            lineTo(17.3f, 9.1f)
            moveTo(17.3f, 14.9f)
            lineTo(20.4f, 17f)
            lineTo(17.3f, 19.1f)
        }
    } }

    /** Repeat: open rounded loop with two arrowheads. */
    val repeat: ImageVector by lazy { build("AlphaRepeat") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(6.5f, 13.5f)
            verticalLineTo(11.5f)
            arcTo(3.5f, 3.5f, 0f, false, true, 10f, 8f)
            horizontalLineTo(16.3f)
            moveTo(14.3f, 5.8f)
            lineTo(16.8f, 8f)
            lineTo(14.3f, 10.2f)
            moveTo(17.5f, 10.5f)
            verticalLineTo(12.5f)
            arcTo(3.5f, 3.5f, 0f, false, true, 14f, 16f)
            horizontalLineTo(7.7f)
            moveTo(9.7f, 13.8f)
            lineTo(7.2f, 16f)
            lineTo(9.7f, 18.2f)
        }
    } }

    /** Repeat one: loop with a numeral one. */
    val repeatOne: ImageVector by lazy { build("AlphaRepeatOne") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(6.5f, 13.5f)
            verticalLineTo(11.5f)
            arcTo(3.5f, 3.5f, 0f, false, true, 10f, 8f)
            horizontalLineTo(16.3f)
            moveTo(14.3f, 5.8f)
            lineTo(16.8f, 8f)
            lineTo(14.3f, 10.2f)
            moveTo(17.5f, 10.5f)
            verticalLineTo(12.5f)
            arcTo(3.5f, 3.5f, 0f, false, true, 14f, 16f)
            horizontalLineTo(7.7f)
            moveTo(9.7f, 13.8f)
            lineTo(7.2f, 16f)
            lineTo(9.7f, 18.2f)
            moveTo(10.4f, 14.8f)
            horizontalLineTo(14f)
            moveTo(12.2f, 14.8f)
            verticalLineTo(9.8f)
            lineTo(10.9f, 11f)
        }
    } }

    /** Bulleted rows with a trailing eighth note. */
    val playlists: ImageVector by lazy { build("AlphaPlaylists") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(5.7f, 7.5f)
            arcTo(1.2f, 1.2f, 0f, true, true, 3.3f, 7.5f)
            arcTo(1.2f, 1.2f, 0f, true, true, 5.7f, 7.5f)
            moveTo(8f, 7.5f)
            horizontalLineTo(14f)
            moveTo(5.7f, 13f)
            arcTo(1.2f, 1.2f, 0f, true, true, 3.3f, 13f)
            arcTo(1.2f, 1.2f, 0f, true, true, 5.7f, 13f)
            moveTo(8f, 13f)
            horizontalLineTo(12.5f)
            moveTo(17.5f, 6.5f)
            verticalLineTo(17.5f)
            moveTo(17.7f, 17.5f)
            arcTo(1.7f, 1.7f, 0f, true, true, 14.3f, 17.5f)
            arcTo(1.7f, 1.7f, 0f, true, true, 17.7f, 17.5f)
        }
    } }

    /** Performer silhouette beside an eighth note. */
    val artists: ImageVector by lazy { build("AlphaArtists") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12.5f, 7.8f)
            arcTo(3f, 3f, 0f, true, true, 6.5f, 7.8f)
            arcTo(3f, 3f, 0f, true, true, 12.5f, 7.8f)
            moveTo(3.8f, 19.5f)
            curveTo(3.8f, 14.8f, 6.3f, 13f, 9.5f, 13f)
            curveTo(12.7f, 13f, 15.2f, 14.8f, 15.2f, 19.5f)
            moveTo(19.5f, 8f)
            verticalLineTo(17.5f)
            moveTo(19.5f, 17.5f)
            arcTo(1.6f, 1.6f, 0f, true, true, 16.3f, 17.5f)
            arcTo(1.6f, 1.6f, 0f, true, true, 19.5f, 17.5f)
        }
    } }

    /** Receiver with antenna, dial and speaker lines. */
    val radio: ImageVector by lazy { build("AlphaRadio") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(4f, 11f)
            arcTo(1.5f, 1.5f, 0f, false, true, 5.5f, 9.5f)
            horizontalLineTo(18.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 20f, 11f)
            verticalLineTo(18.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 20f)
            horizontalLineTo(5.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 4f, 18.5f)
            close()
            moveTo(14.5f, 9.5f)
            lineTo(18.3f, 4.7f)
            moveTo(19.4f, 3.6f)
            arcTo(1.1f, 1.1f, 0f, true, true, 17.2f, 3.6f)
            arcTo(1.1f, 1.1f, 0f, true, true, 19.4f, 3.6f)
            moveTo(18.5f, 14.7f)
            arcTo(2f, 2f, 0f, true, true, 14.5f, 14.7f)
            arcTo(2f, 2f, 0f, true, true, 18.5f, 14.7f)
            moveTo(7f, 13f)
            horizontalLineTo(12f)
            moveTo(7f, 16f)
            horizontalLineTo(12f)
        }
    } }

    /** Studio microphone on its stand. */
    val podcasts: ImageVector by lazy { build("AlphaPodcasts") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(9.5f, 12f)
            verticalLineTo(8.5f)
            arcTo(2.5f, 2.5f, 0f, false, true, 14.5f, 8.5f)
            verticalLineTo(12f)
            arcTo(2.5f, 2.5f, 0f, false, true, 9.5f, 12f)
            close()
            moveTo(12f, 14.5f)
            verticalLineTo(18.5f)
            moveTo(8.5f, 18.5f)
            horizontalLineTo(15.5f)
        }
    } }

    /** Two beamed eighth notes playing together. */
    val jam: ImageVector by lazy { build("AlphaJam") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(9f, 6.5f)
            verticalLineTo(17.5f)
            moveTo(16f, 8f)
            verticalLineTo(18.5f)
            moveTo(9f, 6.5f)
            lineTo(16f, 8f)
            moveTo(9.2f, 17.5f)
            arcTo(2f, 2f, 0f, true, true, 5.2f, 17.5f)
            arcTo(2f, 2f, 0f, true, true, 9.2f, 17.5f)
            moveTo(16.2f, 18.5f)
            arcTo(2f, 2f, 0f, true, true, 12.2f, 18.5f)
            arcTo(2f, 2f, 0f, true, true, 16.2f, 18.5f)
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
