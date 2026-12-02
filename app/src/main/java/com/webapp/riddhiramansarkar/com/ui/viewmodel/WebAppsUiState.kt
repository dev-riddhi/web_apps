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
    val gridColumns: Int = AppSettingsStore.DEFAULT_GRID_COLUMNS,
    val gridRows: Int = AppSettingsStore.DEFAULT_GRID_ROWS,
    val siteIconSizeDp: Int = AppSettingsStore.DEFAULT_SITE_ICON_SIZE_DP,
    val showRamCardOnHome: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val pageThemeColorArgb: Int? = null,
    val floatingMenuMaxTransparencyPercent: Int = AppSettingsStore.DEFAULT_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT,
    val floatingMenuXFraction: Float = AppSettingsStore.DEFAULT_FLOATING_MENU_X_FRACTION,
    val floatingMenuYFraction: Float = AppSettingsStore.DEFAULT_FLOATING_MENU_Y_FRACTION,
    val currentVersionName: String = "1.3",
    val currentVersionCode: Int = 4,
    val updateCheckStatus: UpdateCheckStatus = UpdateCheckStatus.Idle,
    val updateDownloadProgress: UpdateDownloadProgress = UpdateDownloadProgress.Idle
)
