package com.webapp.riddhiramansarkar.com.viewmodel.settings

import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.UpdateCheckStatus
import com.webapp.riddhiramansarkar.com.model.UpdateDownloadProgress

data class AppSettingsUiState(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val showRamCardOnHome: Boolean = true,
    val floatingMenuMaxTransparencyPercent: Int = AppSettingsStore.DEFAULT_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT,
    val gridColumns: Int = AppSettingsStore.DEFAULT_GRID_COLUMNS,
    val gridRows: Int = AppSettingsStore.DEFAULT_GRID_ROWS,
    val siteIconSizeDp: Int = AppSettingsStore.DEFAULT_SITE_ICON_SIZE_DP,
    val showHiddenSitesTab: Boolean = true,
    val hiddenSites: List<SavedSiteEntity> = emptyList(),
    val currentVersionName: String = "1.2",
    val currentVersionCode: Double = 1.2,
    val updateCheckStatus: UpdateCheckStatus = UpdateCheckStatus.Idle,
    val updateDownloadProgress: UpdateDownloadProgress = UpdateDownloadProgress.Idle
)
