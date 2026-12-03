package com.webapp.riddhiramansarkar.com.viewmodel.settings

import android.app.Application
import android.app.UiModeManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.AppUpdateInfo
import com.webapp.riddhiramansarkar.com.model.AppUpdateManager
import com.webapp.riddhiramansarkar.com.model.UpdateCheckStatus
import com.webapp.riddhiramansarkar.com.model.UpdateDownloadProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class AppSettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val appSettingsStore = AppSettingsStore(application)
    private val updateManager = AppUpdateManager(application)
    private val initialThemeMode = appSettingsStore.getThemeMode()
    private val appVersionInfo = getAppVersionInfo(application)

    private val _uiState = MutableStateFlow(
        AppSettingsUiState(
            themeMode = initialThemeMode,
            showRamCardOnHome = appSettingsStore.getShowRamCardOnHome(),
            floatingMenuMaxTransparencyPercent = appSettingsStore.getFloatingMenuMaxTransparencyPercent(),
            gridColumns = appSettingsStore.getGridColumns(),
            gridRows = appSettingsStore.getGridRows(),
            siteIconSizeDp = appSettingsStore.getSiteIconSizeDp(),
            currentVersionName = appVersionInfo.first,
            currentVersionCode = appVersionInfo.second
        )
    )
    val uiState: StateFlow<AppSettingsUiState> = _uiState.asStateFlow()

    init {
        applyAppNightMode(initialThemeMode)
        checkForUpdates(silent = true)
    }

    fun setThemeMode(mode: AppThemeMode) {
        val saved = appSettingsStore.setThemeMode(mode)
        applyAppNightMode(saved)
        _uiState.update { it.copy(themeMode = saved) }
    }

    fun setShowRamCardOnHome(enabled: Boolean) {
        val next = appSettingsStore.setShowRamCardOnHome(enabled)
        _uiState.update { it.copy(showRamCardOnHome = next) }
    }

    fun setFloatingMenuMaxTransparencyPercent(percent: Int) {
        val saved = appSettingsStore.setFloatingMenuMaxTransparencyPercent(percent)
        _uiState.update { it.copy(floatingMenuMaxTransparencyPercent = saved) }
    }

    fun increaseGridColumns() {
        val next = appSettingsStore.setGridColumns(_uiState.value.gridColumns + 1)
        _uiState.update { it.copy(gridColumns = next) }
    }

    fun decreaseGridColumns() {
        val next = appSettingsStore.setGridColumns(_uiState.value.gridColumns - 1)
        _uiState.update { it.copy(gridColumns = next) }
    }

    fun increaseGridRows() {
        val next = appSettingsStore.setGridRows(_uiState.value.gridRows + 1)
        _uiState.update { it.copy(gridRows = next) }
    }

    fun decreaseGridRows() {
        val next = appSettingsStore.setGridRows(_uiState.value.gridRows - 1)
        _uiState.update { it.copy(gridRows = next) }
    }

    fun increaseSiteIconSize() {
        val next = appSettingsStore.setSiteIconSizeDp(
            _uiState.value.siteIconSizeDp + AppSettingsStore.SITE_ICON_SIZE_STEP_DP
        )
        _uiState.update { it.copy(siteIconSizeDp = next) }
    }

    fun decreaseSiteIconSize() {
        val next = appSettingsStore.setSiteIconSizeDp(
            _uiState.value.siteIconSizeDp - AppSettingsStore.SITE_ICON_SIZE_STEP_DP
        )
        _uiState.update { it.copy(siteIconSizeDp = next) }
    }

    fun checkForUpdates(silent: Boolean = false) {
        if (_uiState.value.updateCheckStatus is UpdateCheckStatus.Checking) return
        _uiState.update { it.copy(updateCheckStatus = UpdateCheckStatus.Checking) }
        viewModelScope.launch {
            val result = updateManager.checkForUpdates(_uiState.value.currentVersionCode)
            result.onSuccess { info ->
                val status = if (info != null) {
                    UpdateCheckStatus.UpdateAvailable(info)
                } else {
                    UpdateCheckStatus.UpToDate
                }
                _uiState.update { it.copy(updateCheckStatus = status) }
            }.onFailure { err ->
                if (silent) {
                    _uiState.update { it.copy(updateCheckStatus = UpdateCheckStatus.Idle) }
                } else {
                    _uiState.update {
                        it.copy(
                            updateCheckStatus = UpdateCheckStatus.Error(
                                err.message ?: "Failed to check for updates"
                            )
                        )
                    }
                }
            }
        }
    }

    fun downloadAndInstallUpdate(updateInfo: AppUpdateInfo) {
        if (_uiState.value.updateDownloadProgress is UpdateDownloadProgress.Downloading ||
            _uiState.value.updateDownloadProgress is UpdateDownloadProgress.VerifyingChecksum
        ) return
        viewModelScope.launch {
            _uiState.update { it.copy(updateDownloadProgress = UpdateDownloadProgress.Downloading(0)) }
            val result = updateManager.downloadAndVerifyApk(updateInfo) { progress ->
                _uiState.update { it.copy(updateDownloadProgress = progress) }
            }
            result.onSuccess { apkFile ->
                _uiState.update {
                    it.copy(updateDownloadProgress = UpdateDownloadProgress.ReadyToInstall(apkFile, updateInfo))
                }
                if (updateManager.canRequestPackageInstalls()) {
                    updateManager.promptInstallApk(apkFile)
                } else {
                    updateManager.openInstallPermissionSettings()
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        updateDownloadProgress = UpdateDownloadProgress.Failed(
                            err.message ?: "Failed to download update"
                        )
                    )
                }
            }
        }
    }

    fun canRequestPackageInstalls(): Boolean = updateManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings() {
        updateManager.openInstallPermissionSettings()
    }

    fun promptInstallApk(apkFile: File) {
        updateManager.promptInstallApk(apkFile)
    }

    fun hasRequestedInitialNotificationPermission(): Boolean {
        return appSettingsStore.hasRequestedInitialNotificationPermission()
    }

    fun markInitialNotificationPermissionRequested() {
        appSettingsStore.markInitialNotificationPermissionRequested()
    }

    private fun applyAppNightMode(mode: AppThemeMode) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val uiModeManager = getApplication<Application>().getSystemService(UiModeManager::class.java)
            val nightMode = when (mode) {
                AppThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                AppThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                AppThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
            }
            uiModeManager?.setApplicationNightMode(nightMode)
        }
    }

    private fun getAppVersionInfo(application: Application): Pair<String, Int> {
        return runCatching {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                application.packageManager.getPackageInfo(
                    application.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                application.packageManager.getPackageInfo(application.packageName, 0)
            }
            val vName = packageInfo.versionName ?: "1.4"
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode
            }
            Pair(vName, vCode)
        }.getOrDefault(Pair("1.4", 5))
    }
}
