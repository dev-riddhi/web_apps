package com.webapp.riddhiramansarkar.com.model

import android.content.Context

enum class AppThemeMode(val storageValue: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromStorage(raw: String?): AppThemeMode {
            return entries.firstOrNull { it.storageValue == raw } ?: SYSTEM
        }
    }
}

class AppSettingsStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getCameraPaddingExtraDp(): Int {
        return prefs.getInt(KEY_CAMERA_PADDING_EXTRA_DP, DEFAULT_CAMERA_PADDING_EXTRA_DP)
            .coerceIn(MIN_CAMERA_PADDING_EXTRA_DP, MAX_CAMERA_PADDING_EXTRA_DP)
    }

    fun setCameraPaddingExtraDp(valueDp: Int): Int {
        val clamped = valueDp.coerceIn(MIN_CAMERA_PADDING_EXTRA_DP, MAX_CAMERA_PADDING_EXTRA_DP)
        prefs.edit().putInt(KEY_CAMERA_PADDING_EXTRA_DP, clamped).apply()
        return clamped
    }

    fun getThemeMode(): AppThemeMode {
        return AppThemeMode.fromStorage(prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.storageValue))
    }

    fun setThemeMode(mode: AppThemeMode): AppThemeMode {
        prefs.edit().putString(KEY_THEME_MODE, mode.storageValue).apply()
        return mode
    }

    fun getGridColumns(): Int {
        return prefs.getInt(KEY_GRID_COLUMNS, DEFAULT_GRID_COLUMNS)
            .coerceIn(MIN_GRID_COLUMNS, MAX_GRID_COLUMNS)
    }

    fun setGridColumns(columns: Int): Int {
        val clamped = columns.coerceIn(MIN_GRID_COLUMNS, MAX_GRID_COLUMNS)
        prefs.edit().putInt(KEY_GRID_COLUMNS, clamped).apply()
        return clamped
    }

    fun getGridRows(): Int {
        return prefs.getInt(KEY_GRID_ROWS, DEFAULT_GRID_ROWS)
            .coerceIn(MIN_GRID_ROWS, MAX_GRID_ROWS)
    }

    fun setGridRows(rows: Int): Int {
        val clamped = rows.coerceIn(MIN_GRID_ROWS, MAX_GRID_ROWS)
        prefs.edit().putInt(KEY_GRID_ROWS, clamped).apply()
        return clamped
    }

    fun getSiteIconSizeDp(): Int {
        return prefs.getInt(KEY_SITE_ICON_SIZE_DP, DEFAULT_SITE_ICON_SIZE_DP)
            .coerceIn(MIN_SITE_ICON_SIZE_DP, MAX_SITE_ICON_SIZE_DP)
    }

    fun setSiteIconSizeDp(sizeDp: Int): Int {
        val clamped = sizeDp.coerceIn(MIN_SITE_ICON_SIZE_DP, MAX_SITE_ICON_SIZE_DP)
        prefs.edit().putInt(KEY_SITE_ICON_SIZE_DP, clamped).apply()
        return clamped
    }

    fun getShowRamCardOnHome(): Boolean {
        return prefs.getBoolean(KEY_SHOW_RAM_CARD_ON_HOME, true)
    }

    fun setShowRamCardOnHome(enabled: Boolean): Boolean {
        prefs.edit().putBoolean(KEY_SHOW_RAM_CARD_ON_HOME, enabled).apply()
        return enabled
    }

    fun hasRequestedInitialNotificationPermission(): Boolean {
        return prefs.getBoolean(KEY_REQUESTED_INITIAL_NOTIFICATION_PERMISSION, false)
    }

    fun markInitialNotificationPermissionRequested() {
        prefs.edit().putBoolean(KEY_REQUESTED_INITIAL_NOTIFICATION_PERMISSION, true).apply()
    }

    companion object {
        private const val PREFS_NAME = "app_settings_prefs"
        private const val KEY_CAMERA_PADDING_EXTRA_DP = "camera_padding_extra_dp"
        private const val KEY_THEME_MODE = "app_theme_mode"
        private const val KEY_GRID_COLUMNS = "grid_columns"
        private const val KEY_GRID_ROWS = "grid_rows"
        private const val KEY_SITE_ICON_SIZE_DP = "site_icon_size_dp"
        private const val KEY_SHOW_RAM_CARD_ON_HOME = "show_ram_card_on_home"
        private const val KEY_REQUESTED_INITIAL_NOTIFICATION_PERMISSION =
            "requested_initial_notification_permission"

        const val DEFAULT_CAMERA_PADDING_EXTRA_DP = 14
        const val MIN_CAMERA_PADDING_EXTRA_DP = 4
        const val MAX_CAMERA_PADDING_EXTRA_DP = 16
        const val CAMERA_PADDING_STEP_DP = 2

        const val DEFAULT_GRID_COLUMNS = 3
        const val MIN_GRID_COLUMNS = 3
        const val MAX_GRID_COLUMNS = 5

        const val DEFAULT_GRID_ROWS = 5
        const val MIN_GRID_ROWS = 5
        const val MAX_GRID_ROWS = 7

        const val DEFAULT_SITE_ICON_SIZE_DP = 66
        const val MIN_SITE_ICON_SIZE_DP = 42
        const val MAX_SITE_ICON_SIZE_DP = 90
        const val SITE_ICON_SIZE_STEP_DP = 4
    }
}
