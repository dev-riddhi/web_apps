package com.webapp.riddhiramansarkar.com.viewmodel.webview

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webapp.riddhiramansarkar.com.media.WebMediaBridge
import com.webapp.riddhiramansarkar.com.media.YouTubeMusicPlaybackHelper
import com.webapp.riddhiramansarkar.com.model.AppRamMonitor
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.SavedSiteRepository
import com.webapp.riddhiramansarkar.com.model.WebTaskRegistry
import com.webapp.riddhiramansarkar.com.webview.BackgroundWebViewPool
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
            floatingMenuYFraction = initialFloatingPos.second,
            ytForceQuality = appSettingsStore.getYtForceQuality(),
            ytHideVideoInBackground = appSettingsStore.getYtMusicHideVideoInBackground(),
            ytForceHideVideo = appSettingsStore.getYtForceHideVideo()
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
                val isYtMusic = isActiveYouTubeMusic()
                _uiState.update {
                    it.copy(
                        floatingMenuMaxTransparencyPercent = appSettingsStore.getFloatingMenuMaxTransparencyPercent(),
                        floatingMenuXFraction = xFrac,
                        floatingMenuYFraction = yFrac,
                        ytForceQuality = appSettingsStore.getYtForceQuality(isYtMusic),
                        ytHideVideoInBackground = appSettingsStore.getYtMusicHideVideoInBackground(isYtMusic),
                        ytForceHideVideo = appSettingsStore.getYtForceHideVideo(isYtMusic)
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
        viewModelScope.launch {
            YouTubeMusicPlaybackHelper.audioStreamInfoBySiteId.collect { bySite ->
                val activeId = _uiState.value.selectedSite?.id ?: return@collect
                val info = bySite[activeId].orEmpty()
                _uiState.update { it.copy(ytAudioStreamInfo = info) }
            }
        }
        viewModelScope.launch {
            YouTubeMusicPlaybackHelper.qualitiesBySiteId.collect { bySite ->
                val activeId = _uiState.value.selectedSite?.id ?: return@collect
                val available = bySite[activeId].orEmpty()
                val currentQuality = _uiState.value.ytForceQuality
                val resolvedQuality = if (
                    available.isNotEmpty() &&
                    currentQuality != AppSettingsStore.DEFAULT_YT_FORCE_QUALITY &&
                    available.none { it.value == currentQuality }
                ) {
                    appSettingsStore.setYtForceQuality(
                        quality = available.first().value,
                        isYouTubeMusic = isActiveYouTubeMusic()
                    ).also {
                        BackgroundWebViewPool.syncYouTubeSettings(appSettingsStore)
                    }
                } else {
                    currentQuality
                }
                _uiState.update {
                    it.copy(
                        ytAvailableQualities = available,
                        ytForceQuality = resolvedQuality
                    )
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
        val isYtMusic = YouTubeMusicPlaybackHelper.isYouTubeMusicUrl(site.url)
        _uiState.update {
            it.copy(
                selectedSite = site,
                canGoBack = false,
                canGoForward = false,
                pageThemeColorArgb = null,
                ytForceQuality = appSettingsStore.getYtForceQuality(isYtMusic),
                ytHideVideoInBackground = appSettingsStore.getYtMusicHideVideoInBackground(isYtMusic),
                ytForceHideVideo = appSettingsStore.getYtForceHideVideo(isYtMusic),
                ytAvailableQualities = YouTubeMusicPlaybackHelper.qualitiesBySiteId.value[site.id].orEmpty(),
                ytAudioStreamInfo = YouTubeMusicPlaybackHelper.audioStreamInfoBySiteId.value[site.id].orEmpty()
            )
        }
    }

    fun openSiteById(siteId: String) {
        val site = latestDbSites.firstOrNull { it.id == siteId } ?: return
        openSite(site)
    }

    fun exitWebView(keepTaskEntry: Boolean = false) {
        val currentSite = _uiState.value.selectedSite
        if (currentSite != null && !keepTaskEntry && !currentSite.resolvedKeepRunningMode.keepStateOnHome) {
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

    fun closeCurrentSite() {
        val currentSite = _uiState.value.selectedSite ?: return
        WebTaskRegistry.remove(currentSite.id)
        BackgroundWebViewPool.destroy(currentSite.id)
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

    fun setYtForceQuality(quality: String) {
        val next = appSettingsStore.setYtForceQuality(quality, isActiveYouTubeMusic())
        _uiState.update { it.copy(ytForceQuality = next) }
        BackgroundWebViewPool.syncYouTubeSettings(appSettingsStore)
    }

    fun setYtHideVideoInBackground(enabled: Boolean) {
        val next = appSettingsStore.setYtMusicHideVideoInBackground(enabled, isActiveYouTubeMusic())
        _uiState.update { it.copy(ytHideVideoInBackground = next) }
        BackgroundWebViewPool.syncYouTubeSettings(appSettingsStore)
    }

    fun setYtForceHideVideo(enabled: Boolean) {
        val next = appSettingsStore.setYtForceHideVideo(enabled, isActiveYouTubeMusic())
        _uiState.update { it.copy(ytForceHideVideo = next) }
        BackgroundWebViewPool.syncYouTubeSettings(appSettingsStore)
    }

    private fun isActiveYouTubeMusic(): Boolean {
        val url = _uiState.value.selectedSite?.url ?: activePageUrl
        return YouTubeMusicPlaybackHelper.isYouTubeMusicUrl(url)
    }

    private fun sameHost(firstUrl: String, secondUrl: String): Boolean {
        val h1 = runCatching { URI(firstUrl).host?.removePrefix("www.")?.removePrefix("m.") }.getOrNull()
        val h2 = runCatching { URI(secondUrl).host?.removePrefix("www.")?.removePrefix("m.") }.getOrNull()
        return !h1.isNullOrBlank() && h1.equals(h2, ignoreCase = true)
    }
}
