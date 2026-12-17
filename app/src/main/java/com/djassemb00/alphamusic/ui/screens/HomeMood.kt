package com.djassemb00.alphamusic.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WifiOff
import com.djassemb00.alphamusic.data.analysis.DaylistGenerator
import com.djassemb00.alphamusic.ui.components.DaylistCard
import com.djassemb00.alphamusic.ui.icons.AlphaIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.db.PlaylistWithCount
import com.djassemb00.alphamusic.data.model.LiveSong
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.data.model.toSong
import com.djassemb00.alphamusic.playback.PlaybackUiState
import com.djassemb00.alphamusic.ui.components.Artwork
import com.djassemb00.alphamusic.ui.components.CarouselCard
import com.djassemb00.alphamusic.ui.components.EmptyState
import com.djassemb00.alphamusic.ui.components.LiveCarousel
import com.djassemb00.alphamusic.ui.components.LiveSongRowWithMenu
import com.djassemb00.alphamusic.ui.components.SongRowWithMenu
import com.djassemb00.alphamusic.util.audioPermission
import com.djassemb00.alphamusic.util.filterOffline
import com.djassemb00.alphamusic.util.hasAudioPermission
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel
import java.time.LocalTime

/** Mood filter chips shown above the songs list. */
enum class Mood(@StringRes val labelRes: Int) {
    ALL(R.string.filter_all),
    LIGHT(R.string.filter_light),
    ENERGETIC(R.string.filter_energetic),
    CALM(R.string.filter_calm),
}

// Genre keywords (MediaStore genre names are usually English, sometimes Arabic).
private val CALM_KEYS = listOf(
    "classical", "ambient", "soundtrack", "lounge", "jazz", "instrumental",
    "new age", "chill", "relax", "sleep", "piano", "كلاسيك", "هادئ", "أكواستيك",
)
private val ENERGETIC_KEYS = listOf(
    "rock", "metal", "electronic", "dance", "techno", "house", "hip hop",
    "hip-hop", "rap", "punk", "edm", "drum", "heavy", "روك", "إلكتروني", "حماسي",
)
private val LIGHT_KEYS = listOf(
    "pop", "folk", "country", "indie", "acoustic", "soul", "funk", "reggae",
    "latin", "world", "خفيف", "بوب", "شعبي",
)

/** Sort orders available from the home screen's top bar. */
enum class SortMode(@StringRes val labelRes: Int) {
    DEFAULT(R.string.sort_default),
    TITLE(R.string.sort_title),
    ARTIST(R.string.sort_artist),
    DURATION(R.string.sort_duration),
    DATE_ADDED(R.string.sort_date_added),
    ALBUM(R.string.sort_album),
    TRACK(R.string.sort_track),
    BITRATE(R.string.sort_bitrate),
}

/**
 * Assigns a song to exactly one mood bucket: genre tags when available,
 * otherwise a duration-based partition so the chips always return results.
 */
fun moodBucket(song: Song): Mood {
    val genres = song.genres.joinToString(" ").lowercase()
    if (genres.isNotBlank()) {
        if (CALM_KEYS.any { genres.contains(it) }) return Mood.CALM
        if (ENERGETIC_KEYS.any { genres.contains(it) }) return Mood.ENERGETIC
        if (LIGHT_KEYS.any { genres.contains(it) }) return Mood.LIGHT
    }
    return when {
        song.durationMs <= 210_000L -> Mood.LIGHT      // up to 3:30
        song.durationMs >= 300_000L -> Mood.ENERGETIC  // 5:00 and longer
        else -> Mood.CALM
    }
}

@Composable
fun MoodChipsRow(
    selected: Mood,
    onSelect: (Mood) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Mood.entries.forEach { mood ->
            FilterChip(
                selected = mood == selected,
                onClick = { onSelect(mood) },
                label = { Text(stringResource(mood.labelRes)) },
            )
        }
    }
}
