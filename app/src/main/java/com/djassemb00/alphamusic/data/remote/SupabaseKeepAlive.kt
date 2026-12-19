package com.djassemb00.alphamusic.data.remote

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL

/**
 * R75: free-tier keep-alive for Supabase.
 *
 * The Free plan pauses a project after ~7 days without *database* activity.
 * Official guidance: "a few user requests to the database each day over the
 * previous week is enough to keep the project from being paused" — and any
 * request that reaches Postgres (a tiny PostgREST SELECT) resets the timer.
 *
 * This fires one such read every 6 hours (4/day), throttled per app process
 * start, using the publishable key that already ships in the app. Auth /
 * Storage / Realtime calls would NOT count — this hits a real table.
 */
object SupabaseKeepAlive {

    private const val PREFS = "supabase_keepalive"
    private const val KEY_LAST = "last_ping_at"

    /** 6h → four pings a day: comfortably above "a few", trivial traffic. */
    private const val INTERVAL_MS = 6L * 60 * 60 * 1000

    /** A read the app itself already performs — reaches Postgres and counts. */
    private const val PATH = "/rest/v1/shared_playlists?select=id&limit=1"

    /** Cheap, non-blocking; call from Application.onCreate. Safe to call often. */
    fun pingIfNeeded(context: Context) {
        try {
            val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val last = sp.getLong(KEY_LAST, 0L)
            val now = System.currentTimeMillis()
            if (now - last < INTERVAL_MS) return
            sp.edit().putLong(KEY_LAST, now).apply()

            Thread {
                try {
                    val conn = (URL(SupabaseClient.BASE_URL + PATH)).openConnection() as HttpURLConnection
                    conn.requestMethod = "GET"
                    conn.connectTimeout = 10_000
                    conn.readTimeout = 10_000
                    conn.setRequestProperty("apikey", SupabaseClient.PUBLISHABLE_KEY)
                    conn.setRequestProperty("Authorization", "Bearer ${SupabaseClient.PUBLISHABLE_KEY}")
                    conn.responseCode // any HTTP answer = the gateway (and the query) ran
                    conn.disconnect()
                } catch (_: Exception) {
                    // Offline: nothing reached Supabase; next attempt after the interval.
                }
            }.start()
        } catch (_: Exception) {
            // Never let keep-alive break startup.
        }
    }
}
