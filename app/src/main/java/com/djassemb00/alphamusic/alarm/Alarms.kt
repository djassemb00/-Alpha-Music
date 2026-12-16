package com.djassemb00.alphamusic.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.djassemb00.alphamusic.AlphaMusicApp
import java.util.Calendar
import kotlinx.coroutines.flow.first

/** Daily wake-up alarm (R30): schedule state lives in SharedPreferences
 *  so the boot receiver can restore it without the DataStore pipeline. */
object AlarmScheduler {

    private const val PREFS = "alarm_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_MINUTE = "minute"
    private const val KEY_PLAYLIST = "playlistId"

    /** Default wake time: 07:00. */
    const val DEFAULT_MINUTE = 7 * 60

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, false)

    fun minute(context: Context): Int =
        prefs(context).getInt(KEY_MINUTE, DEFAULT_MINUTE)

    fun playlistId(context: Context): Long =
        prefs(context).getLong(KEY_PLAYLIST, -1L)

    /** Arms (or re-arms) the next daily trigger with the given values. */
    fun set(context: Context, minute: Int, playlistId: Long) {
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, true)
            .putInt(KEY_MINUTE, minute)
            .putLong(KEY_PLAYLIST, playlistId)
            .apply()
        scheduleNext(context)
    }

    fun clear(context: Context) {
        prefs(context).edit().putBoolean(KEY_ENABLED, false).apply()
        cancel(context)
    }

    /** True when exact alarms are allowed (always true below Android 12). */
    fun canExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager(context).canScheduleExactAlarms()

    /** Opens the system screen where the user grants exact-alarm access. */
    fun requestExactPermission(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /** Schedules the next occurrence from the stored preferences. */
    fun scheduleNext(context: Context) {
        if (!isEnabled(context)) return
        if (!canExact(context)) return
        val trigger = nextTrigger(minute(context))
        runCatching {
            alarmManager(context).setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                trigger,
                pendingIntent(context),
            )
        }
    }

    fun cancel(context: Context) {
        runCatching { alarmManager(context).cancel(pendingIntent(context)) }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun alarmManager(context: Context): AlarmManager =
        context.getSystemService(AlarmManager::class.java)

    private fun nextTrigger(minute: Int): Long =
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, minute / 60)
            set(Calendar.MINUTE, minute % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }.timeInMillis

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/**
 * Fires at the wake time: re-arms tomorrow, then connects to the media
 * session and plays the chosen playlist (or favorites/library fallback).
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // Re-arm first — cheap and synchronous.
        AlarmScheduler.scheduleNext(context)

        val app = context.applicationContext as? AlphaMusicApp ?: return
        val container = app.container
        val playlistId = AlarmScheduler.playlistId(context)
        val pending = goAsync()
        val token = SessionToken(context, android.content.ComponentName(context, com.djassemb00.alphamusic.playback.PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                runCatching {
                    val controller = future.get()
                    val items = kotlinx.coroutines.runBlocking {
                        buildQueue(container, playlistId)
                    }
                    if (items.isNotEmpty()) {
                        controller.setMediaItems(items, 0, 0L)
                        controller.prepare()
                        controller.play()
                    }
                }
                MediaController.releaseFuture(future)
                pending.finish()
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private suspend fun buildQueue(
        container: com.djassemb00.alphamusic.di.AppContainer,
        playlistId: Long,
    ): List<MediaItem> {
        // 1) The chosen playlist.
        if (playlistId >= 0) {
            val rows = container.playlistsRepository.songsIn(playlistId).first()
            val items = rows.mapNotNull { row ->
                val uri = row.contentUri.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                MediaItem.Builder()
                    .setUri(uri)
                    .setMediaId(row.mediaId)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(row.title)
                            .setArtist(row.artist)
                            .build(),
                    )
                    .build()
            }
            if (items.isNotEmpty()) return items
        }
        // 2) Favorites.
        val favs = container.favoritesRepository.favorites.first()
        val favItems = favs.mapNotNull { f ->
            val uri = f.contentUri.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            MediaItem.Builder()
                .setUri(uri)
                .setMediaId(f.songId.toString())
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(f.title)
                        .setArtist(f.artist)
                        .build(),
                )
                .build()
        }
        if (favItems.isNotEmpty()) return favItems
        // 3) Any local songs, shuffled.
        return container.musicRepository.observeSongs().first()
            .shuffled()
            .take(50)
            .map { song ->
                MediaItem.Builder()
                    .setUri(song.uri)
                    .setMediaId(song.mediaId)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(song.title)
                            .setArtist(song.artist)
                            .build(),
                    )
                    .build()
            }
    }
}

/** Re-arms the alarm after a reboot (R30). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            AlarmScheduler.scheduleNext(context)
        }
    }
}
