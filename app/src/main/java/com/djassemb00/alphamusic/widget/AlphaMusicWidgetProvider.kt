package com.djassemb00.alphamusic.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.djassemb00.alphamusic.AlphaMusicApp
import com.djassemb00.alphamusic.MainActivity
import com.djassemb00.alphamusic.R

/**
 * Home screen widget (#27): current title plus shuffle / play-pause / next.
 * Play-pause and next talk straight to the in-process [PlayerController];
 * shuffle launches the app with the play-random shortcut action.
 */
class AlphaMusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        render(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        val controller = (context.applicationContext as? AlphaMusicApp)
            ?.container?.playerController
        when (intent.action) {
            ACTION_TOGGLE -> {
                controller?.playPause()
                updateSelf(context)
            }
            ACTION_NEXT -> {
                controller?.next()
                updateSelf(context)
            }
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        const val ACTION_TOGGLE = "com.djassemb00.alphamusic.widget.TOGGLE"
        const val ACTION_NEXT = "com.djassemb00.alphamusic.widget.NEXT"

        /** Mirrors MainActivity's play-random shortcut action. */
        private const val ACTION_PLAY_RANDOM = "com.djassemb00.alphamusic.ACTION_PLAY_RANDOM"

        /** Re-renders every placed widget instance (called from the player). */
        fun updateSelf(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, AlphaMusicWidgetProvider::class.java),
            )
            if (ids.isNotEmpty()) {
                render(context, manager, ids)
            }
        }

        private fun render(
            context: Context,
            manager: AppWidgetManager,
            ids: IntArray,
        ) {
            val state = (context.applicationContext as AlphaMusicApp)
                .container.playerController.state.value
            val views = RemoteViews(context.packageName, R.layout.widget_alpha_music)
            views.setTextViewText(
                R.id.widget_title,
                state.title ?: context.getString(R.string.app_name),
            )
            views.setImageViewResource(
                R.id.widget_play_pause,
                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
            )
            views.setOnClickPendingIntent(R.id.widget_play_pause, toggleIntent(context))
            views.setOnClickPendingIntent(R.id.widget_next, nextIntent(context))
            views.setOnClickPendingIntent(R.id.widget_random, randomIntent(context))
            for (id in ids) {
                manager.updateAppWidget(id, views)
            }
        }

        private fun toggleIntent(context: Context): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                10_001,
                Intent(context, AlphaMusicWidgetProvider::class.java).setAction(ACTION_TOGGLE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        private fun nextIntent(context: Context): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                10_002,
                Intent(context, AlphaMusicWidgetProvider::class.java).setAction(ACTION_NEXT),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        private fun randomIntent(context: Context): PendingIntent =
            PendingIntent.getActivity(
                context,
                10_003,
                Intent(context, MainActivity::class.java).setAction(ACTION_PLAY_RANDOM),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}
