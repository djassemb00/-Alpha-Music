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

    /** Show the remaining time instead of the total duration (#21). */
    private val _showRemainingTime = MutableStateFlow(prefs.getBoolean(KEY_REMAINING, false))
    val showRemainingTime: StateFlow<Boolean> = _showRemainingTime.asStateFlow()

    fun setThemeMode(mode: String) {
        prefs.edit().putString(KEY_THEME, mode).apply()
        _themeMode.value = mode
    }

    fun setDynamicColors(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC, enabled).apply()
        _dynamicColors.value = enabled
    }

    fun setCrossfadeMs(ms: Int) {
        prefs.edit().putInt(KEY_CROSSFADE, ms).apply()
        _crossfadeMs.value = ms
    }

    fun setShowRemainingTime(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REMAINING, enabled).apply()
        _showRemainingTime.value = enabled
    }

    companion object {
        const val MODE_SYSTEM = "system"
        const val MODE_LIGHT = "light"
        const val MODE_DARK = "dark"
        const val MODE_AMOLED = "amoled"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_DYNAMIC = "dynamic_colors"
        private const val KEY_CROSSFADE = "crossfade_ms"
        private const val KEY_REMAINING = "show_remaining_time"
    }
}
