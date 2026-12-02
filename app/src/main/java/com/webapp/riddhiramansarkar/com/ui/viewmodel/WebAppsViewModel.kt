package com.webapp.riddhiramansarkar.com.ui.viewmodel

import android.app.Application
import android.app.UiModeManager
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Debug
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webapp.riddhiramansarkar.com.AdBlockEngine
import com.webapp.riddhiramansarkar.com.media.WebMediaBridge
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.AppUpdateInfo
import com.webapp.riddhiramansarkar.com.model.AppUpdateManager
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.SavedSiteRepository
import com.webapp.riddhiramansarkar.com.model.UpdateCheckStatus
import com.webapp.riddhiramansarkar.com.model.UpdateDownloadProgress
import com.webapp.riddhiramansarkar.com.model.WebTaskLinkedList
import com.webapp.riddhiramansarkar.com.ui.view.BackgroundWebViewPool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI

class WebAppsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SavedSiteRepository(application)
    private val appSettingsStore = AppSettingsStore(application)
    private val updateManager = AppUpdateManager(application)
    private val runningTasksLinkedList = WebTaskLinkedList()
    private val gridMoveMutex = Mutex()
    private val initialThemeMode = appSettingsStore.getThemeMode()
    private val initialFloatingMenuPos = appSettingsStore.getFloatingMenuPosition()
    private val reusableMemInfo = Debug.MemoryInfo()
    private var ramPollingJob: Job? = null

    private val appVersionInfo = getAppVersionInfo(application)
    private val installedVersionName = appVersionInfo.first
    private val installedVersionCode = appVersionInfo.second

    private val _ramUsageMb = MutableStateFlow(readAppRamUsageMb())
    val ramUsageMb: StateFlow<Int> = _ramUsageMb.asStateFlow()

    private val _uiState = MutableStateFlow(
        WebAppsUiState(
            gridColumns = appSettingsStore.getGridColumns(),
            gridRows = appSettingsStore.getGridRows(),
            siteIconSizeDp = appSettingsStore.getSiteIconSizeDp(),
            showRamCardOnHome = appSettingsStore.getShowRamCardOnHome(),
            themeMode = initialThemeMode,
            floatingMenuMaxTransparencyPercent = appSettingsStore.getFloatingMenuMaxTransparencyPercent(),
            floatingMenuXFraction = initialFloatingMenuPos.first,
            floatingMenuYFraction = initialFloatingMenuPos.second,
            currentVersionName = installedVersionName,
            currentVersionCode = installedVersionCode
        )
    )
    val uiState: StateFlow<WebAppsUiState> = _uiState.asStateFlow()

    // Updated on the main thread; read from WebView/ServiceWorker background threads.
    @Volatile
    var activePageUrl: String = ""
        private set

    @Volatile
    var activeAdBlockEnabled: Boolean = true
        private set

    private var latestDbSites: List<SavedSiteEntity> = emptyList()
    private var adBlockInitStarted = false

    init {
        applyAppNightMode(initialThemeMode)
        viewModelScope.launch {
            repository.ensureSeededAndFetchMissingIcons()
        }
        viewModelScope.launch {
            repository.observeSites().collect { dbSites ->
                latestDbSites = dbSites
                if (!adBlockInitStarted && dbSites.any { it.adBlockEnabled }) {
                    adBlockInitStarted = true
                    launch(Dispatchers.IO) { AdBlockEngine.ensureInitialized() }
                }
                _uiState.update { current ->
                    val refreshedSelected = current.selectedSite?.let { sel ->
                        dbSites.firstOrNull { it.id == sel.id } ?: sel
                    }
                    if (current.draggingId == null) {
                        current.copy(sites = dbSites, selectedSite = refreshedSelected)
                    } else {
                        current.copy(selectedSite = refreshedSelected)
                    }
                }
            }
        }
        checkForUpdates(silent = true)
    }

    fun setForegroundActive(isForeground: Boolean) {
        if (isForeground) {
            if (ramPollingJob?.isActive == true) return
            ramPollingJob = viewModelScope.launch {
                while (isActive) {
                    val ram = withContext(Dispatchers.Default) { readAppRamUsageMb() }
                    if (_ramUsageMb.value != ram) {
                        _ramUsageMb.value = ram
                    }
                    delay(4000L)
                }
            }
        } else {
            ramPollingJob?.cancel()
            ramPollingJob = null
        }
    }

    fun checkForUpdates(silent: Boolean = false) {
        _uiState.update { it.copy(updateCheckStatus = UpdateCheckStatus.Checking) }
        viewModelScope.launch {
            val result = updateManager.checkForUpdates(installedVersionCode)
            result.onSuccess { updateInfo ->
                if (updateInfo != null) {
                    _uiState.update { it.copy(updateCheckStatus = UpdateCheckStatus.UpdateAvailable(updateInfo)) }
                } else {
                    _uiState.update { it.copy(updateCheckStatus = UpdateCheckStatus.UpToDate) }
                }
            }.onFailure { error ->
                if (!silent) {
                    _uiState.update {
                        it.copy(updateCheckStatus = UpdateCheckStatus.Error(error.message ?: "Failed to check for updates"))
                    }
                } else {
                    _uiState.update { it.copy(updateCheckStatus = UpdateCheckStatus.Idle) }
                }
            }
        }
    }

    fun downloadAndInstallUpdate(updateInfo: AppUpdateInfo) {
        _uiState.update {
            it.copy(updateDownloadProgress = UpdateDownloadProgress.Downloading(0))
        }
        viewModelScope.launch {
            val result = updateManager.downloadAndVerifyApk(updateInfo) { progress ->
                _uiState.update { it.copy(updateDownloadProgress = progress) }
            }
            result.onSuccess { apkFile ->
                if (updateManager.canRequestPackageInstalls()) {
                    updateManager.promptInstallApk(apkFile)
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(updateDownloadProgress = UpdateDownloadProgress.Failed(error.message ?: "Download/Verification failed"))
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

    fun openSite(site: SavedSiteEntity) {
        activePageUrl = site.url
        activeAdBlockEnabled = site.adBlockEnabled
        runningTasksLinkedList.addOrUpdate(
            siteId = site.id,
            siteName = site.name,
            url = site.url,
            iconBytes = site.iconPng,
            keepRunningOnExitOrLock = site.keepRunningInBackground
        )
        _uiState.update {
            it.copy(
                menuSiteId = null,
                selectedSite = site,
                runningTasks = runningTasksLinkedList.toList(),
                canGoBack = false,
                canGoForward = false,
                pageThemeColorArgb = null
            )
        }
    }

    fun openRunningTasksOverlay() {
        _uiState.update { it.copy(showRunningTasksOverlay = true, runningTasks = runningTasksLinkedList.toList()) }
    }

    fun dismissRunningTasksOverlay() {
        _uiState.update { it.copy(showRunningTasksOverlay = false) }
    }

    fun openTaskFromOverlay(siteId: String) {
        val site = latestDbSites.firstOrNull { it.id == siteId }
        if (site != null) {
            _uiState.update { it.copy(showRunningTasksOverlay = false) }
            openSite(site)
        }
    }

    fun closeRunningTask(siteId: String) {
        runningTasksLinkedList.remove(siteId)
        BackgroundWebViewPool.destroy(siteId)
        _uiState.update { current ->
            val updatedSelected = if (current.selectedSite?.id == siteId) null else current.selectedSite
            current.copy(
                selectedSite = updatedSelected,
                runningTasks = runningTasksLinkedList.toList()
            )
        }
    }

    fun closeAllRunningTasks() {
        runningTasksLinkedList.clear()
        BackgroundWebViewPool.destroyAll()
        _uiState.update {
            it.copy(
                selectedSite = null,
                showRunningTasksOverlay = false,
                runningTasks = emptyList()
            )
        }
    }

    fun exitWebView() {
        activePageUrl = ""
        activeAdBlockEnabled = true
        _uiState.update {
            it.copy(
                selectedSite = null,
                canGoBack = false,
                canGoForward = false,
                pageThemeColorArgb = null
            )
        }
    }

    fun onPageThemeColorChanged(argb: Int?) {
        _uiState.update { it.copy(pageThemeColorArgb = argb) }
    }

    fun setShowRamCardOnHome(enabled: Boolean) {
        val next = appSettingsStore.setShowRamCardOnHome(enabled)
        _uiState.update { it.copy(showRamCardOnHome = next) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        val saved = appSettingsStore.setThemeMode(mode)
        applyAppNightMode(saved)
        _uiState.update { it.copy(themeMode = saved) }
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

    fun setFloatingMenuMaxTransparencyPercent(percent: Int) {
        val saved = appSettingsStore.setFloatingMenuMaxTransparencyPercent(percent)
        _uiState.update { it.copy(floatingMenuMaxTransparencyPercent = saved) }
    }

    fun saveFloatingMenuPosition(xFraction: Float, yFraction: Float) {
        val (savedX, savedY) = appSettingsStore.setFloatingMenuPosition(xFraction, yFraction)
        _uiState.update {
            it.copy(
                floatingMenuXFraction = savedX,
                floatingMenuYFraction = savedY
            )
        }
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

    fun onPageUrlChanged(url: String) {
        activePageUrl = url
    }

    fun onNavigationStateChanged(canGoBack: Boolean, canGoForward: Boolean) {
        _uiState.update {
            it.copy(canGoBack = canGoBack, canGoForward = canGoForward)
        }
    }

    fun onWebIconReceived(pageUrl: String, icon: Bitmap) {
        val activeSite = _uiState.value.selectedSite ?: return
        val persistedSite = latestDbSites.firstOrNull { it.id == activeSite.id } ?: activeSite
        if (persistedSite.iconPng != null) return

        WebMediaBridge.updateSiteIcon(icon)
        if (sameHost(activeSite.url, pageUrl)) {
            viewModelScope.launch {
                repository.updateIconIfMissingFromBitmap(activeSite.id, icon)
            }
        }
    }

    fun openSiteMenu(siteId: String) {
        _uiState.update { it.copy(menuSiteId = siteId) }
    }

    fun dismissSiteMenu() {
        _uiState.update { it.copy(menuSiteId = null) }
    }

    fun startDragging(siteId: String) {
        _uiState.update { it.copy(menuSiteId = null, draggingId = siteId) }
    }

    fun moveOrSwapSite(fromSlot: Int, toSlot: Int) {
        if (fromSlot < 0 || toSlot < 0 || fromSlot == toSlot) return
        val currentSites = _uiState.value.sites
        val movingSite = currentSites.firstOrNull { it.position == fromSlot } ?: return
        val occupantSite = currentSites.firstOrNull { it.position == toSlot && it.id != movingSite.id }
        val updated = currentSites.map { site ->
            when (site.id) {
                movingSite.id -> site.copy(position = toSlot)
                occupantSite?.id -> site.copy(position = fromSlot)
                else -> site
            }
        }.sortedBy { it.position }
        _uiState.update { it.copy(sites = updated) }
        viewModelScope.launch {
            gridMoveMutex.withLock {
                repository.moveToSlot(
                    movingId = movingSite.id,
                    fromSlot = fromSlot,
                    toSlot = toSlot,
                    occupantId = occupantSite?.id
                )
            }
        }
    }

    fun finishDragging() {
        _uiState.update { it.copy(draggingId = null) }
    }

    fun openAddDialog(targetSlot: Int? = null) {
        _uiState.update { it.copy(menuSiteId = null, showAddDialog = true, addTargetSlot = targetSlot) }
    }

    fun dismissAddDialog() {
        if (!_uiState.value.isSavingSite) {
            _uiState.update { it.copy(showAddDialog = false, addTargetSlot = null) }
        }
    }

    fun saveNewSite(name: String, url: String) {
        if (_uiState.value.isSavingSite || url.isBlank()) return
        val targetSlot = _uiState.value.addTargetSlot
        _uiState.update { it.copy(isSavingSite = true) }
        viewModelScope.launch {
            try {
                repository.addSite(name, url, targetSlot)
                _uiState.update { it.copy(showAddDialog = false, addTargetSlot = null) }
            } finally {
                _uiState.update { it.copy(isSavingSite = false) }
            }
        }
    }

    fun openEditDialog(site: SavedSiteEntity) {
        _uiState.update { it.copy(menuSiteId = null, editingSite = site) }
    }

    fun dismissEditDialog() {
        if (!_uiState.value.isSavingSite) {
            _uiState.update { it.copy(editingSite = null) }
        }
    }

    fun saveEditedSite(site: SavedSiteEntity, name: String, url: String) {
        if (_uiState.value.isSavingSite || url.isBlank()) return
        _uiState.update { it.copy(isSavingSite = true) }
        viewModelScope.launch {
            try {
                BackgroundWebViewPool.destroy(site.id)
                runningTasksLinkedList.remove(site.id)
                repository.updateSite(site, name, url)
                _uiState.update { it.copy(editingSite = null, runningTasks = runningTasksLinkedList.toList()) }
            } finally {
                _uiState.update { it.copy(isSavingSite = false) }
            }
        }
    }

    fun deleteSite(site: SavedSiteEntity) {
        BackgroundWebViewPool.destroy(site.id)
        runningTasksLinkedList.remove(site.id)
        _uiState.update { it.copy(menuSiteId = null, runningTasks = runningTasksLinkedList.toList()) }
        viewModelScope.launch {
            repository.deleteSite(site.id)
        }
    }

    fun openSiteSettings(site: SavedSiteEntity) {
        _uiState.update { it.copy(menuSiteId = null, settingsSite = site) }
    }

    fun dismissSiteSettings() {
        _uiState.update { it.copy(settingsSite = null) }
    }

    fun saveSiteSettings(
        siteId: String,
        adBlockEnabled: Boolean,
        javaScriptEnabled: Boolean,
        keepRunningInBackground: Boolean,
        deviceMaskProfile: String,
        deviceCpuArch: String
    ) {
        viewModelScope.launch {
            repository.updateSiteSettings(
                siteId = siteId,
                adBlockEnabled = adBlockEnabled,
                javaScriptEnabled = javaScriptEnabled,
                keepRunningInBackground = keepRunningInBackground,
                deviceMaskProfile = deviceMaskProfile,
                deviceCpuArch = deviceCpuArch
            )
            val updatedNode = runningTasksLinkedList.find(siteId)
            if (updatedNode != null) {
                updatedNode.keepRunningOnExitOrLock = keepRunningInBackground
            }
            _uiState.update { it.copy(settingsSite = null, runningTasks = runningTasksLinkedList.toList()) }
        }
    }

    fun openAppSettings() {
        _uiState.update { it.copy(showAppSettingsDialog = true) }
    }

    fun dismissAppSettings() {
        _uiState.update { it.copy(showAppSettingsDialog = false) }
    }

    @Synchronized
    private fun readAppRamUsageMb(): Int {
        Debug.getMemoryInfo(reusableMemInfo)
        return (reusableMemInfo.totalPss / 1024f).toInt().coerceAtLeast(1)
    }

    private fun sameHost(firstUrl: String, secondUrl: String): Boolean {
        val h1 = runCatching { URI(firstUrl).host?.removePrefix("www.")?.removePrefix("m.") }.getOrNull()
        val h2 = runCatching { URI(secondUrl).host?.removePrefix("www.")?.removePrefix("m.") }.getOrNull()
        return !h1.isNullOrBlank() && h1.equals(h2, ignoreCase = true)
    }

    private fun getAppVersionInfo(application: Application): Pair<String, Int> {
        return runCatching {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                application.packageManager.getPackageInfo(application.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                application.packageManager.getPackageInfo(application.packageName, 0)
            }
            val vName = packageInfo.versionName ?: "1.3"
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode
            }
            Pair(vName, vCode)
        }.getOrDefault(Pair("1.3", 4))
    }
}
