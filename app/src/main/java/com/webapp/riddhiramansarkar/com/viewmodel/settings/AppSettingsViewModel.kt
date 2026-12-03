package com.webapp.riddhiramansarkar.com.viewmodel.settings

import android.app.Application
import android.app.UiModeManager
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.AppUpdateInfo
import com.webapp.riddhiramansarkar.com.model.AppUpdateManager
import com.webapp.riddhiramansarkar.com.model.BulkSiteExportResult
import com.webapp.riddhiramansarkar.com.model.BulkSiteImportResult
import com.webapp.riddhiramansarkar.com.model.SavedSiteRepository
import com.webapp.riddhiramansarkar.com.model.SiteCookieExporter
import com.webapp.riddhiramansarkar.com.model.UpdateCheckStatus
import com.webapp.riddhiramansarkar.com.model.UpdateDownloadProgress
import com.webapp.riddhiramansarkar.com.webview.BackgroundWebViewPool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class AppSettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val appSettingsStore = AppSettingsStore(application)
    private val repository = SavedSiteRepository(application)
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
            showHiddenSitesTab = appSettingsStore.getShowHiddenSitesTab(),
            currentVersionName = appVersionInfo.first,
            currentVersionCode = appVersionInfo.second
        )
    )
    val uiState: StateFlow<AppSettingsUiState> = _uiState.asStateFlow()

    init {
        applyAppNightMode(initialThemeMode)
        checkForUpdates(silent = true)
        viewModelScope.launch {
            repository.observeSites().collect { sites ->
                _uiState.update { it.copy(hiddenSites = sites.filter { s -> s.hideSite }) }
            }
        }
    }

    suspend fun prepareAllSitesDataExport(): BulkSiteExportResult {
        val sites = repository.getAllSites()
        val storageBySiteId = LinkedHashMap<String, Pair<Map<String, String>, Map<String, String>>>()
        for (site in sites) {
            val webView = BackgroundWebViewPool.getWebView(site.id)
            if (webView != null) {
                storageBySiteId[site.id] = SiteCookieExporter.extractWebStorageFromWebView(webView)
            }
        }
        return withContext(Dispatchers.IO) {
            SiteCookieExporter.exportAllSitesData(
                sites = sites,
                storageBySiteId = storageBySiteId
            )
        }
    }

    suspend fun writeAllSitesExportToUri(destinationUri: Uri, jsonContent: String): Boolean {
        return withContext(Dispatchers.IO) {
            SiteCookieExporter.writeJsonToUri(getApplication(), destinationUri, jsonContent)
        }
    }

    suspend fun importAllSitesDataFromUri(sourceUri: Uri): BulkSiteImportResult {
        val sites = repository.getAllSites()
        val result = withContext(Dispatchers.IO) {
            SiteCookieExporter.importAllSitesDataFromUri(getApplication(), sourceUri, sites)
        }
        if (result.errorMessage == null) {
            for (entry in result.importedSites) {
                if (entry.importedCookieCount > 0 ||
                    entry.localStorage.isNotEmpty() ||
                    entry.sessionStorage.isNotEmpty()
                ) {
                    BackgroundWebViewPool.setPendingWebStorage(
                        siteId = entry.site.id,
                        localStorage = entry.localStorage,
                        sessionStorage = entry.sessionStorage
                    )
                    BackgroundWebViewPool.destroy(entry.site.id)
                }
            }
        }
        return result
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

    fun setShowHiddenSitesTab(enabled: Boolean) {
        val next = appSettingsStore.setShowHiddenSitesTab(enabled)
        _uiState.update { it.copy(showHiddenSitesTab = next) }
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
            val result = updateManager.fetchAllReleases()
            result.onSuccess { releases ->
                val latest = releases.firstOrNull()
                val status = when {
                    releases.isEmpty() -> UpdateCheckStatus.UpToDate
                    silent && latest != null && latest.versionCode <= _uiState.value.currentVersionCode ->
                        UpdateCheckStatus.Idle
                    else -> UpdateCheckStatus.ReleasesLoaded(releases = releases, selectedIndex = 0)
                }
                _uiState.update {
                    it.copy(
                        updateCheckStatus = status,
                        updateDownloadProgress = UpdateDownloadProgress.Idle
                    )
                }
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

    fun selectNewerRelease() {
        val current = _uiState.value.updateCheckStatus as? UpdateCheckStatus.ReleasesLoaded ?: return
        if (current.selectedIndex > 0) {
            _uiState.update {
                it.copy(
                    updateCheckStatus = current.copy(selectedIndex = current.selectedIndex - 1),
                    updateDownloadProgress = UpdateDownloadProgress.Idle
                )
            }
        }
    }

    fun selectPreviousRelease() {
        val current = _uiState.value.updateCheckStatus as? UpdateCheckStatus.ReleasesLoaded ?: return
        if (current.selectedIndex < current.releases.lastIndex) {
            _uiState.update {
                it.copy(
                    updateCheckStatus = current.copy(selectedIndex = current.selectedIndex + 1),
                    updateDownloadProgress = UpdateDownloadProgress.Idle
                )
            }
        }
    }

    fun downloadAndInstallUpdate(updateInfo: AppUpdateInfo) {
        if (_uiState.value.updateDownloadProgress is UpdateDownloadProgress.Downloading ||
            _uiState.value.updateDownloadProgress is UpdateDownloadProgress.VerifyingChecksum
        ) return
        val isDowngrade = updateInfo.versionCode < _uiState.value.currentVersionCode
        viewModelScope.launch {
            _uiState.update { it.copy(updateDownloadProgress = UpdateDownloadProgress.Downloading(0)) }
            val result = updateManager.downloadAndVerifyApk(updateInfo) { progress ->
                if (progress !is UpdateDownloadProgress.ReadyToInstall) {
                    _uiState.update { it.copy(updateDownloadProgress = progress) }
                }
            }
            result.onSuccess { apkFile ->
                if (isDowngrade) {
                    runCatching {
                        kotlinx.coroutines.withContext(Dispatchers.IO) {
                            updateManager.saveApkToDownloads(apkFile, updateInfo.versionName)
                        }
                    }.onSuccess { savedLocation ->
                        apkFile.delete()
                        _uiState.update {
                            it.copy(
                                updateDownloadProgress = UpdateDownloadProgress.ReadyToDowngrade(
                                    savedLocation = savedLocation,
                                    info = updateInfo
                                )
                            )
                        }
                    }.onFailure { err ->
                        _uiState.update {
                            it.copy(
                                updateDownloadProgress = UpdateDownloadProgress.Failed(
                                    err.message ?: "Failed to save APK to Downloads"
                                )
                            )
                        }
                    }
                } else {
                    _uiState.update {
                        it.copy(updateDownloadProgress = UpdateDownloadProgress.ReadyToInstall(apkFile, updateInfo))
                    }
                    if (updateManager.canRequestPackageInstalls()) {
                        updateManager.promptInstallApk(apkFile)
                    } else {
                        updateManager.openInstallPermissionSettings()
                    }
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

    fun promptUninstallSelf() {
        updateManager.promptUninstallSelf()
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
            val vName = packageInfo.versionName ?: "1.1"
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode
            }
            Pair(vName, vCode)
        }.getOrDefault(Pair("1.1", 1))
    }
}
