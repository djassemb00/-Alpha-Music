package com.djassemb00.alphamusic.ui.screens

import com.djassemb00.alphamusic.data.update.UpdateChecker
import com.djassemb00.alphamusic.ui.components.CoachMark
import com.djassemb00.alphamusic.ui.components.CoachSide
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.repository.SettingsRepository
import com.djassemb00.alphamusic.data.repository.SyncRepository

/**
 * App settings: theme mode (system / light / dark), the dynamic album-art
 * color effect, and an about section.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: SettingsRepository,
    onOpenTools: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val themeMode by settings.themeMode.collectAsState()
    val dynamicColors by settings.dynamicColors.collectAsState()
    val crossfadeMs by settings.crossfadeMs.collectAsState()
    val gaplessEnabled by settings.gaplessEnabled.collectAsState()
    val showRemainingTime by settings.showRemainingTime.collectAsState()
    val accentHex by settings.accentColor.collectAsState()
    val nightEnabled by settings.nightScheduleEnabled.collectAsState()
    val nightStartMin by settings.nightStartMin.collectAsState()
    val nightEndMin by settings.nightEndMin.collectAsState()
    val wifiOnlyDownloads by settings.wifiOnlyDownloads.collectAsState()
    val autoAnalyze by settings.autoAnalyze.collectAsState()
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val version = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "—"
        }.getOrDefault("—")
    }

    var settingsTab by remember { mutableStateOf(0) }
    val settingsTabs = listOf(
        stringResource(R.string.appearance),
        stringResource(R.string.settings_tab_playback),
        stringResource(R.string.settings_tab_app),
        stringResource(R.string.settings_tab_about),
    )

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_settings)) }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth(),
            ) {
                settingsTabs.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = settingsTab == index,
                        onClick = { settingsTab = index },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = settingsTabs.size,
                        ),
                    ) {
                        Text(label)
                    }
                }
            }

            when (settingsTab) {
                0 -> {

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeChip(
                    label = stringResource(R.string.theme_system),
                    selected = themeMode == SettingsRepository.MODE_SYSTEM,
                    onClick = { settings.setThemeMode(SettingsRepository.MODE_SYSTEM) },
                )
                ThemeChip(
                    label = stringResource(R.string.theme_light),
                    selected = themeMode == SettingsRepository.MODE_LIGHT,
                    onClick = { settings.setThemeMode(SettingsRepository.MODE_LIGHT) },
                )
                ThemeChip(
                    label = stringResource(R.string.theme_dark),
                    selected = themeMode == SettingsRepository.MODE_DARK,
                    onClick = { settings.setThemeMode(SettingsRepository.MODE_DARK) },
                )
                ThemeChip(
                    label = stringResource(R.string.theme_amoled),
                    selected = themeMode == SettingsRepository.MODE_AMOLED,
                    onClick = { settings.setThemeMode(SettingsRepository.MODE_AMOLED) },
                )
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.dynamic_colors),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.dynamic_colors_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.padding(4.dp))
                    Switch(
                        checked = dynamicColors,
                        onCheckedChange = settings::setDynamicColors,
                    )
                }
            }

            SectionLabel(stringResource(R.string.accent_color))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // First chip = auto (dynamic artwork color, then brand).
                listOf(
                    "", "5B3DF5", "E91E63", "F44336", "FF9800",
                    "4CAF50", "00BFA6", "2196F3", "9C27B0",
                ).forEach { hex ->
                    val selected = accentHex.equals(hex, ignoreCase = true)
                    Surface(
                        shape = CircleShape,
                        color = if (hex.isEmpty()) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            androidx.compose.ui.graphics.Color(
                                android.graphics.Color.parseColor("#$hex"),
                            )
                        },
                        modifier = Modifier
                            .size(32.dp)
                            .border(
                                width = 2.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                },
                                shape = CircleShape,
                            )
                            .clickable { settings.setAccentColor(hex) },
                    ) {}
                }
            }

                }
                1 -> {
            SectionLabel(stringResource(R.string.crossfade))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 2_000, 5_000, 8_000).forEach { ms ->
                    ThemeChip(
                        label = if (ms == 0) {
                            stringResource(R.string.crossfade_off)
                        } else {
                            "${ms / 1000}s"
                        },
                        selected = crossfadeMs == ms,
                        onClick = { settings.setCrossfadeMs(ms) },
                    )
                }
            }
            Text(
                text = stringResource(R.string.crossfade_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionLabel(stringResource(R.string.gapless))
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.gapless),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.gapless_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.padding(4.dp))
                    Switch(
                        checked = gaplessEnabled,
                        onCheckedChange = settings::setGaplessEnabled,
                    )
                }
            }

            SectionLabel(stringResource(R.string.night_schedule))
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.night_schedule),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (nightEnabled) {
                                "${fmtMinutes(nightStartMin)} – ${fmtMinutes(nightEndMin)}"
                            } else {
                                stringResource(R.string.night_schedule_desc)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.padding(4.dp))
                    Switch(
                        checked = nightEnabled,
                        onCheckedChange = settings::setNightScheduleEnabled,
                    )
                }
            }
            if (nightEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showStartPicker = true }) {
                        Text(
                            text = "${stringResource(R.string.night_from)} " +
                                fmtMinutes(nightStartMin),
                        )
                    }
                    TextButton(onClick = { showEndPicker = true }) {
                        Text(
                            text = "${stringResource(R.string.night_to)} " +
                                fmtMinutes(nightEndMin),
                        )
                    }
                }
            }

            if (showStartPicker) {
                NightTimePicker(
                    initialHour = nightStartMin / 60,
                    initialMinute = nightStartMin % 60,
                    onConfirm = { h, m -> settings.setNightStartMin(h * 60 + m) },
                    onDismiss = { showStartPicker = false },
                )
            }
            if (showEndPicker) {
                NightTimePicker(
                    initialHour = nightEndMin / 60,
                    initialMinute = nightEndMin % 60,
                    onConfirm = { h, m -> settings.setNightEndMin(h * 60 + m) },
                    onDismiss = { showEndPicker = false },
                )
            }

            Spacer(Modifier.padding(6.dp))
            SectionLabel(stringResource(R.string.gain_section))
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    val gainTenths by settings.gainTenths.collectAsState()
                    Text(
                        text = stringResource(R.string.gain_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = String.format(
                            java.util.Locale.US,
                            "%+.1f dB",
                            gainTenths / 10f,
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    androidx.compose.material3.Slider(
                        value = gainTenths.toFloat(),
                        onValueChange = { settings.setGainTenths(it.toInt()) },
                        valueRange = -60f..60f,
                    )
                }
            }


                }
                2 -> {
            SectionLabel(stringResource(R.string.wifi_only_downloads))
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.wifi_only_downloads),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.wifi_only_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.padding(4.dp))
                    Switch(
                        checked = wifiOnlyDownloads,
                        onCheckedChange = settings::setWifiOnlyDownloads,
                    )
                }
            }

            SectionLabel(stringResource(R.string.tools_title))
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenTools() },
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = 16.dp,
                        vertical = 14.dp,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.tools_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.rename_suggestions),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.remaining_time),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.remaining_time_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.padding(4.dp))
                    Switch(
                        checked = showRemainingTime,
                        onCheckedChange = settings::setShowRemainingTime,
                    )
                }
            }

            SectionLabel(stringResource(R.string.auto_analyze))
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.auto_analyze),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.auto_analyze_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.padding(4.dp))
                    Switch(
                        checked = autoAnalyze,
                        onCheckedChange = settings::setAutoAnalyze,
                    )
                }
            }

                SectionLabel(stringResource(R.string.notif_actions))
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    val notifShuffle by settings.notifShuffle.collectAsState()
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.notif_shuffle),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(Modifier.padding(4.dp))
                        Switch(
                            checked = notifShuffle,
                            onCheckedChange = settings::setNotifShuffle,
                        )
                    }
                    val notifRepeat by settings.notifRepeat.collectAsState()
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.notif_repeat),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(Modifier.padding(4.dp))
                        Switch(
                            checked = notifRepeat,
                            onCheckedChange = settings::setNotifRepeat,
                        )
                    }
                }
            }

            Spacer(Modifier.padding(6.dp))
            // --- App updates (R58: GitHub self-update; R59: no Drive) ---
            val updateScope = rememberCoroutineScope()
            SectionLabel(stringResource(R.string.updates_section))

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.update_auto_on),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                updateScope.launch {
                                    if (!UpdateChecker.checkNow(context, settings)) {
                                        android.widget.Toast.makeText(
                                            context, R.string.update_none,
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                        ) {
                            Text(stringResource(R.string.update_check))
                        }
                    }
                    Text(
                        text = stringResource(R.string.update_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }

                }
                3 -> {
            SectionLabel(stringResource(R.string.about))

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${stringResource(R.string.version_label)}: $version",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.source_audius),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.source_vivi),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }                }
            }

        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun ThemeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
    )
}

/** Formats minutes-after-midnight as a 24h `HH:mm` label. */
private fun fmtMinutes(totalMinutes: Int): String = String.format(
    java.util.Locale.US,
    "%02d:%02d",
    (totalMinutes / 60) % 24,
    totalMinutes % 60,
)

/** Small 24-hour time picker dialog used by the night schedule (#26). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NightTimePicker(
    initialHour: Int,
    initialMinute: Int,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(state.hour, state.minute)
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
        text = {
            TimePicker(state = state)
        },
    )
}
