package com.webapp.riddhiramansarkar.com.viewmodel.hidden

import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity

data class HiddenSitesUiState(
    val sites: List<SavedSiteEntity> = emptyList(),
    val gridColumns: Int = AppSettingsStore.DEFAULT_GRID_COLUMNS,
    val gridRows: Int = AppSettingsStore.DEFAULT_GRID_ROWS,
    val siteIconSizeDp: Int = AppSettingsStore.DEFAULT_SITE_ICON_SIZE_DP,
    val showRamCardOnHome: Boolean = true,
    val menuSiteId: String? = null,
    val draggingId: String? = null,
    val editingSite: SavedSiteEntity? = null,
    val settingsSite: SavedSiteEntity? = null,
    val isSavingSite: Boolean = false
)
