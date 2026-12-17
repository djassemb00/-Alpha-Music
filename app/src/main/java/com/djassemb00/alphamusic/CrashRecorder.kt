package com.djassemb00.alphamusic

import android.content.Context
import android.util.Log
import java.io.File

/**
 * R45 — persists the last uncaught crash so the user can share it.
 *
 * Silent process deaths leave no dialog on modern Android; without a
 * stack the tap-path crash can only be guessed at. Installed first
 * thing in [AlphaMusicApp.onCreate]; MainActivity shows a pending log
 * on the next launch (shareable text), then deletes it on dismiss.
 */
object CrashRecorder {

    private const val TAG = "CrashRecorder"
    private const val FILE = "last_crash.txt"

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val text = buildString {
                    appendLine("time=${System.currentTimeMillis()}")
                    appendLine("thread=${thread.name}")
                    appendLine(error.toString())
                    appendLine()
                    appendLine(error.stackTraceToString())
                }
                File(context.filesDir, FILE).writeText(text)
            } catch (t: Throwable) {
                Log.w(TAG, "could not persist crash: $t")
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Pending crash log from the previous run, or null. */
    fun pending(context: Context): String? = try {
        val file = File(context.filesDir, FILE)
        if (file.exists()) file.readText() else null
    } catch (t: Throwable) {
        null
    }

    fun clear(context: Context) {
        try {
            File(context.filesDir, FILE).delete()
        } catch (t: Throwable) {
            Log.w(TAG, "could not clear crash log: $t")
        }
    }
}
