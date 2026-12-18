package com.djassemb00.alphamusic.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.analysis.RecognitionService
import com.djassemb00.alphamusic.data.analysis.RecognitionTier
import com.djassemb00.alphamusic.data.db.SongAnalysisEntity
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.viewmodel.LibraryViewModel

/**
 * Analysis + rename tools (R21): runs the local analysis pass, lists
 * recognition suggestions with confidence tiers, applies or undoes
 * renames one by one or in batch, and explains restricted files.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryToolsScreen(
    library: LibraryViewModel,
    onBack: () -> Unit,
    onOpenFolders: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val running by library.analysisRunning.collectAsState()
    val counts by library.analysisCounts.collectAsState()
    val suggestions by library.suggestions.collectAsState()
    val renamed by library.renamedSongs.collectAsState()
    val allSongs by library.songs.collectAsState()
    val songById = remember(allSongs) { allSongs.associateBy { it.id } }
    val hasHigh = suggestions.any {
        it.confidence >= RecognitionService.HIGH_THRESHOLD
    }
    var dupScanned by remember { mutableStateOf(false) }
    var toolsTab by remember { mutableStateOf(0) }
    val toolsTabs = listOf(
        stringResource(R.string.tools_tab_analyze),
        stringResource(R.string.tools_tab_organize),
        stringResource(R.string.backup_section),
        stringResource(R.string.more),
    )
    var dupGroups by remember { mutableStateOf(emptyList<List<Song>>()) }
    var genres by remember { mutableStateOf(emptyList<String>()) }
    var selectedGenre by remember { mutableStateOf<String?>(null) }
    var genreSongs by remember { mutableStateOf(emptyList<Song>()) }
    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) {
        dupGroups = library.findDuplicatesAdvanced()
    }

    LaunchedEffect(Unit) { library.refreshRenameLists() }
    LaunchedEffect(allSongs) { genres = library.knownGenres() }
    LaunchedEffect(selectedGenre) {
        genreSongs = selectedGenre?.let { library.songsInGenre(it) }
            ?: emptyList()
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tools_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.previous),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                toolsTabs.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = toolsTab == index,
                        onClick = { toolsTab = index },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = toolsTabs.size,
                        ),
                    ) {
                        Text(label)
                    }
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
            if (toolsTab == 0) {
            // --- Analysis pass ------------------------------------------------
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.analyze_all),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (running || counts.total > 0) {
                                stringResource(
                                    R.string.analysis_progress,
                                    counts.analyzed,
                                    counts.recognized,
                                    counts.skipped,
                                )
                            } else {
                                stringResource(R.string.analysis_idle)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (running) {
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { library.startAnalysis() },
                            enabled = !running,
                        ) {
                            Text(stringResource(R.string.analyze_all))
                        }
                    }
                }
            }

            }
            if (toolsTab == 1) {
            // --- Rename suggestions -------------------------------------------
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.rename_suggestions),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (hasHigh) {
                        TextButton(
                            onClick = { library.applyHighConfidence(allSongs) },
                        ) {
                            Text(stringResource(R.string.rename_apply_high))
                        }
                    }
                }
            }
            if (suggestions.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.rename_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(suggestions, key = { it.mediaStoreId }) { row ->
                SuggestionCard(
                    row = row,
                    currentTitle = songById[row.mediaStoreId]?.title
                        ?: row.fileName,
                    currentArtist = songById[row.mediaStoreId]?.artist.orEmpty(),
                    onApply = {
                        songById[row.mediaStoreId]?.let { library.applyRename(it) }
                    },
                )
            }

            // --- Renamed (undo) ------------------------------------------------
            item {
                Text(
                    text = stringResource(R.string.rename_done_section),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (renamed.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.rename_none_done),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(renamed, key = { it.mediaStoreId }) { row ->
                RenamedCard(
                    row = row,
                    currentTitle = songById[row.mediaStoreId]?.title
                        ?: row.bestTitle.orEmpty(),
                    onUndo = {
                        songById[row.mediaStoreId]?.let { library.undoRename(it) }
                    },
                )
            }

            // --- Advanced duplicates (R22) -----------------------------------
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.duplicates_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TextButton(
                        onClick = {
                            dupGroups = library.findDuplicatesAdvanced()
                            dupScanned = true
                        },
                    ) {
                        Text(stringResource(R.string.dup_scan))
                    }
                }
            }
            if (dupScanned && dupGroups.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.duplicates_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (dupGroups.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(
                            R.string.duplicates_summary,
                            dupGroups.size,
                            dupGroups.sumOf { it.size - 1 },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(
                    dupGroups.withIndex().toList(),
                    key = { "dup-${it.index}" },
                ) { (_, group) ->
                    val keeper = group.firstOrNull() ?: return@items
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                text = "${group.size} × ${keeper.title}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(R.string.keep_best),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.height(4.dp))
                            group.forEach { song ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = song.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                        Text(
                                            text = "${song.bitrateKbps} kbps · " +
                                                "${song.sizeBytes / (1024 * 1024)} MB",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            if (group.size > 1) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(
                                        onClick = {
                                            library.removeDuplicateGroups(
                                                listOf(group),
                                            ) { sender ->
                                                if (sender != null) {
                                                    deleteLauncher.launch(
                                                        IntentSenderRequest
                                                            .Builder(sender)
                                                            .build(),
                                                    )
                                                }
                                            }
                                        },
                                    ) {
                                        Text(
                                            stringResource(R.string.duplicates_confirm),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // --- Genre browser (R22) ------------------------------------------
            item {
                Text(
                    text = stringResource(R.string.genres_title),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (genres.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.genres_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(genres, key = { it }) { genre ->
                TextButton(
                    onClick = {
                        selectedGenre =
                            if (selectedGenre == genre) null else genre
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (selectedGenre == genre) "✓ $genre" else genre,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            selectedGenre?.let { genre ->
                items(genreSongs, key = { "g${it.id}" }) { song ->
                    Text(
                        text = if (song.artist.isBlank()) {
                            song.title
                        } else {
                            "${song.title} — ${song.artist}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                    )
                }
            }            }
            if (toolsTab == 2) {
            // --- Full backup (R29) ---------------------------------------------
            item {
                val context = androidx.compose.ui.platform.LocalContext.current
                val exportLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json"),
                ) { uri ->
                    if (uri != null) {
                        library.exportBackup(uri) { lists, favs ->
                            val msg = if (lists < 0) {
                                context.getString(R.string.backup_failed)
                            } else {
                                context.getString(R.string.backup_export_done, lists, favs)
                            }
                            android.widget.Toast
                                .makeText(context, msg, android.widget.Toast.LENGTH_SHORT)
                                .show()
                        }
                    }
                }
                val importLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        library.importBackup(uri) { added, skipped ->
                            val msg = if (added < 0) {
                                context.getString(R.string.backup_failed)
                            } else {
                                context.getString(R.string.backup_import_result, added, skipped)
                            }
                            android.widget.Toast
                                .makeText(context, msg, android.widget.Toast.LENGTH_SHORT)
                                .show()
                        }
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.backup_section),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { exportLauncher.launch("AlphaMusic-backup.json") },
                            ) {
                                Text(stringResource(R.string.backup_export))
                            }
                            TextButton(
                                onClick = {
                                    importLauncher.launch(
                                        arrayOf("application/json", "text/plain"),
                                    )
                                },
                            ) {
                                Text(stringResource(R.string.backup_import))
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        val autoTree by library.autoBackupTree.collectAsState()
                        val autoLast by library.autoBackupLast.collectAsState()
                        val treeLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.OpenDocumentTree(),
                        ) { uri ->
                            if (uri != null) {
                                val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                                runCatching {
                                    context.contentResolver.takePersistableUriPermission(uri, flags)
                                }
                                library.setAutoBackupTree(uri.toString())
                                library.runAutoBackup(uri.toString()) { lists, favs ->
                                    val msg = if (lists < 0) {
                                        context.getString(R.string.backup_failed)
                                    } else {
                                        context.getString(R.string.backup_export_done, lists, favs)
                                    }
                                    android.widget.Toast.makeText(
                                        context, msg, android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        }
                        Text(
                            text = stringResource(R.string.auto_backup_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        val status = stringResource(
                            if (autoTree.isEmpty()) R.string.auto_backup_off
                            else R.string.auto_backup_on,
                        )
                        val lastTxt = if (autoLast > 0) {
                            " — " + context.getString(
                                R.string.auto_backup_last,
                                android.text.format.DateUtils.getRelativeTimeSpanString(autoLast),
                            )
                        } else {
                            ""
                        }
                        Text(
                            text = status + lastTxt,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { treeLauncher.launch(null) }) {
                                Text(
                                    stringResource(
                                        if (autoTree.isEmpty()) R.string.auto_backup_pick
                                        else R.string.auto_backup_change,
                                    ),
                                )
                            }
                            if (autoTree.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        library.runAutoBackup { lists, favs ->
                                            val msg = if (lists < 0) {
                                                context.getString(R.string.backup_failed)
                                            } else {
                                                context.getString(
                                                    R.string.backup_export_done, lists, favs,
                                                )
                                            }
                                            android.widget.Toast.makeText(
                                                context, msg, android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    },
                                ) {
                                    Text(stringResource(R.string.auto_backup_now))
                                }
                                TextButton(onClick = { library.clearAutoBackupTree() }) {
                                    Text(stringResource(R.string.auto_backup_stop))
                                }
                            }
                        }
                        Text(
                            text = stringResource(R.string.auto_backup_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }

            }
            if (toolsTab == 3) {
            // --- Folder browser (R25) ------------------------------------------
            item {
                Surface(
                    onClick = onOpenFolders,
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.browse_folders),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // --- Wake-up alarm (R30) --------------------------------------------
            item {
                val context = androidx.compose.ui.platform.LocalContext.current
                var alarmOn by remember {
                    mutableStateOf(com.djassemb00.alphamusic.alarm.AlarmScheduler.isEnabled(context))
                }
                var alarmMinute by remember {
                    mutableStateOf(com.djassemb00.alphamusic.alarm.AlarmScheduler.minute(context))
                }
                var alarmPlaylistId by remember {
                    mutableStateOf(com.djassemb00.alphamusic.alarm.AlarmScheduler.playlistId(context))
                }
                var showTimePicker by remember { mutableStateOf(false) }
                var showPlaylistPicker by remember { mutableStateOf(false) }
                val playlists by library.playlists.collectAsState()
                val timeLabel = String.format("%02d:%02d", alarmMinute / 60, alarmMinute % 60)
                val playlistLabel = playlists.firstOrNull { it.id == alarmPlaylistId }?.name
                    ?: stringResource(R.string.alarm_playlist)

                if (showTimePicker) {
                    val timeState = androidx.compose.material3.rememberTimePickerState(
                        initialHour = alarmMinute / 60,
                        initialMinute = alarmMinute % 60,
                        is24Hour = true,
                    )
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { showTimePicker = false },
                        title = { Text(stringResource(R.string.alarm_time)) },
                        text = { androidx.compose.material3.TimePicker(state = timeState) },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    alarmMinute = timeState.hour * 60 + timeState.minute
                                    if (alarmOn) {
                                        com.djassemb00.alphamusic.alarm.AlarmScheduler
                                            .set(context, alarmMinute, alarmPlaylistId)
                                        val label = String.format(
                                            "%02d:%02d",
                                            alarmMinute / 60,
                                            alarmMinute % 60,
                                        )
                                        android.widget.Toast.makeText(
                                            context,
                                            context.getString(R.string.alarm_set, label),
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                    showTimePicker = false
                                },
                            ) { Text(stringResource(R.string.save)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showTimePicker = false }) {
                                Text(stringResource(R.string.cancel))
                            }
                        },
                    )
                }

                if (showPlaylistPicker) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { showPlaylistPicker = false },
                        title = { Text(stringResource(R.string.alarm_playlist)) },
                        text = {
                            if (playlists.isEmpty()) {
                                Text(stringResource(R.string.alarm_no_playlists))
                            } else {
                                androidx.compose.foundation.lazy.LazyColumn {
                                    items(playlists, key = { it.id }) { p ->
                                        TextButton(
                                            onClick = {
                                                alarmPlaylistId = p.id
                                                if (alarmOn) {
                                                    com.djassemb00.alphamusic.alarm.AlarmScheduler
                                                        .set(context, alarmMinute, p.id)
                                                }
                                                showPlaylistPicker = false
                                            },
                                        ) { Text(p.name) }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showPlaylistPicker = false }) {
                                Text(stringResource(R.string.cancel))
                            }
                        },
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.alarm_section),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "$timeLabel · $playlistLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            androidx.compose.material3.Switch(
                                checked = alarmOn,
                                onCheckedChange = { enable ->
                                    if (enable &&
                                        !com.djassemb00.alphamusic.alarm.AlarmScheduler
                                            .canExact(context)
                                    ) {
                                        com.djassemb00.alphamusic.alarm.AlarmScheduler
                                            .requestExactPermission(context)
                                        android.widget.Toast.makeText(
                                            context,
                                            context.getString(R.string.alarm_exact_denied),
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    } else if (enable) {
                                        com.djassemb00.alphamusic.alarm.AlarmScheduler
                                            .set(context, alarmMinute, alarmPlaylistId)
                                        alarmOn = true
                                        android.widget.Toast.makeText(
                                            context,
                                            context.getString(R.string.alarm_set, timeLabel),
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        com.djassemb00.alphamusic.alarm.AlarmScheduler
                                            .clear(context)
                                        alarmOn = false
                                        android.widget.Toast.makeText(
                                            context,
                                            context.getString(R.string.alarm_cleared),
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { showTimePicker = true }) {
                                Text(stringResource(R.string.alarm_time))
                            }
                            TextButton(onClick = { showPlaylistPicker = true }) {
                                Text(stringResource(R.string.alarm_playlist))
                            }
                        }
                    }
                }
            }

            }

        }
        }
    }
}

/** One suggestion: current vs proposed names, tier badge, apply action. */
@Composable
private fun SuggestionCard(
    row: SongAnalysisEntity,
    currentTitle: String,
    currentArtist: String,
    onApply: () -> Unit,
) {
    val tier = RecognitionService.tierFor(row.confidence.toInt())
    val tierRes = when (tier) {
        RecognitionTier.HIGH -> R.string.tier_high
        RecognitionTier.MEDIUM -> R.string.tier_medium
        RecognitionTier.LOW -> R.string.tier_low
    }
    val badgeColor = when (tier) {
        RecognitionTier.HIGH -> MaterialTheme.colorScheme.primaryContainer
        RecognitionTier.MEDIUM -> MaterialTheme.colorScheme.tertiaryContainer
        RecognitionTier.LOW -> MaterialTheme.colorScheme.surfaceVariant
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Surface(shape = MaterialTheme.shapes.small, color = badgeColor) {
                Text(
                    text = "${stringResource(tierRes)} · " +
                        "${row.confidence.toInt()}/14",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(
                        horizontal = 8.dp,
                        vertical = 2.dp,
                    ),
                )
            }
            if (row.status == 3) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.rename_restricted),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.rename_current),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (currentArtist.isBlank()) {
                    currentTitle
                } else {
                    "$currentTitle — $currentArtist"
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.rename_proposed),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = listOfNotNull(
                    row.bestTitle,
                    row.bestArtist?.takeIf { it.isNotBlank() },
                ).joinToString(" — "),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onApply) {
                    Text(stringResource(R.string.rename_apply))
                }
            }
        }
    }
}

/** An applied rename with its undo action. */
@Composable
private fun RenamedCard(
    row: SongAnalysisEntity,
    currentTitle: String,
    onUndo: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = "${row.prevTitle ?: ""} → $currentTitle",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onUndo) {
                    Text(stringResource(R.string.rename_undo))
                }
            }
        }
    }
}
