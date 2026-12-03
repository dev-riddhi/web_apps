package com.webapp.riddhiramansarkar.com.viewmodel.home

import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.WebTaskNode

data class HomeGridUiState(
    val sites: List<SavedSiteEntity> = emptyList(),
    val runningTasks: List<WebTaskNode> = emptyList(),
    val draggingId: String? = null,
    val menuSiteId: String? = null,
    val editingSite: SavedSiteEntity? = null,
    val settingsSite: SavedSiteEntity? = null,
    val isSavingSite: Boolean = false,
    val gridColumns: Int = AppSettingsStore.DEFAULT_GRID_COLUMNS,
    val gridRows: Int = AppSettingsStore.DEFAULT_GRID_ROWS,
    val siteIconSizeDp: Int = AppSettingsStore.DEFAULT_SITE_ICON_SIZE_DP,
    val showRamCardOnHome: Boolean = true
)
