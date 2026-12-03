package com.webapp.riddhiramansarkar.com.viewmodel.webview

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webapp.riddhiramansarkar.com.media.WebMediaBridge
import com.webapp.riddhiramansarkar.com.model.AppRamMonitor
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.SavedSiteRepository
import com.webapp.riddhiramansarkar.com.model.WebTaskRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URI

class WebViewScreenViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SavedSiteRepository(application)
    private val appSettingsStore = AppSettingsStore(application)
    private val initialFloatingPos = appSettingsStore.getFloatingMenuPosition()

    val ramUsageMb: StateFlow<Int> = AppRamMonitor.ramUsageMb

    private val _uiState = MutableStateFlow(
        WebViewScreenUiState(
            floatingMenuMaxTransparencyPercent = appSettingsStore.getFloatingMenuMaxTransparencyPercent(),
            floatingMenuXFraction = initialFloatingPos.first,
            floatingMenuYFraction = initialFloatingPos.second
        )
    )
    val uiState: StateFlow<WebViewScreenUiState> = _uiState.asStateFlow()

    // Updated on main thread; read from WebView/ServiceWorker background threads.
    @Volatile
    var activePageUrl: String = ""
        private set

    @Volatile
    var activeAdBlockEnabled: Boolean = true
        private set

    private var latestDbSites: List<SavedSiteEntity> = emptyList()

    init {
        viewModelScope.launch {
            repository.observeSites().collect { dbSites ->
                latestDbSites = dbSites
                _uiState.update { current ->
                    val currentSelected = current.selectedSite ?: return@update current
                    val updated = dbSites.firstOrNull { it.id == currentSelected.id }
                    if (updated != null) {
                        activeAdBlockEnabled = updated.adBlockEnabled
                        current.copy(selectedSite = updated)
                    } else {
                        current
                    }
                }
            }
        }
        viewModelScope.launch {
            appSettingsStore.observeChanges().collect {
                val (xFrac, yFrac) = appSettingsStore.getFloatingMenuPosition()
                _uiState.update {
                    it.copy(
                        floatingMenuMaxTransparencyPercent = appSettingsStore.getFloatingMenuMaxTransparencyPercent(),
                        floatingMenuXFraction = xFrac,
                        floatingMenuYFraction = yFrac
                    )
                }
            }
        }
        viewModelScope.launch {
            WebTaskRegistry.tasks.collect { tasks ->
                val activeId = _uiState.value.selectedSite?.id ?: return@collect
                if (tasks.none { it.siteId == activeId }) {
                    exitWebView()
                }
            }
        }
    }

    fun openSite(site: SavedSiteEntity) {
        activePageUrl = site.url
        activeAdBlockEnabled = site.adBlockEnabled
        WebTaskRegistry.addOrUpdate(
            siteId = site.id,
            siteName = site.name,
            url = site.url,
            iconBytes = site.iconPng,
            keepRunningMode = site.resolvedKeepRunningMode,
            lockSite = site.lockSite || site.hideSite,
            hideSite = site.hideSite
        )
        _uiState.update {
            it.copy(
                selectedSite = site,
                canGoBack = false,
                canGoForward = false,
                pageThemeColorArgb = null
            )
        }
    }

    fun openSiteById(siteId: String) {
        val site = latestDbSites.firstOrNull { it.id == siteId } ?: return
        openSite(site)
    }

    fun exitWebView() {
        val currentSite = _uiState.value.selectedSite
        if (currentSite != null && !currentSite.resolvedKeepRunningMode.keepStateOnHome) {
            WebTaskRegistry.remove(currentSite.id)
        }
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

    fun onPageUrlChanged(url: String) {
        activePageUrl = url
    }

    fun onNavigationStateChanged(canGoBack: Boolean, canGoForward: Boolean) {
        _uiState.update { it.copy(canGoBack = canGoBack, canGoForward = canGoForward) }
    }

    fun onPageThemeColorChanged(argb: Int?) {
        _uiState.update { it.copy(pageThemeColorArgb = argb) }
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

    fun saveFloatingMenuPosition(xFraction: Float, yFraction: Float) {
        val (savedX, savedY) = appSettingsStore.setFloatingMenuPosition(xFraction, yFraction)
        _uiState.update {
            it.copy(
                floatingMenuXFraction = savedX,
                floatingMenuYFraction = savedY
            )
        }
    }

    private fun sameHost(firstUrl: String, secondUrl: String): Boolean {
        val h1 = runCatching { URI(firstUrl).host?.removePrefix("www.")?.removePrefix("m.") }.getOrNull()
        val h2 = runCatching { URI(secondUrl).host?.removePrefix("www.")?.removePrefix("m.") }.getOrNull()
        return !h1.isNullOrBlank() && h1.equals(h2, ignoreCase = true)
    }
}
