package com.djassemb00.alphamusic.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.data.model.LiveSong

/**
 * Horizontal carousel of online (live) songs — shared by the home screen
 * and the live (streams) page so both use one card style.
 */
@Composable
fun LiveCarousel(
    songs: List<LiveSong>,
    onClick: (LiveSong) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(songs.take(15), key = { "live-${it.id}" }) { song ->
            CarouselCard(
                artworkUri = song.artworkUrl,
                title = song.title,
                subtitle = song.artist,
                onClick = { onClick(song) },
            )
        }
    }
}

/** One artwork card in a horizontal carousel (130dp, title + subtitle). */
@Composable
fun CarouselCard(
    artworkUri: Any?,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(130.dp)
            .clickable(onClick = onClick),
    ) {
        Artwork(artworkUri = artworkUri, size = 130)
        Spacer(Modifier.height(6.dp))
        Text(
            text = title.ifBlank { "—" },
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = subtitle.ifBlank { "—" },
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
