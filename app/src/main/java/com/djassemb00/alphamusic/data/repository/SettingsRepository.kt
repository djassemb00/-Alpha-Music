package com.djassemb00.alphamusic.data.repository

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight app preferences: theme mode and the dynamic-color effect.
 * Stored in SharedPreferences so choices survive restarts.
 */
class SettingsRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("app_settings", Context.MODE_PRIVATE)

    /** One of [MODE_SYSTEM], [MODE_LIGHT], [MODE_DARK] or [MODE_AMOLED]. */
    private val _themeMode = MutableStateFlow(prefs.getString(KEY_THEME, MODE_SYSTEM) ?: MODE_SYSTEM)
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    /** Whether the album-art accent color is applied to the theme. */
    private val _dynamicColors = MutableStateFlow(prefs.getBoolean(KEY_DYNAMIC, true))
    val dynamicColors: StateFlow<Boolean> = _dynamicColors.asStateFlow()

    /** Crossfade duration between songs in milliseconds (0 = off). */
    private val _crossfadeMs = MutableStateFlow(prefs.getInt(KEY_CROSSFADE, 0))
    val crossfadeMs: StateFlow<Int> = _crossfadeMs.asStateFlow()

    /** Gapless playback (#20): seamless transitions, crossfade suppressed. */
    private val _gaplessEnabled = MutableStateFlow(prefs.getBoolean(KEY_GAPLESS, true))
    val gaplessEnabled: StateFlow<Boolean> = _gaplessEnabled.asStateFlow()

    /** Show the remaining time instead of the total duration (#21). */
    private val _showRemainingTime = MutableStateFlow(prefs.getBoolean(KEY_REMAINING, false))
    val showRemainingTime: StateFlow<Boolean> = _showRemainingTime.asStateFlow()

    /** Download only over Wi-Fi/unmetered networks (R18 offline plan). */
    private val _wifiOnlyDownloads = MutableStateFlow(prefs.getBoolean(KEY_WIFI_ONLY, false))
    val wifiOnlyDownloads: StateFlow<Boolean> = _wifiOnlyDownloads.asStateFlow()

    /** Auto-analyze new/changed files as they appear (R23). */
    private val _autoAnalyze = MutableStateFlow(prefs.getBoolean(KEY_AUTO_ANALYZE, true))
    val autoAnalyze: StateFlow<Boolean> = _autoAnalyze.asStateFlow()

    /** Manual accent color as RRGGBB hex ("" = follow dynamic/brand, #25). */
    private val _accentColor = MutableStateFlow(prefs.getString(KEY_ACCENT, "") ?: "")
    val accentColor: StateFlow<String> = _accentColor.asStateFlow()

    /** Night schedule: dark theme inside the chosen hours (#26). */
    private val _nightScheduleEnabled = MutableStateFlow(prefs.getBoolean(KEY_NIGHT, false))
    val nightScheduleEnabled: StateFlow<Boolean> = _nightScheduleEnabled.asStateFlow()

    /** Night window start in minutes after midnight (default 19:00). */
    private val _nightStartMin = MutableStateFlow(prefs.getInt(KEY_NIGHT_START, 19 * 60))
    val nightStartMin: StateFlow<Int> = _nightStartMin.asStateFlow()

    /** Night window end in minutes after midnight (default 07:00). */
    private val _nightEndMin = MutableStateFlow(prefs.getInt(KEY_NIGHT_END, 7 * 60))
    val nightEndMin: StateFlow<Int> = _nightEndMin.asStateFlow()

    /** Show a shuffle toggle in the media notification (R31, opt-in). */
    private val _notifShuffle = MutableStateFlow(prefs.getBoolean(KEY_NOTIF_SHUFFLE, false))
    val notifShuffle: StateFlow<Boolean> = _notifShuffle.asStateFlow()

    /** Show a repeat toggle in the media notification (R31, opt-in). */
    private val _notifRepeat = MutableStateFlow(prefs.getBoolean(KEY_NOTIF_REPEAT, false))
    val notifRepeat: StateFlow<Boolean> = _notifRepeat.asStateFlow()

    /** Global pre-amp in tenths of a dB: -60 … +60 (R33). */
    private val _gainTenths = MutableStateFlow(prefs.getInt(KEY_GAIN, 0))
    val gainTenths: StateFlow<Int> = _gainTenths.asStateFlow()

    /** ListenBrainz token (R34); blank = scrobbling off. */
    private val _lbToken = MutableStateFlow(prefs.getString(KEY_LB_TOKEN, "") ?: "")
    val lbToken: StateFlow<String> = _lbToken.asStateFlow()

    private val _libreSessionKey = MutableStateFlow(prefs.getString(KEY_LIBRE_KEY, "") ?: "")
    val libreSessionKey: StateFlow<String> = _libreSessionKey.asStateFlow()

    private val _libreUsername = MutableStateFlow(prefs.getString(KEY_LIBRE_USER, "") ?: "")
    val libreUsername: StateFlow<String> = _libreUsername.asStateFlow()

    /** Coach-mark hints shown once each (R53), keyed by hint id. */
    private val _seenCoachMarks: MutableStateFlow<Set<String>> = MutableStateFlow(
        (prefs.getStringSet(KEY_SEEN_HINTS, emptySet()) ?: emptySet()).toSet(),
    )
    val seenCoachMarks: StateFlow<Set<String>> = _seenCoachMarks.asStateFlow()

    fun setThemeMode(mode: String) {
        prefs.edit().putString(KEY_THEME, mode).apply()
        _themeMode.value = mode
    }

    fun setDynamicColors(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC, enabled).apply()
        _dynamicColors.value = enabled
    }

    fun setGaplessEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GAPLESS, enabled).apply()
        _gaplessEnabled.value = enabled
    }

    fun setCrossfadeMs(ms: Int) {
        prefs.edit().putInt(KEY_CROSSFADE, ms).apply()
        _crossfadeMs.value = ms
    }

    fun setShowRemainingTime(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REMAINING, enabled).apply()
        _showRemainingTime.value = enabled
    }

    fun setWifiOnlyDownloads(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
        _wifiOnlyDownloads.value = enabled
    }

    fun setAutoAnalyze(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_ANALYZE, enabled).apply()
        _autoAnalyze.value = enabled
    }

    fun setAccentColor(hex: String) {
        prefs.edit().putString(KEY_ACCENT, hex).apply()
        _accentColor.value = hex
    }

    fun setNightScheduleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NIGHT, enabled).apply()
        _nightScheduleEnabled.value = enabled
    }

    fun setNightStartMin(min: Int) {
        prefs.edit().putInt(KEY_NIGHT_START, min).apply()
        _nightStartMin.value = min
    }

    fun setNightEndMin(min: Int) {
        prefs.edit().putInt(KEY_NIGHT_END, min).apply()
        _nightEndMin.value = min
    }

    fun setNotifShuffle(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIF_SHUFFLE, enabled).apply()
        _notifShuffle.value = enabled
    }

    fun setNotifRepeat(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIF_REPEAT, enabled).apply()
        _notifRepeat.value = enabled
    }

    fun setGainTenths(tenths: Int) {
        val clamped = tenths.coerceIn(-60, 60)
        prefs.edit().putInt(KEY_GAIN, clamped).apply()
        _gainTenths.value = clamped
    }

    fun setLbToken(token: String) {
        prefs.edit().putString(KEY_LB_TOKEN, token).apply()
        _lbToken.value = token
    }

    /** R44 — Libre.fm session (key + username); blank key disconnects. */
    fun setLibreSession(key: String, username: String) {
        prefs.edit()
            .putString(KEY_LIBRE_KEY, key)
            .putString(KEY_LIBRE_USER, username)
            .apply()
        _libreSessionKey.value = key
        _libreUsername.value = username
    }

    fun markCoachMarkSeen(id: String) {
        val next = _seenCoachMarks.value + id
        prefs.edit().putStringSet(KEY_SEEN_HINTS, next).apply()
        _seenCoachMarks.value = next
    }

    // --- Auto backup folder, e.g. Google Drive (R55) ----------------------
    private val _autoBackupTree = MutableStateFlow(
        prefs.getString(KEY_AUTO_BACKUP_TREE, "") ?: "",
    )
    val autoBackupTree: StateFlow<String> = _autoBackupTree.asStateFlow()

    private val _autoBackupLast = MutableStateFlow(prefs.getLong(KEY_AUTO_BACKUP_LAST, 0L))
    val autoBackupLast: StateFlow<Long> = _autoBackupLast.asStateFlow()

    fun setAutoBackupTree(uri: String) {
        prefs.edit().putString(KEY_AUTO_BACKUP_TREE, uri).apply()
        _autoBackupTree.value = uri
    }

    fun setAutoBackupLast(ms: Long) {
        prefs.edit().putLong(KEY_AUTO_BACKUP_LAST, ms).apply()
        _autoBackupLast.value = ms
    }

    // --- Updates folder, e.g. Google Drive (R57) --------------------------
    private val _updateTree = MutableStateFlow(prefs.getString(KEY_UPDATE_TREE, "") ?: "")
    val updateTree: StateFlow<String> = _updateTree.asStateFlow()

    private val _updateLastCheck = MutableStateFlow(prefs.getLong(KEY_UPDATE_LAST, 0L))
    val updateLastCheck: StateFlow<Long> = _updateLastCheck.asStateFlow()

    fun setUpdateTree(uri: String) {
        prefs.edit().putString(KEY_UPDATE_TREE, uri).apply()
        _updateTree.value = uri
    }

    fun setUpdateLastCheck(ms: Long) {
        prefs.edit().putLong(KEY_UPDATE_LAST, ms).apply()
        _updateLastCheck.value = ms
    }

    companion object {
        const val MODE_SYSTEM = "system"
        const val MODE_LIGHT = "light"
        const val MODE_DARK = "dark"
        const val MODE_AMOLED = "amoled"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_DYNAMIC = "dynamic_colors"
        private const val KEY_CROSSFADE = "crossfade_ms"
        private const val KEY_GAPLESS = "gapless_enabled"
        private const val KEY_REMAINING = "show_remaining_time"
        private const val KEY_WIFI_ONLY = "wifi_only_downloads"
        private const val KEY_AUTO_ANALYZE = "auto_analyze"
        private const val KEY_ACCENT = "accent_color"
        private const val KEY_NIGHT = "night_schedule"
        private const val KEY_NIGHT_START = "night_start_min"
        private const val KEY_NIGHT_END = "night_end_min"
        private const val KEY_NOTIF_SHUFFLE = "notif_shuffle"
        private const val KEY_NOTIF_REPEAT = "notif_repeat"
        private const val KEY_GAIN = "gain_tenths"
        private const val KEY_LB_TOKEN = "listenbrainz_token"
        private const val KEY_LIBRE_KEY = "libre_session_key"
        private const val KEY_LIBRE_USER = "libre_username"
        private const val KEY_SEEN_HINTS = "seen_coach_marks"
        private const val KEY_AUTO_BACKUP_TREE = "auto_backup_tree_uri"
        private const val KEY_AUTO_BACKUP_LAST = "auto_backup_last_ms"
        private const val KEY_UPDATE_TREE = "update_tree_uri"
        private const val KEY_UPDATE_LAST = "update_last_check_ms"
    }
}
