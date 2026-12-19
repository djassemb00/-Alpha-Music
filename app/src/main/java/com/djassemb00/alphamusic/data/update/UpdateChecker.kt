package com.djassemb00.alphamusic.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.djassemb00.alphamusic.data.repository.SettingsRepository
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * R58/R59 — Vivi-style self-update from the project's GitHub releases.
 *
 * Queries `releases/latest`, compares the newest APK asset's upload
 * time with the install time, copies it to the cache directory and
 * hands it to the system installer through the FileProvider. Checked
 * on app start (at most once a day) and on demand from Settings.
 * (R59 removed the optional Google Drive folder source.)
 */
object UpdateChecker {

    data class Found(
        val uri: Uri,
        val name: String,
        val lastModified: Long,
        val notes: String? = null,
    )

    /** Newest undismissed update; drives the rail badge. */
    val pending = MutableStateFlow<Found?>(null)

    /** True while the install dialog is on screen (rail/settings open it). */
    val dialogOpen = MutableStateFlow(false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private const val RELEASES_LATEST =
        "https://api.github.com/repos/djassemb00/-Alpha-Music/releases/latest"
    private const val APK_NAME = "AlphaMusic.apk"

    /**
     * Newest release APK straight from GitHub (Vivi-style self-update):
     * compares the asset's updated_at with the install time, so no
     * version parsing is needed and re-installs never re-prompt.
     */
    fun findRemoteLatest(context: Context): Found? = runCatching {
        val conn = URL(RELEASES_LATEST).openConnection() as HttpURLConnection
        conn.connectTimeout = 8_000
        conn.readTimeout = 8_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        val body = conn.inputStream.use { it.bufferedReader().readText() }
        conn.disconnect()
        val assets = JSONObject(body).getJSONArray("assets")
        var url: String? = null
        var name = APK_NAME
        var updated = 0L
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val assetName = asset.optString("name")
            if (assetName.endsWith(".apk", ignoreCase = true)) {
                val at = parseIso(asset.optString("updated_at"))
                if (at > updated) {
                    updated = at
                    url = asset.optString("browser_download_url")
                    name = assetName
                }
            }
        }
        val target = url ?: return null
        val notes = JSONObject(body).optString("body")
            .trim().take(800).ifBlank { null }
        val installedAt = context.packageManager
            .getPackageInfo(context.packageName, 0).lastUpdateTime
        if (updated > installedAt) Found(Uri.parse(target), name, updated, notes) else null
    }.getOrNull()

    private fun parseIso(text: String): Long = runCatching {
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
            .parse(text)?.time ?: 0L
    }.getOrDefault(0L)

    /** Manual check from Settings; true when a newer APK was found. */
    suspend fun checkNow(context: Context, settings: SettingsRepository): Boolean {
        settings.setUpdateLastCheck(System.currentTimeMillis())
        val found = withContext(Dispatchers.IO) { findRemoteLatest(context) }
        pending.value = found
        // Manual checks open the dialog; the silent start-up check only
        // badges the rail entry (R60).
        if (found != null) dialogOpen.value = true
        return found != null
    }

    /** Auto check on app start, at most once every24 hours. */
    fun checkIfDue(context: Context, settings: SettingsRepository) {
        val age = System.currentTimeMillis() - settings.updateLastCheck.value
        if (age < 24L * 60 * 60 * 1000) return
        settings.setUpdateLastCheck(System.currentTimeMillis())
        scope.launch { pending.value = findRemoteLatest(context) }
    }

    /** Download + install off the main thread. */
    fun installAsync(context: Context, found: Found) {
        scope.launch { install(context, found) }
    }

    /** Copies the APK into cache and opens the system installer. */
    fun install(context: Context, found: Found): Boolean = runCatching {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val out = File(dir, found.name)
        val source = when (found.uri.scheme) {
            "content", "file" -> context.contentResolver.openInputStream(found.uri)
            else -> URL(found.uri.toString()).openStream()
        }
        source?.use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        } ?: return false
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            out,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
