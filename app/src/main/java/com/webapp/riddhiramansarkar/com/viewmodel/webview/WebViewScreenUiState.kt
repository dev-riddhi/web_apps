package com.webapp.riddhiramansarkar.com.viewmodel.webview

import com.webapp.riddhiramansarkar.com.media.YouTubeQualityOption
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity

data class WebViewScreenUiState(
    val selectedSite: SavedSiteEntity? = null,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val pageThemeColorArgb: Int? = null,
    val floatingMenuMaxTransparencyPercent: Int = AppSettingsStore.DEFAULT_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT,
    val floatingMenuXFraction: Float = AppSettingsStore.DEFAULT_FLOATING_MENU_X_FRACTION,
    val floatingMenuYFraction: Float = AppSettingsStore.DEFAULT_FLOATING_MENU_Y_FRACTION,
    val ytForceQuality: String = AppSettingsStore.DEFAULT_YT_FORCE_QUALITY,
    val ytAvailableQualities: List<YouTubeQualityOption> = emptyList(),
    val ytAudioStreamInfo: String = "",
    val ytHideVideoInBackground: Boolean = false,
    val ytForceHideVideo: Boolean = false
)
