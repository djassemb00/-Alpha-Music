package com.djassemb00.alphamusic.playback

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.djassemb00.alphamusic.R
import com.djassemb00.alphamusic.data.db.AppDownloadEntity
import com.djassemb00.alphamusic.data.db.DownloadDao
import com.djassemb00.alphamusic.util.ConnectivityObserver
import java.io.File
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** UI state of one download, keyed by its stream url. */
sealed interface DownloadState {
    /** Waiting for the serial worker to pick it up. */
    data object Queued : DownloadState

    /** Copying bytes; [percent] is -1 when the server sends no length. */
    data class Downloading(val percent: Int) : DownloadState

    /** Verified (duration > 0), published to MediaStore and recorded. */
    data object Done : DownloadState

    /** Two attempts failed; the partial file was removed. */
    data object Failed : DownloadState
}

/**
 * Serial download queue for offline playback (R14/R15 of the offline
 * plan): one active copy at a time, byte progress as a [StateFlow],
 * MediaStore publish into Music/AlphaMusic with a duration check, Room
 * bookkeeping in `app_downloads`, retry once on failure, cleanup of
 * stale IS_PENDING rows, a progress notification and the bulk-plan
 * helper used by "download playlist" taps.
 */
class OfflineManager(
    private val context: Context,
    private val downloadDao: DownloadDao,
    /** Connectivity probe used for the one-shot reconnect retry (R18). */
    private val connectivity: ConnectivityObserver,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _states = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val states: StateFlow<Map<String, DownloadState>> = _states.asStateFlow()

    private val pending = ArrayDeque<DownloadTask>()

    private val notificationManager: NotificationManager =
        context.getSystemService(NotificationManager::class.java)

    @Volatile
    private var activeJob: Job? = null

    /** Task details kept so failed downloads can be retried (R18). */
    private val lastTasks = HashMap<String, DownloadTask>()

    /** Urls already given their single automatic retry (R18). */
    private val autoRetried = HashSet<String>()

    init {
        // Crash/kill leftovers would otherwise stay invisible-but-pending.
        scope.launch { cleanupStalePending() }
        // One automatic retry wave when the connection comes back (R18).
        scope.launch {
            var wasOnline = connectivity.isOnline.value
            connectivity.isOnline.collect { online ->
                if (online && !wasOnline) retryFailed()
                wasOnline = online
            }
        }
    }

    /**
     * Adds a song to the queue. Returns false when it is already queued
     * or downloading; a previously finished url may be re-downloaded.
     */
    fun enqueue(url: String, title: String, artist: String): Boolean {
        val current = _states.value[url]
        if (current is DownloadState.Queued || current is DownloadState.Downloading) {
            return false
        }
        _states.update { it + (url to DownloadState.Queued) }
        synchronized(pending) {
            lastTasks[url] = DownloadTask(url, title, artist)
            pending.addLast(DownloadTask(url, title, artist))
        }
        pump()
        return true
    }

    /** Drops a waiting task, or aborts and removes the running one. */
    fun cancel(url: String) {
        synchronized(pending) {
            val index = pending.indexOfFirst { it.url == url }
            if (index >= 0) {
                pending.removeAt(index)
                _states.update { it - url }
                return
            }
        }
        if (_states.value[url] is DownloadState.Downloading) {
            activeJob?.cancel()
            _states.update { it - url }
            cancelNotification()
        }
    }

    // ------------------------------------------------------------- worker

    private data class DownloadTask(val url: String, val title: String, val artist: String)

    /** Starts the next queued task when no copy is running. */
    private fun pump() {
        synchronized(pending) {
            if (activeJob?.isActive == true) return
            val task = pending.removeFirstOrNull() ?: return
            activeJob = scope.launch {
                try {
                    downloadWithRetry(task)
                } finally {
                    pump()
                }
            }
        }
    }

    /** Two attempts total, then the url is marked failed. */
    private suspend fun downloadWithRetry(task: DownloadTask) {
        var attempt = 0
        while (true) {
            attempt++
            try {
                downloadOnce(task)
                setState(task.url, DownloadState.Done)
                cancelNotification()
                return
            } catch (cancellation: kotlinx.coroutines.CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (attempt >= 2) {
                    setState(task.url, DownloadState.Failed)
                    cancelNotification()
                    return
                }
                setState(task.url, DownloadState.Queued)
                delay(RETRY_DELAY_MS)
            }
        }
    }

    private suspend fun downloadOnce(task: DownloadTask) {
        val resolver = context.contentResolver
        val name = sanitizeFileName(task.artist, task.title)
        val ext = extensionFor(task.url)
        var inserted: Uri? = null
        var bytes = 0L
        try {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.TITLE, task.title)
                put(MediaStore.Audio.Media.ARTIST, task.artist)
                put(MediaStore.Audio.Media.DISPLAY_NAME, "$name.$ext")
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/$ext")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(
                        MediaStore.Audio.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_MUSIC}/AlphaMusic",
                    )
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                } else {
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                        "AlphaMusic",
                    )
                    dir.mkdirs()
                    put(MediaStore.Audio.Media.DATA, File(dir, "$name.$ext").absolutePath)
                }
            }
            val target = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("insert failed")
            inserted = target

            val connection = URL(task.url).openConnection().apply {
                connectTimeout = 8_000
                readTimeout = 60_000
            }
            val total = connection.contentLengthLong
            connection.getInputStream().use { input ->
                val output = resolver.openOutputStream(target) ?: error("no stream")
                output.use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var read = 0L
                    var lastPublish = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        out.write(buffer, 0, count)
                        read += count
                        if (read - lastPublish >= PROGRESS_STEP_BYTES) {
                            lastPublish = read
                            val percent = percentOf(read, total)
                            setState(task.url, DownloadState.Downloading(percent))
                            notifyProgress(task, percent)
                        }
                    }
                    bytes = read
                    val percent = percentOf(read, total)
                    setState(task.url, DownloadState.Downloading(percent))
                    notifyProgress(task, percent)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(
                    target,
                    ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) },
                    null,
                    null,
                )
            }

            // A zero/absent duration means the copy is unusable — fail it.
            if (queryDuration(resolver, target) <= 0L) error("no duration")

            downloadDao.insert(
                AppDownloadEntity(
                    mediaStoreId = ContentUris.parseId(target),
                    url = task.url,
                    title = task.title,
                    artist = task.artist,
                    sizeBytes = bytes,
                ),
            )
        } catch (error: Throwable) {
            inserted?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
            throw error
        }
    }

    /** State updates never resurrect a key the user canceled. */
    private fun setState(key: String, state: DownloadState) {
        _states.update { current ->
            if (key in current) current + (key to state) else current
        }
    }

    /** Re-queues failed downloads once per url after a reconnect (R18). */
    private fun retryFailed() {
        synchronized(pending) {
            val failedUrls = _states.value
                .filterValues { it is DownloadState.Failed }
                .keys
            failedUrls.forEach { url ->
                val task = lastTasks[url] ?: return@forEach
                if (url in autoRetried) return@forEach
                autoRetried += url
                _states.update { it + (url to DownloadState.Queued) }
                pending.addLast(task)
            }
        }
        pump()
    }

    /**
     * Integrity sweep (R18): removes records whose MediaStore row is
     * gone and returns how many kept files look damaged (duration <= 0).
     */
    suspend fun sweepIntegrity(): Int = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var corrupt = 0
            downloadDao.allIds().forEach { id ->
                val uri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id,
                )
                val info = resolver.query(
                    uri,
                    arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DURATION),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getLong(1) else null
                }
                when (info) {
                    null -> downloadDao.delete(id) // vanished from MediaStore
                    0L -> corrupt++
                    else -> Unit
                }
            }
            corrupt
        }.getOrDefault(0)
    }

    // ------------------------------------------------------- notification

    private fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.downloads_channel),
            NotificationManager.IMPORTANCE_LOW,
        )
        notificationManager.createNotificationChannel(channel)
    }

    /** POST_NOTIFICATIONS is required from Android 13 (requested in MainActivity). */
    private fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun notifyProgress(task: DownloadTask, percent: Int) {
        if (!canNotify()) return
        ensureChannel()
        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(task.title)
            .setOnlyAlertOnce(true)
        if (percent >= 0) {
            builder
                .setContentText(context.getString(R.string.download_progress, percent))
                .setProgress(100, percent, false)
        } else {
            builder.setProgress(0, 0, true)
        }
        notificationManager.notify(NOTIFICATION_ID, builder.build())
    }

    private fun cancelNotification() {
        notificationManager.cancel(NOTIFICATION_ID)
    }

    private fun queryDuration(resolver: android.content.ContentResolver, uri: Uri): Long =
        runCatching {
            resolver.query(
                uri,
                arrayOf(MediaStore.Audio.Media.DURATION),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            } ?: 0L
        }.getOrDefault(0L)

    /** Removes IS_PENDING rows our process left behind by a crash/kill. */
    private fun cleanupStalePending() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        runCatching {
            val resolver = context.contentResolver
            val selection = "${MediaStore.Audio.Media.IS_PENDING}=1 AND " +
                "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?"
            val stale = mutableListOf<Uri>()
            resolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media._ID),
                selection,
                arrayOf("%AlphaMusic%"),
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    stale += ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        cursor.getLong(0),
                    )
                }
            }
            stale.forEach { uri -> runCatching { resolver.delete(uri, null, null) } }
        }
    }

    companion object {
        private const val CHANNEL_ID = "downloads"
        private const val NOTIFICATION_ID = 4100
        private const val RETRY_DELAY_MS = 1_500L
        private const val PROGRESS_STEP_BYTES = 256L * 1024

        /** "Artist - Title" stripped to MediaStore-safe characters. */
        fun sanitizeFileName(artist: String, title: String): String =
            "$artist - $title"
                .replace(Regex("""[^\p{L}\p{N} _-]"""), "")
                .trim()
                .ifBlank { "Audius" }

        /** File extension for a stream url, defaulting to mp3. */
        fun extensionFor(url: String): String =
            url.substringAfterLast('.', "")
                .takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) }
                ?.lowercase()
                ?: "mp3"

        /** 0..100, or -1 when the total length is unknown. */
        fun percentOf(bytesRead: Long, totalBytes: Long): Int =
            if (totalBytes > 0) {
                ((bytesRead * 100) / totalBytes).toInt().coerceIn(0, 100)
            } else {
                -1
            }

        /** Human byte size with a locale-stable format (R14 tests). */
        fun formatSize(bytes: Long): String = when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024 * 1024 ->
                String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
        }

        /**
         * Urls to enqueue for a bulk download, in candidate order: skips
         * what is already queued/running/done, dedupes, honors [cap].
         */
        fun bulkPlan(
            states: Map<String, DownloadState>,
            candidates: List<String>,
            cap: Int,
        ): List<String> {
            val plan = LinkedHashSet<String>()
            for (url in candidates) {
                if (plan.size >= cap) break
                when (states[url]) {
                    DownloadState.Queued,
                    is DownloadState.Downloading,
                    DownloadState.Done,
                    -> continue
                    else -> plan += url
                }
            }
            return plan.toList()
        }
    }
}
