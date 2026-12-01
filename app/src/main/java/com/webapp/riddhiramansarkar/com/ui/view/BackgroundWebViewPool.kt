package com.webapp.riddhiramansarkar.com.ui.view

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.webapp.riddhiramansarkar.com.AdBlockEngine
import com.webapp.riddhiramansarkar.com.adblock.WebPageThemeBridge
import com.webapp.riddhiramansarkar.com.adblock.WebRequestBlocker
import com.webapp.riddhiramansarkar.com.adblock.YouTubeAdBlocker
import com.webapp.riddhiramansarkar.com.media.WebMediaBridge
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WebViewSessionCallbacks(
    var getActivePageUrl: () -> String = { "" },
    var onActivePageUrlChanged: (String) -> Unit = {},
    var onNavigationStateChanged: (Boolean, Boolean) -> Unit = { _, _ -> },
    var onPageLoadedChanged: (Boolean) -> Unit = {},
    var onPageThemeColorChanged: (Int?) -> Unit = {},
    var onNeedNotificationPermission: () -> Unit = {},
    var onIconReceived: (String, Bitmap) -> Unit = { _, _ -> },
    var onShowCustomView: (View?, WebChromeClient.CustomViewCallback?) -> Unit = { _, _ -> },
    var onHideCustomView: () -> Unit = {}
)

class RetainedWebSession(
    val siteId: String,
    val initialUrl: String,
    val adBlockEnabled: Boolean,
    val javaScriptEnabled: Boolean,
    var keepInBackground: Boolean,
    val contextWrapper: MutableContextWrapper,
    val webView: BackgroundAwareWebView,
    val callbacks: WebViewSessionCallbacks,
    var isPageLoaded: Boolean = false,
    var currentUrl: String = initialUrl,
    var lastThemeColorArgb: Int? = null
)

object BackgroundWebViewPool {
    private val sessions = mutableMapOf<String, RetainedWebSession>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @SuppressLint("SetJavaScriptEnabled")
    fun acquire(
        context: Context,
        site: SavedSiteEntity,
        isDarkTheme: Boolean,
        webBgColor: Int,
        callbacks: WebViewSessionCallbacks
    ): RetainedWebSession {
        val existing = sessions[site.id]
        if (existing != null &&
            existing.initialUrl == site.url &&
            existing.adBlockEnabled == site.adBlockEnabled &&
            existing.javaScriptEnabled == site.javaScriptEnabled
        ) {
            existing.contextWrapper.baseContext = context
            existing.keepInBackground = site.keepRunningInBackground
            existing.webView.allowBackgroundPlayback = site.keepRunningInBackground
            (existing.webView.parent as? ViewGroup)?.removeView(existing.webView)
            existing.callbacks.apply {
                getActivePageUrl = callbacks.getActivePageUrl
                onActivePageUrlChanged = callbacks.onActivePageUrlChanged
                onNavigationStateChanged = callbacks.onNavigationStateChanged
                onPageLoadedChanged = callbacks.onPageLoadedChanged
                onPageThemeColorChanged = callbacks.onPageThemeColorChanged
                onNeedNotificationPermission = callbacks.onNeedNotificationPermission
                onIconReceived = callbacks.onIconReceived
                onShowCustomView = callbacks.onShowCustomView
                onHideCustomView = callbacks.onHideCustomView
            }
            existing.webView.setBackgroundColor(webBgColor)
            applyWebViewAppTheme(existing.webView.settings, isDarkTheme)
            applyRendererPriority(existing.webView, site.keepRunningInBackground)
            existing.webView.onResume()
            existing.webView.resumeTimers()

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
                keepRunningInBackground = site.keepRunningInBackground,
                onNeedNotificationPermission = { existing.callbacks.onNeedNotificationPermission() }
            )
            WebPageThemeBridge.attachWebView(existing.webView) { color ->
                existing.lastThemeColorArgb = color
                existing.callbacks.onPageThemeColorChanged(color)
            }
            WebPageThemeBridge.refreshThemeColor(existing.webView)
            return existing
        }

        destroy(site.id)

        val sessionCallbacks = WebViewSessionCallbacks(
            getActivePageUrl = callbacks.getActivePageUrl,
            onActivePageUrlChanged = callbacks.onActivePageUrlChanged,
            onNavigationStateChanged = callbacks.onNavigationStateChanged,
            onPageLoadedChanged = callbacks.onPageLoadedChanged,
            onPageThemeColorChanged = callbacks.onPageThemeColorChanged,
            onNeedNotificationPermission = callbacks.onNeedNotificationPermission,
            onIconReceived = callbacks.onIconReceived,
            onShowCustomView = callbacks.onShowCustomView,
            onHideCustomView = callbacks.onHideCustomView
        )

        lateinit var session: RetainedWebSession
        val contextWrapper = MutableContextWrapper(context)
        val webView = BackgroundAwareWebView(contextWrapper).apply {
            allowBackgroundPlayback = site.keepRunningInBackground
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(webBgColor)
            settings.javaScriptEnabled = site.javaScriptEnabled
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            applyWebViewAppTheme(settings, isDarkTheme)
            applyRendererPriority(this, site.keepRunningInBackground)

            WebMediaBridge.attachWebView(
                context = context,
                webView = this,
                siteName = site.name,
                initialIconBytes = site.iconPng,
                keepRunningInBackground = site.keepRunningInBackground,
                onNeedNotificationPermission = { sessionCallbacks.onNeedNotificationPermission() }
            )
            WebPageThemeBridge.attachWebView(this) { color ->
                session.lastThemeColorArgb = color
                sessionCallbacks.onPageThemeColorChanged(color)
            }
            if (site.adBlockEnabled) {
                YouTubeAdBlocker.installDocumentStartHook(this)
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    if (newProgress >= 95 && !session.isPageLoaded) {
                        session.isPageLoaded = true
                        sessionCallbacks.onPageLoadedChanged(true)
                    }
                }

                override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                    super.onReceivedIcon(view, icon)
                    val pageUrl = view?.url
                    if (icon != null && !pageUrl.isNullOrBlank()) {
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
                            WebMediaBridge.injectFallbackIfNeeded(view)
                            if (site.adBlockEnabled) {
                                YouTubeAdBlocker.injectFallbackHookIfNeeded(view, url)
                            }
                        }
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    session.isPageLoaded = true
                    sessionCallbacks.onPageLoadedChanged(true)
                    sessionCallbacks.onNavigationStateChanged(
                        view?.canGoBack() == true,
                        view?.canGoForward() == true
                    )
                    if (view != null) {
                        WebPageThemeBridge.refreshThemeColor(view)
                    }
                    applyCosmeticFilters(view, url, site.adBlockEnabled)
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
                        applyCosmeticFilters(view, url, site.adBlockEnabled)
                    }
                }

                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    return WebRequestBlocker.intercept(
                        request = request,
                        activePageUrl = sessionCallbacks.getActivePageUrl(),
                        adBlockEnabled = site.adBlockEnabled
                    )
                }
            }
        }

        session = RetainedWebSession(
            siteId = site.id,
            initialUrl = site.url,
            adBlockEnabled = site.adBlockEnabled,
            javaScriptEnabled = site.javaScriptEnabled,
            keepInBackground = site.keepRunningInBackground,
            contextWrapper = contextWrapper,
            webView = webView,
            callbacks = sessionCallbacks
        )
        sessions[site.id] = session
        webView.loadUrl(site.url)
        return session
    }

    fun release(session: RetainedWebSession, keepInBackground: Boolean) {
        session.keepInBackground = keepInBackground
        (session.webView.parent as? ViewGroup)?.removeView(session.webView)
        session.contextWrapper.baseContext = session.contextWrapper.applicationContext
        if (keepInBackground) {
            WebMediaBridge.detachWebView(session.webView, keepServiceAlive = true)
            session.callbacks.onShowCustomView = { _, cb -> cb?.onCustomViewHidden() }
            session.callbacks.onHideCustomView = {}
            session.callbacks.onPageLoadedChanged = {}
            session.callbacks.onNavigationStateChanged = { _, _ -> }
            session.callbacks.onPageThemeColorChanged = {}
        } else {
            destroy(session.siteId)
        }
    }

    fun hasBackgroundSessions(): Boolean = sessions.values.any { it.keepInBackground }

    fun isPageLoaded(siteId: String): Boolean = sessions[siteId]?.isPageLoaded == true

    fun destroy(siteId: String) {
        val removed = sessions.remove(siteId) ?: return
        removed.webView.allowBackgroundPlayback = false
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

    private fun applyCosmeticFilters(view: WebView?, url: String?, adBlockEnabled: Boolean) {
        if (!adBlockEnabled || view == null || url.isNullOrBlank()) return
        scope.launch {
            val css = withContext(Dispatchers.IO) {
                AdBlockEngine.getCosmeticCss(url)
            }
            if (css.isNotBlank()) {
                YouTubeAdBlocker.injectCosmeticCss(view, css)
            }
        }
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

class BackgroundAwareWebView(context: Context) : WebView(context) {
    @Volatile
    var allowBackgroundPlayback: Boolean = false

    private fun shouldStayVisibleInBackground(): Boolean {
        return allowBackgroundPlayback
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (shouldStayVisibleInBackground() && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        if (shouldStayVisibleInBackground() && visibility != View.VISIBLE) {
            super.onVisibilityChanged(changedView, View.VISIBLE)
        } else {
            super.onVisibilityChanged(changedView, visibility)
        }
    }
}
