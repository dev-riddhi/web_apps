package com.webapp.riddhiramansarkar.com.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.os.Debug
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webapp.riddhiramansarkar.com.AdBlockEngine
import com.webapp.riddhiramansarkar.com.media.WebMediaBridge
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.SavedSiteRepository
import com.webapp.riddhiramansarkar.com.ui.view.BackgroundWebViewPool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URI

class WebAppsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SavedSiteRepository(application)
    private val appSettingsStore = AppSettingsStore(application)

    private val _uiState = MutableStateFlow(
        WebAppsUiState(
            ramUsageMb = readAppRamUsageMb(),
            cameraPaddingExtraDp = appSettingsStore.getCameraPaddingExtraDp()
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

    init {
        viewModelScope.launch(Dispatchers.IO) {
            AdBlockEngine.ensureInitialized()
        }
        viewModelScope.launch {
            repository.ensureSeededAndFetchMissingIcons()
        }
        viewModelScope.launch {
            repository.observeSites().collect { dbSites ->
                latestDbSites = dbSites
                _uiState.update { current ->
                    if (current.draggingId == null) {
                        current.copy(sites = dbSites)
                    } else {
                        current
                    }
                }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                val ram = withContext(Dispatchers.Default) { readAppRamUsageMb() }
                _uiState.update { it.copy(ramUsageMb = ram) }
                delay(1500L)
            }
        }
    }

    fun openSite(site: SavedSiteEntity) {
        activePageUrl = site.url
        activeAdBlockEnabled = site.adBlockEnabled
        _uiState.update {
            it.copy(
                menuSiteId = null,
                selectedSite = site,
                canGoBack = false,
                canGoForward = false,
                pageThemeColorArgb = null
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

    fun increaseCameraPadding() {
        val next = appSettingsStore.setCameraPaddingExtraDp(
            _uiState.value.cameraPaddingExtraDp + AppSettingsStore.CAMERA_PADDING_STEP_DP
        )
        _uiState.update { it.copy(cameraPaddingExtraDp = next) }
    }

    fun decreaseCameraPadding() {
        val next = appSettingsStore.setCameraPaddingExtraDp(
            _uiState.value.cameraPaddingExtraDp - AppSettingsStore.CAMERA_PADDING_STEP_DP
        )
        _uiState.update { it.copy(cameraPaddingExtraDp = next) }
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
        WebMediaBridge.updateSiteIcon(icon)
        val activeSite = _uiState.value.selectedSite ?: return
        if (sameHost(activeSite.url, pageUrl)) {
            viewModelScope.launch {
                repository.updateIconFromBitmap(activeSite.id, icon)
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

    fun swapSites(fromIndex: Int, toIndex: Int) {
        val currentSites = _uiState.value.sites
        if (fromIndex !in currentSites.indices || toIndex !in currentSites.indices || fromIndex == toIndex) {
            return
        }
        val first = currentSites[fromIndex]
        val second = currentSites[toIndex]
        val updated = currentSites.toMutableList().apply {
            this[fromIndex] = second.copy(position = first.position)
            this[toIndex] = first.copy(position = second.position)
        }
        _uiState.update { it.copy(sites = updated) }
        viewModelScope.launch {
            repository.swapPositions(first, second)
        }
    }

    fun finishDragging() {
        _uiState.update { it.copy(draggingId = null) }
    }

    fun openAddDialog() {
        _uiState.update { it.copy(showAddDialog = true) }
    }

    fun dismissAddDialog() {
        if (!_uiState.value.isSavingSite) {
            _uiState.update { it.copy(showAddDialog = false) }
        }
    }

    fun saveNewSite(name: String, url: String) {
        if (_uiState.value.isSavingSite || url.isBlank()) return
        _uiState.update { it.copy(isSavingSite = true) }
        viewModelScope.launch {
            try {
                repository.addSite(name, url)
                _uiState.update { it.copy(showAddDialog = false) }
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
                repository.updateSite(site, name, url)
                _uiState.update { it.copy(editingSite = null) }
            } finally {
                _uiState.update { it.copy(isSavingSite = false) }
            }
        }
    }

    fun deleteSite(site: SavedSiteEntity) {
        BackgroundWebViewPool.destroy(site.id)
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
        keepRunningInBackground: Boolean
    ) {
        if (!keepRunningInBackground) {
            BackgroundWebViewPool.destroy(siteId)
        }
        viewModelScope.launch {
            repository.updateSiteSettings(
                siteId = siteId,
                adBlockEnabled = adBlockEnabled,
                javaScriptEnabled = javaScriptEnabled,
                keepRunningInBackground = keepRunningInBackground
            )
            _uiState.update { it.copy(settingsSite = null) }
        }
    }

    fun openAppSettings() {
        _uiState.update { it.copy(showAppSettingsDialog = true) }
    }

    fun dismissAppSettings() {
        _uiState.update { it.copy(showAppSettingsDialog = false) }
    }

    private fun readAppRamUsageMb(): Int {
        val memInfo = Debug.MemoryInfo()
        Debug.getMemoryInfo(memInfo)
        return (memInfo.totalPss / 1024f).toInt().coerceAtLeast(1)
    }

    private fun sameHost(firstUrl: String, secondUrl: String): Boolean {
        val h1 = runCatching { URI(firstUrl).host?.removePrefix("www.")?.removePrefix("m.") }.getOrNull()
        val h2 = runCatching { URI(secondUrl).host?.removePrefix("www.")?.removePrefix("m.") }.getOrNull()
        return !h1.isNullOrBlank() && h1.equals(h2, ignoreCase = true)
    }
}
