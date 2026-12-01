package com.webapp.riddhiramansarkar.com.ui.viewmodel

import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity

data class WebAppsUiState(
    val sites: List<SavedSiteEntity> = emptyList(),
    val selectedSite: SavedSiteEntity? = null,
    val draggingId: String? = null,
    val menuSiteId: String? = null,
    val showAddDialog: Boolean = false,
    val showAppSettingsDialog: Boolean = false,
    val editingSite: SavedSiteEntity? = null,
    val settingsSite: SavedSiteEntity? = null,
    val isSavingSite: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val ramUsageMb: Int = 1,
    val cameraPaddingExtraDp: Int = AppSettingsStore.DEFAULT_CAMERA_PADDING_EXTRA_DP,
    val pageThemeColorArgb: Int? = null
)
