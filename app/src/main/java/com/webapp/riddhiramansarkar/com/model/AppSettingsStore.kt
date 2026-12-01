package com.webapp.riddhiramansarkar.com.model

import android.content.Context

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

    companion object {
        private const val PREFS_NAME = "app_settings_prefs"
        private const val KEY_CAMERA_PADDING_EXTRA_DP = "camera_padding_extra_dp"
        const val DEFAULT_CAMERA_PADDING_EXTRA_DP = 14
        const val MIN_CAMERA_PADDING_EXTRA_DP = 0
        const val MAX_CAMERA_PADDING_EXTRA_DP = 40
        const val CAMERA_PADDING_STEP_DP = 4
    }
}
