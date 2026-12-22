package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    DARK("dark"),
    LIGHT("light");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: DARK
    }
}

enum class AppLanguage(val key: String) {
    SYSTEM("system"),
    ARABIC("ar"),
    ENGLISH("en");

    companion object {
        fun fromKey(key: String?): AppLanguage = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

data class UserSettings(
    val allowLockScreenScan: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val autoSaveHistory: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val language: AppLanguage = AppLanguage.SYSTEM
)

/**
 * Lightweight synchronous-read SharedPreferences wrapper backed by StateFlow.
 * Synchronous reads ensure TileService.onClick() and ScannerActivity.onCreate()
 * immediately know the lock-screen setting before the first frame draws.
 */
class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    val allowLockScreenScan: Boolean
        get() = prefs.getBoolean(KEY_LOCK_SCREEN, true)

    val soundEnabled: Boolean
        get() = prefs.getBoolean(KEY_SOUND, true)

    val vibrationEnabled: Boolean
        get() = prefs.getBoolean(KEY_VIBRATION, true)

    val autoSaveHistory: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SAVE, true)

    val currentLanguage: AppLanguage
        get() = AppLanguage.fromKey(prefs.getString(KEY_LANGUAGE, AppLanguage.SYSTEM.key))

    private fun readSettings(): UserSettings = UserSettings(
        allowLockScreenScan = prefs.getBoolean(KEY_LOCK_SCREEN, true),
        soundEnabled = prefs.getBoolean(KEY_SOUND, true),
        vibrationEnabled = prefs.getBoolean(KEY_VIBRATION, true),
        autoSaveHistory = prefs.getBoolean(KEY_AUTO_SAVE, true),
        themeMode = ThemeMode.fromKey(prefs.getString(KEY_THEME, ThemeMode.DARK.key)),
        language = AppLanguage.fromKey(prefs.getString(KEY_LANGUAGE, AppLanguage.SYSTEM.key))
    )

    fun setAllowLockScreenScan(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_SCREEN, enabled).apply()
        _settings.value = readSettings()
    }

    fun setSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SOUND, enabled).apply()
        _settings.value = readSettings()
    }

    fun setVibrationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VIBRATION, enabled).apply()
        _settings.value = readSettings()
    }

    fun setAutoSaveHistory(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SAVE, enabled).apply()
        _settings.value = readSettings()
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.key).apply()
        _settings.value = readSettings()
    }

    fun setLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.key).apply()
        _settings.value = readSettings()
    }

    companion object {
        private const val PREFS_NAME = "quickscan_preferences"
        private const val KEY_LOCK_SCREEN = "allow_lock_screen_scan"
        private const val KEY_SOUND = "sound_enabled"
        private const val KEY_VIBRATION = "vibration_enabled"
        private const val KEY_AUTO_SAVE = "auto_save_history"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_LANGUAGE = "app_language"
    }
}
