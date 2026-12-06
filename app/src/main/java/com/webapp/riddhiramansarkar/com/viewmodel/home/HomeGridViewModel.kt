package com.webapp.riddhiramansarkar.com.viewmodel.home

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webapp.riddhiramansarkar.com.AdBlockEngine
import com.webapp.riddhiramansarkar.com.model.AppRamMonitor
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.CookieDeleteResult
import com.webapp.riddhiramansarkar.com.model.CookieExportResult
import com.webapp.riddhiramansarkar.com.model.CookieImportResult
import com.webapp.riddhiramansarkar.com.model.DeviceCpuArch
import com.webapp.riddhiramansarkar.com.model.DeviceMaskProfile
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.SavedSiteRepository
import com.webapp.riddhiramansarkar.com.model.SiteCookieExporter
import com.webapp.riddhiramansarkar.com.model.SiteKeepRunningMode
import com.webapp.riddhiramansarkar.com.model.WebTaskRegistry
import com.webapp.riddhiramansarkar.com.webview.BackgroundWebViewPool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class HomeGridViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SavedSiteRepository(application)
    private val appSettingsStore = AppSettingsStore(application)
    private val gridMoveMutex = Mutex()
    private var adBlockInitStarted = false

    val ramUsageMb: StateFlow<Int> = AppRamMonitor.ramUsageMb

    private val _uiState = MutableStateFlow(
        HomeGridUiState(
            gridColumns = appSettingsStore.getGridColumns(),
            gridRows = appSettingsStore.getGridRows(),
            siteIconSizeDp = appSettingsStore.getSiteIconSizeDp(),
            showRamCardOnHome = appSettingsStore.getShowRamCardOnHome(),
            runningTasks = WebTaskRegistry.tasks.value
        )
    )
    val uiState: StateFlow<HomeGridUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureSeededAndFetchMissingIcons()
        }
        viewModelScope.launch {
            repository.observeSites().collect { dbSites ->
                if (!adBlockInitStarted && dbSites.any { it.adBlockEnabled }) {
                    adBlockInitStarted = true
                    launch(Dispatchers.IO) { AdBlockEngine.ensureInitialized() }
                }
                _uiState.update { current ->
                    val refreshedSettingsSite = current.settingsSite?.let { open ->
                        dbSites.firstOrNull { it.id == open.id }
                    }
                    if (current.draggingId == null) {
                        current.copy(
                            sites = dbSites.filter { !it.hideSite },
                            settingsSite = refreshedSettingsSite
                        )
                    } else {
                        current.copy(settingsSite = refreshedSettingsSite)
                    }
                }
            }
        }
        viewModelScope.launch {
            WebTaskRegistry.tasks.collect { tasks ->
                _uiState.update { it.copy(runningTasks = tasks) }
            }
        }
        viewModelScope.launch {
            appSettingsStore.observeChanges().collect {
                _uiState.update {
                    it.copy(
                        gridColumns = appSettingsStore.getGridColumns(),
                        gridRows = appSettingsStore.getGridRows(),
                        siteIconSizeDp = appSettingsStore.getSiteIconSizeDp(),
                        showRamCardOnHome = appSettingsStore.getShowRamCardOnHome()
                    )
                }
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

    fun finishDragging() {
        _uiState.update { it.copy(draggingId = null) }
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
                WebTaskRegistry.remove(site.id)
                repository.updateSite(site, name, url)
                _uiState.update { it.copy(editingSite = null) }
            } finally {
                _uiState.update { it.copy(isSavingSite = false) }
            }
        }
    }

    fun deleteSite(site: SavedSiteEntity) {
        BackgroundWebViewPool.destroy(site.id)
        WebTaskRegistry.remove(site.id)
        _uiState.update { it.copy(menuSiteId = null) }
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
        keepRunningMode: SiteKeepRunningMode,
        deviceMaskProfile: String,
        deviceCpuArch: String,
        lockSite: Boolean,
        hideSite: Boolean
    ) {
        viewModelScope.launch {
            repository.updateSiteSettings(
                siteId = siteId,
                adBlockEnabled = adBlockEnabled,
                javaScriptEnabled = javaScriptEnabled,
                keepRunningMode = keepRunningMode,
                deviceMaskProfile = deviceMaskProfile,
                deviceCpuArch = deviceCpuArch,
                lockSite = lockSite,
                hideSite = hideSite
            )
            if (!keepRunningMode.keepStateOnHome) {
                WebTaskRegistry.remove(siteId)
                BackgroundWebViewPool.destroy(siteId)
            } else {
                WebTaskRegistry.updateKeepRunningMode(siteId, keepRunningMode)
                WebTaskRegistry.updateSecurity(siteId, lockSite || hideSite, hideSite)
                BackgroundWebViewPool.updateDeviceMaskAndReload(
                    context = getApplication(),
                    siteId = siteId,
                    profile = DeviceMaskProfile.fromStorage(deviceMaskProfile),
                    cpuArch = DeviceCpuArch.fromStorage(deviceCpuArch)
                )
            }
        }
    }

    suspend fun prepareCookieExport(site: SavedSiteEntity): CookieExportResult {
        val activeWebView = BackgroundWebViewPool.getWebView(site.id)
        val (localStorage, sessionStorage) = if (activeWebView != null) {
            SiteCookieExporter.extractWebStorageFromWebView(activeWebView)
        } else {
            emptyMap<String, String>() to emptyMap()
        }
        return withContext(Dispatchers.IO) {
            SiteCookieExporter.exportSiteCookies(
                site = site,
                localStorage = localStorage,
                sessionStorage = sessionStorage
            )
        }
    }

    suspend fun writeCookieExportToUri(destinationUri: Uri, jsonContent: String): Boolean {
        return withContext(Dispatchers.IO) {
            SiteCookieExporter.writeJsonToUri(getApplication(), destinationUri, jsonContent)
        }
    }

    suspend fun importCookiesFromUri(sourceUri: Uri, site: SavedSiteEntity): CookieImportResult {
        val result = withContext(Dispatchers.IO) {
            SiteCookieExporter.importSiteCookiesFromUri(getApplication(), sourceUri, site)
        }
        if (result.errorMessage == null &&
            (result.importedCount > 0 || result.localStorageCount > 0 || result.sessionStorageCount > 0)
        ) {
            BackgroundWebViewPool.setPendingWebStorage(
                siteId = site.id,
                localStorage = result.localStorage,
                sessionStorage = result.sessionStorage
            )
            BackgroundWebViewPool.destroy(site.id)
        }
        return result
    }

    fun deleteCookiesForSite(site: SavedSiteEntity): CookieDeleteResult {
        val result = SiteCookieExporter.deleteSiteCookies(site)
        SiteCookieExporter.clearWebStorage(BackgroundWebViewPool.getWebView(site.id), site.url)
        BackgroundWebViewPool.clearPendingWebStorage(site.id)
        BackgroundWebViewPool.destroy(site.id)
        return result
    }
}
