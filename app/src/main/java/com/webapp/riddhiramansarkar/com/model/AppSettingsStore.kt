package com.webapp.riddhiramansarkar.com.model

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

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

    fun getUnlockWithFingerprint(): Boolean {
        return prefs.getBoolean(KEY_UNLOCK_WITH_FINGERPRINT, false)
    }

    fun setUnlockWithFingerprint(enabled: Boolean): Boolean {
        prefs.edit().putBoolean(KEY_UNLOCK_WITH_FINGERPRINT, enabled).apply()
        return enabled
    }

    fun getUnlockWithFace(): Boolean {
        return prefs.getBoolean(KEY_UNLOCK_WITH_FACE, false)
    }

    fun setUnlockWithFace(enabled: Boolean): Boolean {
        prefs.edit().putBoolean(KEY_UNLOCK_WITH_FACE, enabled).apply()
        return enabled
    }

    fun getUrlRestrictionMode(): UrlRestrictionMode {
        return UrlRestrictionMode.fromStorage(
            prefs.getString(KEY_URL_RESTRICTION_MODE, UrlRestrictionMode.DEFAULT.storageValue)
        )
    }

    fun setUrlRestrictionMode(mode: UrlRestrictionMode): UrlRestrictionMode {
        prefs.edit().putString(KEY_URL_RESTRICTION_MODE, mode.storageValue).apply()
        return mode
    }

    fun getShowHiddenSitesTab(): Boolean {
        return prefs.getBoolean(KEY_SHOW_HIDDEN_SITES_TAB, true)
    }

    fun setShowHiddenSitesTab(enabled: Boolean): Boolean {
        prefs.edit().putBoolean(KEY_SHOW_HIDDEN_SITES_TAB, enabled).apply()
        return enabled
    }

    fun getYtForceQuality(isYouTubeMusic: Boolean = false): String {
        val key = if (isYouTubeMusic) KEY_YT_MUSIC_FORCE_QUALITY else KEY_YT_FORCE_QUALITY
        val raw = prefs.getString(key, DEFAULT_YT_FORCE_QUALITY)?.trim()
        return if (!raw.isNullOrEmpty()) raw else DEFAULT_YT_FORCE_QUALITY
    }

    fun setYtForceQuality(quality: String, isYouTubeMusic: Boolean = false): String {
        val key = if (isYouTubeMusic) KEY_YT_MUSIC_FORCE_QUALITY else KEY_YT_FORCE_QUALITY
        val normalized = quality.trim().ifEmpty { DEFAULT_YT_FORCE_QUALITY }
        prefs.edit().putString(key, normalized).apply()
        return normalized
    }

    fun getYtMusicHideVideoInBackground(isYouTubeMusic: Boolean = false): Boolean {
        val key = if (isYouTubeMusic) KEY_YT_MUSIC_HIDE_VIDEO_IN_BG else KEY_YT_HIDE_VIDEO_IN_BG
        return prefs.getBoolean(key, false)
    }

    fun setYtMusicHideVideoInBackground(enabled: Boolean, isYouTubeMusic: Boolean = false): Boolean {
        val key = if (isYouTubeMusic) KEY_YT_MUSIC_HIDE_VIDEO_IN_BG else KEY_YT_HIDE_VIDEO_IN_BG
        prefs.edit().putBoolean(key, enabled).apply()
        return enabled
    }

    fun getYtForceHideVideo(isYouTubeMusic: Boolean = false): Boolean {
        val key = if (isYouTubeMusic) KEY_YT_MUSIC_FORCE_HIDE_VIDEO else KEY_YT_FORCE_HIDE_VIDEO
        return prefs.getBoolean(key, false)
    }

    fun setYtForceHideVideo(enabled: Boolean, isYouTubeMusic: Boolean = false): Boolean {
        val key = if (isYouTubeMusic) KEY_YT_MUSIC_FORCE_HIDE_VIDEO else KEY_YT_FORCE_HIDE_VIDEO
        prefs.edit().putBoolean(key, enabled).apply()
        return enabled
    }

    fun hasRequestedInitialNotificationPermission(): Boolean {
        return prefs.getBoolean(KEY_REQUESTED_INITIAL_NOTIFICATION_PERMISSION, false)
    }

    fun markInitialNotificationPermissionRequested() {
        prefs.edit().putBoolean(KEY_REQUESTED_INITIAL_NOTIFICATION_PERMISSION, true).apply()
    }

    fun getFloatingMenuMaxTransparencyPercent(): Int {
        return prefs.getInt(
            KEY_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT,
            DEFAULT_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT
        ).coerceIn(MIN_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT, MAX_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT)
    }

    fun setFloatingMenuMaxTransparencyPercent(percent: Int): Int {
        val clamped = percent.coerceIn(
            MIN_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT,
            MAX_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT
        )
        prefs.edit().putInt(KEY_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT, clamped).apply()
        return clamped
    }

    fun getFloatingMenuPosition(): Pair<Float, Float> {
        val x = prefs.getFloat(KEY_FLOATING_MENU_X_FRACTION, DEFAULT_FLOATING_MENU_X_FRACTION)
            .coerceIn(0f, 1f)
        val y = prefs.getFloat(KEY_FLOATING_MENU_Y_FRACTION, DEFAULT_FLOATING_MENU_Y_FRACTION)
            .coerceIn(0f, 1f)
        return x to y
    }

    fun setFloatingMenuPosition(xFraction: Float, yFraction: Float): Pair<Float, Float> {
        val cx = xFraction.coerceIn(0f, 1f)
        val cy = yFraction.coerceIn(0f, 1f)
        prefs.edit()
            .putFloat(KEY_FLOATING_MENU_X_FRACTION, cx)
            .putFloat(KEY_FLOATING_MENU_Y_FRACTION, cy)
            .apply()
        return cx to cy
    }

    fun observeChanges(): Flow<Unit> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            trySend(Unit)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    companion object {
        private const val PREFS_NAME = "app_settings_prefs"
        private const val KEY_THEME_MODE = "app_theme_mode"
        private const val KEY_GRID_COLUMNS = "grid_columns"
        private const val KEY_GRID_ROWS = "grid_rows"
        private const val KEY_SITE_ICON_SIZE_DP = "site_icon_size_dp"
        private const val KEY_SHOW_RAM_CARD_ON_HOME = "show_ram_card_on_home"
        private const val KEY_UNLOCK_WITH_FINGERPRINT = "unlock_with_fingerprint"
        private const val KEY_UNLOCK_WITH_FACE = "unlock_with_face"
        private const val KEY_URL_RESTRICTION_MODE = "url_restriction_mode"
        private const val KEY_SHOW_HIDDEN_SITES_TAB = "show_hidden_sites_tab"
        private const val KEY_YT_FORCE_QUALITY = "yt_force_quality"
        private const val KEY_YT_MUSIC_FORCE_QUALITY = "yt_music_force_quality"
        private const val KEY_YT_HIDE_VIDEO_IN_BG = "yt_hide_video_in_background"
        private const val KEY_YT_MUSIC_HIDE_VIDEO_IN_BG = "yt_music_hide_video_in_background"
        private const val KEY_YT_FORCE_HIDE_VIDEO = "yt_force_hide_video"
        private const val KEY_YT_MUSIC_FORCE_HIDE_VIDEO = "yt_music_force_hide_video"

        const val DEFAULT_YT_FORCE_QUALITY = "off"
        private const val KEY_REQUESTED_INITIAL_NOTIFICATION_PERMISSION =
            "requested_initial_notification_permission"
        private const val KEY_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT =
            "floating_menu_max_transparency_percent"
        private const val KEY_FLOATING_MENU_X_FRACTION = "floating_menu_x_fraction"
        private const val KEY_FLOATING_MENU_Y_FRACTION = "floating_menu_y_fraction"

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

        const val DEFAULT_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT = 78
        const val MIN_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT = 0
        const val MAX_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT = 100

        const val DEFAULT_FLOATING_MENU_X_FRACTION = 1f
        const val DEFAULT_FLOATING_MENU_Y_FRACTION = 1f
    }
}
