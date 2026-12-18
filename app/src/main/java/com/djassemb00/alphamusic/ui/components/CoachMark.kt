package com.djassemb00.alphamusic.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.djassemb00.alphamusic.AlphaMusicApp
import com.djassemb00.alphamusic.R
import kotlinx.coroutines.flow.MutableStateFlow

/** Where the hint bubble sits relative to the wrapped target. */
enum class CoachSide { Top, Bottom, Start, End }

private enum class ArrowAt { Top, Bottom, Start, End }

/**
 * One hint at a time app-wide (R56): the id currently allowed to render
 * its popup. Hints claim this gate atomically when it is free and
 * release it on dismissal or when their target leaves composition, so
 * coach marks appear one after another instead of all at once.
 */
private val activeCoach = MutableStateFlow<String?>(null)

private fun claimCoach(id: String): Boolean = activeCoach.compareAndSet(null, id)

private fun releaseCoach(id: String) {
    activeCoach.compareAndSet(id, null)
}

/**
 * R53 — first-use coach mark. Wraps a target composable and shows a short
 * explanatory bubble with an arrow aimed at it the first time [id] is
 * encountered. Hints are shown one after another: only the id holding
 * the global gate renders its bubble, and the next unseen hint claims
 * the gate as soon as the current one is dismissed. Tapping the bubble records the hint permanently, so it
 * never reappears (one SharedPreferences set, keyed by hint id).
 */
@Composable
fun CoachMark(
    id: String,
    text: String,
    side: CoachSide,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val settings = (LocalContext.current.applicationContext as AlphaMusicApp)
        .container.settingsRepository
    val seen by settings.seenCoachMarks.collectAsState()
    val active by activeCoach.collectAsState()
    val gapPx = with(LocalDensity.current) { 10.dp.roundToPx() }
    // Take the turn when the gate is free and this hint is still unseen;
    // hand it back on dismiss (or if it was already dismissed earlier).
    LaunchedEffect(id) {
        snapshotFlow { active to (id in seen) }
            .collect { (current, alreadySeen) ->
                if (alreadySeen) {
                    releaseCoach(id)
                } else if (current == null) {
                    claimCoach(id)
                }
            }
    }
    // Never keep the gate after this target is gone.
    DisposableEffect(id) {
        onDispose { releaseCoach(id) }
    }
    Box(modifier = modifier) {
        content()
        if (id !in seen && active == id) {
            val dismiss = {
                settings.markCoachMarkSeen(id)
                releaseCoach(id)
            }
            when (side) {
                CoachSide.Bottom -> Popup(
                    alignment = Alignment.BottomCenter,
                    offset = IntOffset(0, gapPx),
                    onDismissRequest = dismiss,
                ) { HintBubble(text, ArrowAt.Top, dismiss) }
                CoachSide.Top -> Popup(
                    alignment = Alignment.TopCenter,
                    offset = IntOffset(0, -gapPx),
                    onDismissRequest = dismiss,
                ) { HintBubble(text, ArrowAt.Bottom, dismiss) }
                CoachSide.Start -> Popup(
                    alignment = Alignment.CenterStart,
                    onDismissRequest = dismiss,
                ) { HintBubble(text, ArrowAt.End, dismiss) }
                CoachSide.End -> Popup(
                    alignment = Alignment.CenterEnd,
                    onDismissRequest = dismiss,
                ) { HintBubble(text, ArrowAt.Start, dismiss) }
            }
        }
    }
}

@Composable
private fun HintBubble(text: String, arrowAt: ArrowAt, onDismiss: () -> Unit) {
    val bubbleColor = MaterialTheme.colorScheme.primaryContainer
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onDismiss),
    ) {
        if (arrowAt == ArrowAt.Top) {
            HintArrow(up = true, color = bubbleColor)
        }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = bubbleColor,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shadowElevation = 6.dp,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .widthIn(max = 272.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = "✓",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (arrowAt == ArrowAt.Bottom) {
            HintArrow(up = false, color = bubbleColor)
        }
    }
}

/** Small triangle pointing at the wrapped target, matching the bubble color. */
@Composable
private fun HintArrow(up: Boolean, color: androidx.compose.ui.graphics.Color) {
    Canvas(modifier = Modifier.size(width = 18.dp, height = 9.dp)) {
        val path = Path().apply {
            if (up) {
                moveTo(size.width / 2f, 0f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
            } else {
                moveTo(size.width / 2f, size.height)
                lineTo(size.width, 0f)
                lineTo(0f, 0f)
            }
            close()
        }
        drawPath(path = path, color = color)
    }
}
