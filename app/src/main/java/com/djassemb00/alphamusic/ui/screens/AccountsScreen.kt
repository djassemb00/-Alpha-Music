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
 * R61 — the Accounts page (rail entry): everything that needs signing
 * in — scrobbling services, the Supabase account with favorites sync,
 * and shortcuts to the account-gated features (shared playlists, Jam).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    settings: SettingsRepository,
    onOpenShared: () -> Unit,
    onOpenJam: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_accounts)) }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // — Scrobbling (ListenBrainz, R34) —
CoachMark(
    id = "coach_scrobble",
    text = stringResource(R.string.coach_scrobble),
    side = CoachSide.Bottom,
) {
            SectionLabel(stringResource(R.string.scrobble_section))
}
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    val lbToken by settings.lbToken.collectAsState()
                    Text(
                        text = stringResource(R.string.scrobble_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    OutlinedTextField(
                        value = lbToken,
                        onValueChange = { settings.setLbToken(it.trim()) },
                        placeholder = { Text("Token") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

                // — Libre.fm (R44) —
                SectionLabel(stringResource(R.string.libre_section))
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        val libreKey by settings.libreSessionKey.collectAsState()
                        val libreUser by settings.libreUsername.collectAsState()
                        var libreBusy by remember { mutableStateOf(false) }
                        var libreMsg by remember { mutableStateOf<String?>(null) }
                        val libreScope = rememberCoroutineScope()
                        Text(
                            text = stringResource(R.string.libre_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        if (libreKey.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.libre_connected, libreUser),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            TextButton(
                                onClick = { settings.setLibreSession("", "") },
                                enabled = !libreBusy,
                            ) { Text(stringResource(R.string.libre_disconnect)) }
                        } else {
                            TextButton(
                                onClick = {
                                    libreScope.launch {
                                        libreBusy = true
                                        libreMsg = null
                                        val token = com.djassemb00.alphamusic.data.repository.LibreFm.requestToken()
                                        if (token == null) {
                                            libreMsg = context.getString(R.string.libre_error)
                                            libreBusy = false
                                            return@launch
                                        }
                                        val uri = android.net.Uri.parse(
                                            com.djassemb00.alphamusic.data.repository.LibreFm.AUTH_PAGE +
                                                "?api_key=" +
                                                com.djassemb00.alphamusic.data.repository.LibreFm.API_KEY +
                                                "&token=$token",
                                        )
                                        context.startActivity(
                                            android.content.Intent(android.content.Intent.ACTION_VIEW, uri),
                                        )
                                        libreMsg = context.getString(R.string.libre_waiting)
                                        var approved: Pair<String, String>? = null
                                        var attempt = 0
                                        while (approved == null && attempt < 90) {
                                            kotlinx.coroutines.delay(2_000)
                                            approved = com.djassemb00.alphamusic.data.repository.LibreFm.requestSession(token)
                                            attempt++
                                        }
                                        libreBusy = false
                                        val done = approved
                                        if (done != null) {
                                            settings.setLibreSession(done.first, done.second)
                                            libreMsg = null
                                        } else {
                                            libreMsg = context.getString(R.string.libre_timeout)
                                        }
                                    }
                                },
                                enabled = !libreBusy,
                            ) { Text(stringResource(R.string.libre_connect)) }
                        }
                        libreMsg?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // — Account (Supabase, R39) —
CoachMark(
    id = "coach_account",
    text = stringResource(R.string.coach_account),
    side = CoachSide.Bottom,
) {
                SectionLabel(stringResource(R.string.account_section))
}
                Text(
                    stringResource(R.string.account_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                val account = remember(context) {
                    (context.applicationContext as com.djassemb00.alphamusic.AlphaMusicApp)
                        .container.accountRepository
                }
                val session by account.session.collectAsState()
                val scope = rememberCoroutineScope()
                var accountEmail by remember { mutableStateOf("") }
                var accountPassword by remember { mutableStateOf("") }
                var accountBusy by remember { mutableStateOf(false) }
                var accountError by remember { mutableStateOf<String?>(null) }
                var syncMsg by remember { mutableStateOf<String?>(null) }
                val syncRepo = remember(context) {
                    (context.applicationContext as com.djassemb00.alphamusic.AlphaMusicApp)
                        .container.syncRepository
                }
                if (session == null) {
                    OutlinedTextField(
                        value = accountEmail,
                        onValueChange = { accountEmail = it },
                        placeholder = { Text(stringResource(R.string.account_email)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = accountPassword,
                        onValueChange = { accountPassword = it },
                        placeholder = { Text(stringResource(R.string.account_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                    ) {
                        TextButton(
                            enabled = !accountBusy &&
                                accountEmail.isNotBlank() &&
                                accountPassword.length >= 6,
                            onClick = {
                                accountBusy = true
                                accountError = null
                                scope.launch {
                                    accountError = account.signIn(
                                        accountEmail,
                                        accountPassword,
                                    )
                                    accountBusy = false
                                }
                            },
                        ) {
                            Text(stringResource(R.string.account_signin))
                        }
                        TextButton(
                            enabled = !accountBusy &&
                                accountEmail.isNotBlank() &&
                                accountPassword.length >= 6,
                            onClick = {
                                accountBusy = true
                                accountError = null
                                scope.launch {
                                    accountError = account.signUp(
                                        accountEmail,
                                        accountPassword,
                                    )
                                    accountBusy = false
                                }
                            },
                        ) {
                            Text(stringResource(R.string.account_signup))
                        }
                        if (accountBusy) {
                            Text(
                                "…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    accountError?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                } else {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "✓ ${session?.email}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = {
                                scope.launch { account.signOut() }
                            }) {
                                Text(stringResource(R.string.account_signout))
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            TextButton(onClick = {
                                syncMsg = null
                                scope.launch {
                                    syncMsg = when (syncRepo.syncFavorites()) {
                                        SyncRepository.Outcome.Ok ->
                                            context.getString(R.string.sync_done)
                                        SyncRepository.Outcome.Error ->
                                            context.getString(R.string.sync_error)
                                    }
                                }
                            }) {
                                Text(stringResource(R.string.sync_now))
                            }
                            syncMsg?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }


            // — Features that require the account (R61) —
            SectionLabel(stringResource(R.string.account_features))
            CoachMark(
                id = "coach_features",
                text = stringResource(R.string.coach_features),
                side = CoachSide.Bottom,
            ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    TextButton(
                        onClick = onOpenShared,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.shared_section))
                    }
                    TextButton(
                        onClick = onOpenJam,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.jam_section))
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
    )
}
