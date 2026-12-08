package com.webapp.riddhiramansarkar.com.webview

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.view.ContextThemeWrapper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewFeature
import com.webapp.riddhiramansarkar.com.AdBlockEngine
import com.webapp.riddhiramansarkar.com.R
import com.webapp.riddhiramansarkar.com.adblock.PrivacyTrackerGuard
import com.webapp.riddhiramansarkar.com.adblock.WebPageThemeBridge
import com.webapp.riddhiramansarkar.com.adblock.WebRequestBlocker
import com.webapp.riddhiramansarkar.com.adblock.YouTubeAdBlocker
import com.webapp.riddhiramansarkar.com.media.WebMediaBridge
import com.webapp.riddhiramansarkar.com.media.YouTubeMusicPlaybackHelper
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.DeviceCpuArch
import com.webapp.riddhiramansarkar.com.model.DeviceMaskProfile
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.SiteCookieExporter
import com.webapp.riddhiramansarkar.com.model.SiteKeepRunningMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

class WebViewSessionCallbacks(
    var getActivePageUrl: () -> String = { "" },
    var onActivePageUrlChanged: (String) -> Unit = {},
    var onNavigationStateChanged: (Boolean, Boolean) -> Unit = { _, _ -> },
    var onPageLoadedChanged: (Boolean) -> Unit = {},
    var onPageFinished: () -> Unit = {},
    var onPageThemeColorChanged: (Int?) -> Unit = {},
    var onNeedNotificationPermission: () -> Unit = {},
    var onIconReceived: (String, Bitmap) -> Unit = { _, _ -> },
    var onShowCustomView: (View?, WebChromeClient.CustomViewCallback?) -> Unit = { _, _ -> },
    var onHideCustomView: () -> Unit = {}
)

class RetainedWebSession(
    val siteId: String,
    val initialUrl: String,
    var adBlockEnabled: Boolean,
    var javaScriptEnabled: Boolean,
    var deviceMaskProfile: DeviceMaskProfile,
    var deviceCpuArch: DeviceCpuArch,
    var keepRunningMode: SiteKeepRunningMode,
    val contextWrapper: MutableContextWrapper,
    val webView: BackgroundAwareWebView,
    val callbacks: WebViewSessionCallbacks,
    var isPageLoaded: Boolean = false,
    var currentUrl: String = initialUrl,
    var lastThemeColorArgb: Int? = null,
    var lastAppliedDarkTheme: Boolean = false,
    var hasLoadedSiteIcon: Boolean = false,
    var lastCosmeticCssUrl: String? = null,
    var isLockedSite: Boolean = false,
    var preservePausedOnNextRelease: Boolean = false
)

enum class ActivityLifecycleEvent {
    ON_CREATE,
    ON_START,
    ON_RESUME,
    ON_PAUSE,
    ON_STOP,
    ON_RESTART,
    ON_DESTROY
}

object BackgroundWebViewPool {
    private val sessions = mutableMapOf<String, RetainedWebSession>()
    private val emptyCosmeticHosts = ConcurrentHashMap.newKeySet<String>()
    private val pendingWebStorage =
        ConcurrentHashMap<String, Pair<Map<String, String>, Map<String, String>>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var currentThemeMode: AppThemeMode = AppThemeMode.SYSTEM
    private var currentIsDarkTheme: Boolean = false
    private var hostLayout: BackgroundWebViewHostLayout? = null

    fun attachHostLayout(host: BackgroundWebViewHostLayout) {
        hostLayout = host
        for (session in sessions.values) {
            attachWebViewToHost(session.webView, host)
        }
    }

    fun detachHostLayout(host: BackgroundWebViewHostLayout) {
        if (hostLayout === host) {
            hostLayout = null
        }
    }

    private fun attachWebViewToHost(webView: WebView, host: BackgroundWebViewHostLayout) {
        if (webView.parent !== host) {
            (webView.parent as? ViewGroup)?.removeView(webView)
            host.addView(
                webView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun acquire(
        context: Context,
        site: SavedSiteEntity,
        themeMode: AppThemeMode,
        isDarkTheme: Boolean,
        webBgColor: Int,
        callbacks: WebViewSessionCallbacks
    ): RetainedWebSession {
        currentThemeMode = themeMode
        currentIsDarkTheme = isDarkTheme
        val maskProfile = DeviceMaskProfile.fromStorage(site.deviceMaskProfile)
        val cpuArch = DeviceCpuArch.fromStorage(site.deviceCpuArch)
        val keepMode = site.resolvedKeepRunningMode
        val webContext = themedWebContext(context, themeMode, isDarkTheme)
        val existing = sessions[site.id]
        if (existing != null &&
            existing.initialUrl == site.url
        ) {
            existing.adBlockEnabled = site.adBlockEnabled
            existing.javaScriptEnabled = site.javaScriptEnabled
            existing.webView.settings.javaScriptEnabled = site.javaScriptEnabled
            existing.deviceMaskProfile = maskProfile
            existing.deviceCpuArch = cpuArch
            existing.contextWrapper.baseContext = webContext
            val themeFlipped = existing.lastAppliedDarkTheme != isDarkTheme
            existing.lastAppliedDarkTheme = isDarkTheme
            existing.keepRunningMode = keepMode
            existing.isLockedSite = site.lockSite || site.hideSite
            val wasForcedPaused = existing.preservePausedOnNextRelease
            existing.preservePausedOnNextRelease = false
            existing.hasLoadedSiteIcon = existing.hasLoadedSiteIcon || site.iconPng != null
            existing.webView.allowBackgroundPlayback = keepMode.keepRunningOnExitOrLock
            hostLayout?.let { host ->
                attachWebViewToHost(existing.webView, host)
                host.setInteractionState(activeWebView = existing.webView, allowTouch = true)
            }
            existing.callbacks.apply {
                getActivePageUrl = callbacks.getActivePageUrl
                onActivePageUrlChanged = callbacks.onActivePageUrlChanged
                onNavigationStateChanged = callbacks.onNavigationStateChanged
                onPageLoadedChanged = callbacks.onPageLoadedChanged
                onPageFinished = callbacks.onPageFinished
                onPageThemeColorChanged = callbacks.onPageThemeColorChanged
                onNeedNotificationPermission = callbacks.onNeedNotificationPermission
                onIconReceived = callbacks.onIconReceived
                onShowCustomView = callbacks.onShowCustomView
                onHideCustomView = callbacks.onHideCustomView
            }
            existing.webView.setBackgroundColor(webBgColor)
            runCatching {
                CookieManager.getInstance().setAcceptThirdPartyCookies(existing.webView, !site.adBlockEnabled)
            }
            applyWebViewAppTheme(existing.webView.settings, isDarkTheme)
            if (themeFlipped) {
                existing.webView.reload()
            }
            applyRendererPriority(existing.webView, keepMode.keepRunningOnExitOrLock)
            if (!keepMode.keepRunningOnExitOrLock || wasForcedPaused) {
                existing.webView.onResume()
                existing.webView.resumeTimers()
            }

            callbacks.onActivePageUrlChanged(existing.currentUrl)
            callbacks.onNavigationStateChanged(
                existing.webView.canGoBack(),
                existing.webView.canGoForward()
            )
            callbacks.onPageLoadedChanged(existing.isPageLoaded)
            callbacks.onPageThemeColorChanged(existing.lastThemeColorArgb)

            WebMediaBridge.attachWebView(
                context = context,
                webView = existing.webView,
                siteName = site.name,
                initialIconBytes = site.iconPng,
                keepRunningInBackground = keepMode.keepRunningOnExitOrLock,
                onNeedNotificationPermission = { existing.callbacks.onNeedNotificationPermission() }
            )
            WebPageThemeBridge.attachWebView(existing.webView) { color ->
                existing.lastThemeColorArgb = color
                existing.callbacks.onPageThemeColorChanged(color)
            }
            WebPageThemeBridge.refreshThemeColor(existing.webView)
            if (YouTubeMusicPlaybackHelper.isYouTubeUrl(existing.currentUrl)) {
                YouTubeMusicPlaybackHelper.attachWebView(existing.webView, site.id)
                val settingsStore = AppSettingsStore(context)
                val isYtMusic = YouTubeMusicPlaybackHelper.isYouTubeMusicUrl(existing.currentUrl)
                YouTubeMusicPlaybackHelper.syncFlags(
                    webView = existing.webView,
                    forceQuality = settingsStore.getYtForceQuality(isYtMusic),
                    hideVideoInBg = settingsStore.getYtMusicHideVideoInBackground(isYtMusic),
                    forceHideVideo = settingsStore.getYtForceHideVideo(isYtMusic)
                )
                YouTubeMusicPlaybackHelper.refreshAvailableQualities(existing.webView)
            }
            return existing
        }

        destroy(site.id)

        val sessionCallbacks = WebViewSessionCallbacks(
            getActivePageUrl = callbacks.getActivePageUrl,
            onActivePageUrlChanged = callbacks.onActivePageUrlChanged,
            onNavigationStateChanged = callbacks.onNavigationStateChanged,
            onPageLoadedChanged = callbacks.onPageLoadedChanged,
            onPageFinished = callbacks.onPageFinished,
            onPageThemeColorChanged = callbacks.onPageThemeColorChanged,
            onNeedNotificationPermission = callbacks.onNeedNotificationPermission,
            onIconReceived = callbacks.onIconReceived,
            onShowCustomView = callbacks.onShowCustomView,
            onHideCustomView = callbacks.onHideCustomView
        )

        lateinit var session: RetainedWebSession
        val contextWrapper = MutableContextWrapper(webContext)
        val localAssetLoader = WebViewAssetLoader.Builder()
            .addPathHandler(
                "/assets/",
                WebViewAssetLoader.AssetsPathHandler(context.applicationContext)
            )
            .build()
        val webView = BackgroundAwareWebView(contextWrapper).apply {
            allowBackgroundPlayback = keepMode.keepRunningOnExitOrLock
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(webBgColor)
            settings.javaScriptEnabled = site.javaScriptEnabled
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            WebDeviceMask.applyToWebView(context, this, maskProfile, cpuArch)
            runCatching {
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, !site.adBlockEnabled)
            }
            applyWebViewAppTheme(settings, isDarkTheme)
            applyRendererPriority(this, keepMode.keepRunningOnExitOrLock)

            WebMediaBridge.attachWebView(
                context = context,
                webView = this,
                siteName = site.name,
                initialIconBytes = site.iconPng,
                keepRunningInBackground = keepMode.keepRunningOnExitOrLock,
                onNeedNotificationPermission = { sessionCallbacks.onNeedNotificationPermission() }
            )
            WebPageThemeBridge.attachWebView(this) { color ->
                session.lastThemeColorArgb = color
                sessionCallbacks.onPageThemeColorChanged(color)
            }
            if (site.adBlockEnabled) {
                PrivacyTrackerGuard.installDocumentStartHook(this)
                YouTubeAdBlocker.installDocumentStartHook(this)
            }
            YouTubeMusicPlaybackHelper.attachWebView(this, site.id)
            YouTubeMusicPlaybackHelper.installDocumentStartHook(this, AppSettingsStore(context), site.url)

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    if (newProgress >= 95) {
                        if (!session.isPageLoaded) {
                            session.isPageLoaded = true
                            sessionCallbacks.onPageLoadedChanged(true)
                        }
                        if (newProgress >= 100) {
                            sessionCallbacks.onPageFinished()
                        }
                    }
                }

                override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                    super.onReceivedIcon(view, icon)
                    if (session.hasLoadedSiteIcon) return
                    val pageUrl = view?.url
                    if (icon != null && !pageUrl.isNullOrBlank()) {
                        session.hasLoadedSiteIcon = true
                        sessionCallbacks.onIconReceived(pageUrl, icon)
                    }
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    sessionCallbacks.onShowCustomView(view, callback)
                }

                override fun onHideCustomView() {
                    sessionCallbacks.onHideCustomView()
                }
            }

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    sessionCallbacks.onNavigationStateChanged(
                        view?.canGoBack() == true,
                        view?.canGoForward() == true
                    )
                    if (!url.isNullOrBlank()) {
                        session.currentUrl = url
                        sessionCallbacks.onActivePageUrlChanged(url)
                        if (view != null) {
                            WebDeviceMask.injectFallbackIfNeeded(
                                context,
                                view,
                                session.deviceMaskProfile,
                                session.deviceCpuArch
                            )
                            WebMediaBridge.injectFallbackIfNeeded(view)
                            YouTubeMusicPlaybackHelper.injectFallbackIfNeeded(
                                view,
                                url,
                                AppSettingsStore(context)
                            )
                            if (site.adBlockEnabled) {
                                PrivacyTrackerGuard.injectFallbackIfNeeded(view)
                                YouTubeAdBlocker.injectFallbackHookIfNeeded(view, url)
                            }
                        }
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    session.isPageLoaded = true
                    sessionCallbacks.onPageLoadedChanged(true)
                    sessionCallbacks.onPageFinished()
                    sessionCallbacks.onNavigationStateChanged(
                        view?.canGoBack() == true,
                        view?.canGoForward() == true
                    )
                    if (view != null) {
                        WebPageThemeBridge.refreshThemeColor(view)
                        pendingWebStorage.remove(site.id)?.let { (ls, ss) ->
                            SiteCookieExporter.applyWebStorageToWebView(view, ls, ss)
                        }
                    }
                    applyCosmeticFilters(session, view, url, site.adBlockEnabled)
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    sessionCallbacks.onNavigationStateChanged(
                        view?.canGoBack() == true,
                        view?.canGoForward() == true
                    )
                    if (view != null) {
                        WebPageThemeBridge.refreshThemeColor(view)
                    }
                    if (!url.isNullOrBlank()) {
                        session.currentUrl = url
                        sessionCallbacks.onActivePageUrlChanged(url)
                        applyCosmeticFilters(session, view, url, site.adBlockEnabled)
                    }
                }

                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    val url = request.url
                    if (url?.host.equals("appassets.androidplatform.net", ignoreCase = true)) {
                        return localAssetLoader.shouldInterceptRequest(url)
                    }
                    return WebRequestBlocker.intercept(
                        request = request,
                        activePageUrl = sessionCallbacks.getActivePageUrl(),
                        adBlockEnabled = site.adBlockEnabled
                    )
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    destroy(site.id)
                    return true
                }
            }
        }

        session = RetainedWebSession(
            siteId = site.id,
            initialUrl = site.url,
            adBlockEnabled = site.adBlockEnabled,
            javaScriptEnabled = site.javaScriptEnabled,
            deviceMaskProfile = maskProfile,
            deviceCpuArch = cpuArch,
            keepRunningMode = keepMode,
            contextWrapper = contextWrapper,
            webView = webView,
            callbacks = sessionCallbacks,
            lastAppliedDarkTheme = isDarkTheme,
            hasLoadedSiteIcon = site.iconPng != null,
            isLockedSite = site.lockSite || site.hideSite
        )
        sessions[site.id] = session
        hostLayout?.let { host ->
            attachWebViewToHost(webView, host)
            host.setInteractionState(activeWebView = webView, allowTouch = true)
        }
        webView.loadUrl(site.url)
        return session
    }

    fun release(session: RetainedWebSession, keepRunningMode: SiteKeepRunningMode) {
        session.keepRunningMode = keepRunningMode
        val shouldPreserve = keepRunningMode.keepStateOnHome || session.preservePausedOnNextRelease
        val wasForcedPaused = session.preservePausedOnNextRelease
        session.preservePausedOnNextRelease = false
        if (shouldPreserve) {
            val keepAlive = keepRunningMode.keepRunningOnExitOrLock && !wasForcedPaused
            if (!keepAlive && WebMediaBridge.isActiveWebView(session.webView)) {
                WebMediaBridge.dispatchAction("pause")
            }
            WebMediaBridge.detachWebView(session.webView, keepServiceAlive = keepAlive)
            if (!keepAlive) {
                session.webView.onPause()
            }
            if (hostLayout == null) {
                (session.webView.parent as? ViewGroup)?.removeView(session.webView)
                session.contextWrapper.baseContext = themedWebContext(
                    session.contextWrapper.applicationContext,
                    currentThemeMode,
                    currentIsDarkTheme
                )
            }
            session.callbacks.onShowCustomView = { _, cb -> cb?.onCustomViewHidden() }
            session.callbacks.onHideCustomView = {}
            session.callbacks.onPageLoadedChanged = {}
            session.callbacks.onPageFinished = {}
            session.callbacks.onNavigationStateChanged = { _, _ -> }
            session.callbacks.onPageThemeColorChanged = {}
        } else {
            destroy(session.siteId)
        }
    }

    fun pauseAndMoveLockedToBackground(siteId: String) {
        val session = sessions[siteId] ?: return
        session.preservePausedOnNextRelease = true
        val hasOtherBackground = sessions.values.any {
            it.siteId != siteId && !it.isLockedSite && it.keepRunningMode.keepRunningOnExitOrLock
        }
        if (WebMediaBridge.isActiveWebView(session.webView)) {
            WebMediaBridge.dispatchAction("pause")
            if (!hasOtherBackground) {
                WebMediaBridge.stopService()
            }
        }
        session.webView.onPause()
        if (!hasOtherBackground) {
            session.webView.pauseTimers()
        }
    }

    fun hasBackgroundSessions(): Boolean = sessions.values.any { it.keepRunningMode.keepRunningOnExitOrLock }

    fun refreshYouTubeQualities(siteId: String) {
        val webView = sessions[siteId]?.webView ?: return
        YouTubeMusicPlaybackHelper.refreshAvailableQualities(webView)
    }

    fun navigateToSiteHomeUrl(webView: WebView, defaultHomeUrl: String) {
        val targetUri = runCatching { URI(defaultHomeUrl) }.getOrNull()
        val targetOrigin = if (
            targetUri != null &&
            !targetUri.scheme.isNullOrBlank() &&
            !targetUri.host.isNullOrBlank()
        ) {
            val portPart = if (targetUri.port > 0) ":${targetUri.port}" else ""
            "${targetUri.scheme.lowercase()}://${targetUri.host.lowercase()}$portPart"
        } else {
            ""
        }
        val targetPath = targetUri?.path?.ifBlank { "/" } ?: "/"
        val navConfig = JSONObject().apply {
            put("origin", targetOrigin)
            put("path", targetPath)
        }.toString()
        val js = JsAssetLoader.loadWithArgs(
            webView.context,
            "js/navigate_site_home.js",
            mapOf("__WEBAPPS_NAV_TARGET__" to navConfig)
        )
        webView.evaluateJavascript(js) { result ->
            if (result != "true") {
                webView.loadUrl(defaultHomeUrl)
            }
        }
    }

    fun syncYouTubeSettings(settingsStore: AppSettingsStore) {
        for (session in sessions.values) {
            if (YouTubeMusicPlaybackHelper.isYouTubeUrl(session.currentUrl) ||
                YouTubeMusicPlaybackHelper.isYouTubeUrl(session.initialUrl)
            ) {
                val isYtMusic = YouTubeMusicPlaybackHelper.isYouTubeMusicUrl(session.currentUrl) ||
                    YouTubeMusicPlaybackHelper.isYouTubeMusicUrl(session.initialUrl)
                YouTubeMusicPlaybackHelper.syncFlags(
                    webView = session.webView,
                    forceQuality = settingsStore.getYtForceQuality(isYtMusic),
                    hideVideoInBg = settingsStore.getYtMusicHideVideoInBackground(isYtMusic),
                    forceHideVideo = settingsStore.getYtForceHideVideo(isYtMusic)
                )
            }
        }
    }

    fun getWebView(siteId: String): BackgroundAwareWebView? = sessions[siteId]?.webView

    fun updateDeviceMaskAndReload(
        context: Context,
        siteId: String,
        profile: DeviceMaskProfile,
        cpuArch: DeviceCpuArch
    ) {
        val session = sessions[siteId] ?: return
        if (session.deviceMaskProfile == profile && session.deviceCpuArch == cpuArch) return
        session.deviceMaskProfile = profile
        session.deviceCpuArch = cpuArch
        WebDeviceMask.applyToWebView(context, session.webView, profile, cpuArch)
        val isPlayingInThisWebView = WebMediaBridge.isActiveWebView(session.webView) &&
            WebMediaBridge.isActivelyPlaying()
        if (!isPlayingInThisWebView) {
            session.isPageLoaded = false
            session.webView.reload()
        }
    }

    fun setPendingWebStorage(
        siteId: String,
        localStorage: Map<String, String>,
        sessionStorage: Map<String, String>
    ) {
        if (localStorage.isEmpty() && sessionStorage.isEmpty()) {
            pendingWebStorage.remove(siteId)
        } else {
            pendingWebStorage[siteId] = localStorage to sessionStorage
        }
    }

    fun applyWebStorageIfActive(
        siteId: String,
        localStorage: Map<String, String>,
        sessionStorage: Map<String, String>
    ): Boolean {
        val webView = sessions[siteId]?.webView
        return if (webView != null) {
            SiteCookieExporter.applyWebStorageToWebView(webView, localStorage, sessionStorage)
            pendingWebStorage.remove(siteId)
            true
        } else {
            setPendingWebStorage(siteId, localStorage, sessionStorage)
            false
        }
    }

    fun clearPendingWebStorage(siteId: String) {
        pendingWebStorage.remove(siteId)
    }

    /**
     * Filters Activity lifecycle events per WebView based on its [SiteKeepRunningMode]:
     * - [SiteKeepRunningMode.KEEP_RUNNING_ON_EXIT_OR_LOCK]: Ignores all lifecycle events
     *   (onCreate/onStart/onResume/onPause/onStop/onRestart) and only acts on destroy.
     * - [SiteKeepRunningMode.KEEP_STATE_ON_HOME] & [SiteKeepRunningMode.OFF]: Forwards normal
     *   WebView resume/pause/timer/destroy events.
     */
    fun dispatchActivityLifecycle(event: ActivityLifecycleEvent, isFinishing: Boolean = false) {
        val hasKeepRunning = hasBackgroundSessions()
        for (session in sessions.values.toList()) {
            if (session.keepRunningMode == SiteKeepRunningMode.KEEP_RUNNING_ON_EXIT_OR_LOCK) {
                if (YouTubeMusicPlaybackHelper.isYouTubeUrl(session.currentUrl)) {
                    when (event) {
                        ActivityLifecycleEvent.ON_PAUSE,
                        ActivityLifecycleEvent.ON_STOP ->
                            YouTubeMusicPlaybackHelper.setAppBackgrounded(session.webView, true)
                        ActivityLifecycleEvent.ON_START,
                        ActivityLifecycleEvent.ON_RESUME,
                        ActivityLifecycleEvent.ON_RESTART ->
                            YouTubeMusicPlaybackHelper.setAppBackgrounded(session.webView, false)
                        else -> Unit
                    }
                }
                if (event == ActivityLifecycleEvent.ON_DESTROY && isFinishing && !hasKeepRunning) {
                    destroy(session.siteId)
                }
                continue
            }

            when (event) {
                ActivityLifecycleEvent.ON_CREATE -> Unit
                ActivityLifecycleEvent.ON_START,
                ActivityLifecycleEvent.ON_RESUME,
                ActivityLifecycleEvent.ON_RESTART -> {
                    session.webView.onResume()
                    session.webView.resumeTimers()
                }
                ActivityLifecycleEvent.ON_PAUSE -> {
                    val isPlayingMedia = WebMediaBridge.isActiveWebView(session.webView) &&
                        WebMediaBridge.isActivelyPlaying()
                    if (!isPlayingMedia) {
                        session.webView.onPause()
                    }
                }
                ActivityLifecycleEvent.ON_STOP -> {
                    val isPlayingMedia = WebMediaBridge.isActiveWebView(session.webView) &&
                        WebMediaBridge.isActivelyPlaying()
                    if (!isPlayingMedia) {
                        session.webView.onPause()
                    }
                    if (!hasKeepRunning && !WebMediaBridge.isActivelyPlaying()) {
                        session.webView.pauseTimers()
                    }
                }
                ActivityLifecycleEvent.ON_DESTROY -> {
                    if (isFinishing) {
                        destroy(session.siteId)
                    }
                }
            }
        }
    }

    fun isPageLoaded(siteId: String): Boolean = sessions[siteId]?.isPageLoaded == true

    fun destroy(siteId: String) {
        val removed = sessions.remove(siteId) ?: return
        YouTubeMusicPlaybackHelper.clearSiteQualities(siteId)
        removed.webView.allowBackgroundPlayback = false
        (removed.webView.parent as? ViewGroup)?.removeView(removed.webView)
        WebMediaBridge.detachWebView(removed.webView, keepServiceAlive = false)
        WebPageThemeBridge.detachWebView(removed.webView)
        removed.webView.stopLoading()
        removed.webView.destroy()
    }

    fun applyRendererPriority(webView: WebView, keepRunningInBackground: Boolean) {
        if (webView is BackgroundAwareWebView) {
            webView.allowBackgroundPlayback = keepRunningInBackground
        }
        webView.setRendererPriorityPolicy(
            WebView.RENDERER_PRIORITY_IMPORTANT,
            !keepRunningInBackground
        )
    }

    fun destroyAll() {
        val ids = sessions.keys.toList()
        for (id in ids) {
            destroy(id)
        }
    }

    private fun applyCosmeticFilters(
        session: RetainedWebSession,
        view: WebView?,
        url: String?,
        adBlockEnabled: Boolean
    ) {
        if (!adBlockEnabled || view == null || url.isNullOrBlank()) return
        val normalizedUrl = url.substringBefore('?').substringBefore('#')
        if (session.lastCosmeticCssUrl == normalizedUrl) return
        val host = runCatching { URI(normalizedUrl).host?.lowercase() }.getOrNull().orEmpty()
        if (host.isNotEmpty() && host in emptyCosmeticHosts) return
        session.lastCosmeticCssUrl = normalizedUrl
        scope.launch {
            val css = withContext(Dispatchers.IO) {
                AdBlockEngine.getCosmeticCss(normalizedUrl)
            }
            if (css.isBlank()) {
                if (host.isNotEmpty()) {
                    emptyCosmeticHosts.add(host)
                }
            } else if (session.currentUrl.substringBefore('?').substringBefore('#') == normalizedUrl) {
                YouTubeAdBlocker.injectCosmeticCss(view, css)
            }
        }
    }

    fun updateThemeForAllSessions(
        context: Context,
        themeMode: AppThemeMode,
        isDarkTheme: Boolean,
        webBgColor: Int
    ) {
        currentThemeMode = themeMode
        currentIsDarkTheme = isDarkTheme
        for (session in sessions.values) {
            val base = if (session.webView.isAttachedToWindow) context else context.applicationContext
            session.contextWrapper.baseContext = themedWebContext(base, themeMode, isDarkTheme)
            val themeFlipped = session.lastAppliedDarkTheme != isDarkTheme
            session.lastAppliedDarkTheme = isDarkTheme
            session.webView.setBackgroundColor(webBgColor)
            applyWebViewAppTheme(session.webView.settings, isDarkTheme)
            if (themeFlipped) {
                session.webView.reload()
            } else {
                WebPageThemeBridge.refreshThemeColor(session.webView)
            }
        }
    }

    private fun themedWebContext(
        baseContext: Context,
        themeMode: AppThemeMode,
        isDarkTheme: Boolean
    ): Context {
        val styleRes = if (isDarkTheme) R.style.Theme_WebApps_Dark else R.style.Theme_WebApps_Light
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S || themeMode == AppThemeMode.SYSTEM) {
            return ContextThemeWrapper(baseContext, styleRes)
        }
        val nightBits = if (isDarkTheme) {
            Configuration.UI_MODE_NIGHT_YES
        } else {
            Configuration.UI_MODE_NIGHT_NO
        }
        val config = Configuration(baseContext.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightBits
        }
        return ContextThemeWrapper(baseContext.createConfigurationContext(config), styleRes)
    }

    @Suppress("DEPRECATION")
    fun applyWebViewAppTheme(settings: WebSettings, isDarkTheme: Boolean) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, isDarkTheme)
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
            WebSettingsCompat.setForceDark(
                settings,
                if (isDarkTheme) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
            )
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK_STRATEGY)) {
            WebSettingsCompat.setForceDarkStrategy(
                settings,
                WebSettingsCompat.DARK_STRATEGY_PREFER_WEB_THEME_OVER_USER_AGENT_DARKENING
            )
        }
    }
}

class BackgroundWebViewHostLayout(context: Context) : FrameLayout(context) {
    private var allowTouchDispatch: Boolean = false
    private var activeWebView: WebView? = null

    fun setInteractionState(activeWebView: WebView?, allowTouch: Boolean) {
        this.activeWebView = activeWebView
        this.allowTouchDispatch = allowTouch
        descendantFocusability = if (allowTouch) {
            ViewGroup.FOCUS_AFTER_DESCENDANTS
        } else {
            ViewGroup.FOCUS_BLOCK_DESCENDANTS
        }
        if (allowTouch && activeWebView != null && activeWebView.parent === this) {
            activeWebView.bringToFront()
        }
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val isActive = allowTouch && child === activeWebView
            child.isFocusable = isActive
            child.isFocusableInTouchMode = isActive
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!allowTouchDispatch) return false
        val target = activeWebView ?: return false
        if (target.parent !== this) return false
        return super.dispatchTouchEvent(ev)
    }
}

class BackgroundAwareWebView(context: Context) : WebView(context) {
    @Volatile
    var allowBackgroundPlayback: Boolean = false
    private var lastReportedWindowVisibility: Int = View.GONE
    private var lastReportedViewVisibility: Int = View.GONE
    private var lastReportedVisibilityAggregated: Boolean = false
    private var lastReportedWindowFocus: Boolean = false

    private fun shouldStayVisibleInBackground(): Boolean {
        return allowBackgroundPlayback
    }

    override fun onDetachedFromWindow() {
        lastReportedWindowVisibility = View.GONE
        lastReportedViewVisibility = View.GONE
        lastReportedVisibilityAggregated = false
        lastReportedWindowFocus = false
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        val targetVisibility = if (shouldStayVisibleInBackground()) View.VISIBLE else visibility
        if (shouldStayVisibleInBackground() && targetVisibility == lastReportedWindowVisibility) {
            return
        }
        lastReportedWindowVisibility = targetVisibility
        super.onWindowVisibilityChanged(targetVisibility)
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        val targetVisibility = if (shouldStayVisibleInBackground()) View.VISIBLE else visibility
        if (shouldStayVisibleInBackground() &&
            changedView === this &&
            targetVisibility == lastReportedViewVisibility
        ) {
            return
        }
        if (changedView === this) {
            lastReportedViewVisibility = targetVisibility
        }
        super.onVisibilityChanged(changedView, targetVisibility)
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        val targetVisible = if (shouldStayVisibleInBackground()) true else isVisible
        if (shouldStayVisibleInBackground() && targetVisible == lastReportedVisibilityAggregated) {
            return
        }
        lastReportedVisibilityAggregated = targetVisible
        super.onVisibilityAggregated(targetVisible)
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        val targetFocus = if (shouldStayVisibleInBackground()) true else hasWindowFocus
        if (shouldStayVisibleInBackground() && targetFocus == lastReportedWindowFocus) {
            return
        }
        lastReportedWindowFocus = targetFocus
        super.onWindowFocusChanged(targetFocus)
    }
}
