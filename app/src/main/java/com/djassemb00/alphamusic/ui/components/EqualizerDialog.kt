package com.djassemb00.alphamusic.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.playback.EqualizerManager

/**
 * In-app equalizer: enable toggle, system presets and per-band sliders.
 */
@Composable
fun EqualizerDialog(onDismiss: () -> Unit) {
    val state by EqualizerManager.state.collectAsState()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.equalizer)) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.eq_enable),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = state.enabled,
                        onCheckedChange = { EqualizerManager.setEnabled(it) },
                        enabled = state.available,
                    )
                }

                if (!state.available) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.eq_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (state.enabled) {
                    if (state.presetNames.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                            items(state.presetNames.size) { index ->
                                FilterChip(
                                    selected = state.activePreset == index,
                                    onClick = { EqualizerManager.setPreset(index) },
                                    label = { Text(state.presetNames[index]) },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        state.bands.forEach { band ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = band.freqLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(56.dp),
                                )
                                val min = band.minLevel
                                val max = if (band.maxLevel > min) band.maxLevel else min + 1
                                Slider(
                                    value = band.level.toFloat().coerceIn(min.toFloat(), max.toFloat()),
                                    onValueChange = {
                                        EqualizerManager.setBandLevel(band.index, it.toInt())
                                    },
                                    valueRange = min.toFloat()..max.toFloat(),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.eq_width),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(56.dp),
                            )
                            Slider(
                                value = state.width.toFloat(),
                                onValueChange = { EqualizerManager.setWidth(it.toInt()) },
                                valueRange = 0f..2000f,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${state.width / 10}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
