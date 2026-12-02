package com.webapp.riddhiramansarkar.com.ui.viewmodel

import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.UpdateCheckStatus
import com.webapp.riddhiramansarkar.com.model.UpdateDownloadProgress
import com.webapp.riddhiramansarkar.com.model.WebTaskNode

data class WebAppsUiState(
    val sites: List<SavedSiteEntity> = emptyList(),
    val selectedSite: SavedSiteEntity? = null,
    val draggingId: String? = null,
    val menuSiteId: String? = null,
    val showAddDialog: Boolean = false,
    val addTargetSlot: Int? = null,
    val showAppSettingsDialog: Boolean = false,
    val showRunningTasksOverlay: Boolean = false,
    val runningTasks: List<WebTaskNode> = emptyList(),
    val editingSite: SavedSiteEntity? = null,
    val settingsSite: SavedSiteEntity? = null,
    val isSavingSite: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val cameraPaddingExtraDp: Int = AppSettingsStore.DEFAULT_CAMERA_PADDING_EXTRA_DP,
    val gridColumns: Int = AppSettingsStore.DEFAULT_GRID_COLUMNS,
    val gridRows: Int = AppSettingsStore.DEFAULT_GRID_ROWS,
    val siteIconSizeDp: Int = AppSettingsStore.DEFAULT_SITE_ICON_SIZE_DP,
    val showRamCardOnHome: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val pageThemeColorArgb: Int? = null,
    val currentVersionName: String = "1.1",
    val currentVersionCode: Int = 2,
    val updateCheckStatus: UpdateCheckStatus = UpdateCheckStatus.Idle,
    val updateDownloadProgress: UpdateDownloadProgress = UpdateDownloadProgress.Idle
)
