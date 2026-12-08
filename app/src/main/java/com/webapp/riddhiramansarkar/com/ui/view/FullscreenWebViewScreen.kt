package com.webapp.riddhiramansarkar.com.ui.view

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.webapp.riddhiramansarkar.com.adblock.WebPageThemeBridge
import com.webapp.riddhiramansarkar.com.media.WebMediaBridge
import com.webapp.riddhiramansarkar.com.media.YouTubeMusicPlaybackHelper
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.SiteIconMemoryCache
import com.webapp.riddhiramansarkar.com.ui.components.WebPageLoadingOverlay
import com.webapp.riddhiramansarkar.com.ui.components.WebViewFloatingMenu
import com.webapp.riddhiramansarkar.com.viewmodel.webview.WebViewScreenViewModel
import com.webapp.riddhiramansarkar.com.webview.BackgroundWebViewPool
import com.webapp.riddhiramansarkar.com.webview.WebViewSessionCallbacks
import kotlinx.coroutines.delay

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun FullscreenWebViewScreen(
    site: SavedSiteEntity,
    viewModel: WebViewScreenViewModel,
    themeMode: AppThemeMode,
    isDarkTheme: Boolean,
    onNeedNotificationPermission: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsState()
    val totalAppRamMb by viewModel.ramUsageMb.collectAsState()
    val fallbackBg = MaterialTheme.colorScheme.background
    val webBgColor = fallbackBg.toArgb()

    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var isPageLoaded by remember(site.id, site.url) {
        mutableStateOf(BackgroundWebViewPool.isPageLoaded(site.id))
    }
    var isRefreshing by remember(site.id, site.url) { mutableStateOf(false) }

    val session = remember(
        site.id,
        site.url
    ) {
        BackgroundWebViewPool.acquire(
            context = context,
            site = site,
            themeMode = themeMode,
            isDarkTheme = isDarkTheme,
            webBgColor = webBgColor,
            callbacks = WebViewSessionCallbacks(
                getActivePageUrl = { viewModel.activePageUrl },
                onActivePageUrlChanged = viewModel::onPageUrlChanged,
                onNavigationStateChanged = viewModel::onNavigationStateChanged,
                onPageLoadedChanged = { loaded -> isPageLoaded = loaded },
                onPageFinished = { isRefreshing = false },
                onPageThemeColorChanged = viewModel::onPageThemeColorChanged,
                onNeedNotificationPermission = onNeedNotificationPermission,
                onIconReceived = viewModel::onWebIconReceived,
                onShowCustomView = { view, callback ->
                    if (view == null) {
                        callback?.onCustomViewHidden()
                    } else {
                        customFullscreenView = view
                        customViewCallback = callback
                    }
                },
                onHideCustomView = {
                    customViewCallback?.onCustomViewHidden()
                    customViewCallback = null
                    customFullscreenView = null
                }
            )
        )
    }
    val webView = session.webView

    LaunchedEffect(session, themeMode, isDarkTheme, webBgColor) {
        BackgroundWebViewPool.updateThemeForAllSessions(
            context = context,
            themeMode = themeMode,
            isDarkTheme = isDarkTheme,
            webBgColor = webBgColor
        )
    }

    val keepMode = site.resolvedKeepRunningMode
    val currentKeepMode by rememberUpdatedState(keepMode)

    LaunchedEffect(session, keepMode) {
        session.keepRunningMode = keepMode
        BackgroundWebViewPool.applyRendererPriority(webView, keepMode.keepRunningOnExitOrLock)
        WebMediaBridge.updateBackgroundKeepSetting(
            enabled = keepMode.keepRunningOnExitOrLock,
            siteName = site.name,
            iconBytes = site.iconPng
        )
    }

    var pausedByLifecycle by remember(session) { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, session, keepMode) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (pausedByLifecycle || !keepMode.keepRunningOnExitOrLock) {
                        pausedByLifecycle = false
                        webView.onResume()
                        webView.resumeTimers()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (!keepMode.keepRunningOnExitOrLock && !WebMediaBridge.isActivelyPlaying()) {
                        pausedByLifecycle = true
                        if (WebMediaBridge.isActiveWebView(webView)) {
                            WebMediaBridge.dispatchAction("pause")
                            if (!BackgroundWebViewPool.hasBackgroundSessions()) {
                                WebMediaBridge.stopService()
                            }
                        }
                        webView.onPause()
                        if (!BackgroundWebViewPool.hasBackgroundSessions()) {
                            webView.pauseTimers()
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            delay(10_000L)
            isRefreshing = false
        }
    }

    fun handleBackOrExit() {
        val fullscreenView = customFullscreenView
        if (fullscreenView != null) {
            customViewCallback?.onCustomViewHidden()
            customViewCallback = null
            customFullscreenView = null
        } else if (webView.canGoBack()) {
            webView.goBack()
            viewModel.onNavigationStateChanged(webView.canGoBack(), webView.canGoForward())
        } else {
            viewModel.exitWebView()
        }
    }

    BackHandler {
        handleBackOrExit()
    }

    DisposableEffect(session) {
        onDispose {
            customViewCallback?.onCustomViewHidden()
            customViewCallback = null
            customFullscreenView = null
            BackgroundWebViewPool.release(session, currentKeepMode)
        }
    }

    val targetCameraColor = Color(
        WebPageThemeBridge.resolveCameraAreaColorArgb(
            siteUrl = site.url,
            activePageUrl = viewModel.activePageUrl,
            pageThemeColorArgb = uiState.pageThemeColorArgb,
            isDarkTheme = isDarkTheme,
            fallbackArgb = webBgColor
        )
    )
    val animatedCameraColor by animateColorAsState(
        targetValue = targetCameraColor,
        animationSpec = tween(durationMillis = 220),
        label = "cameraAreaColor"
    )
    val loadingIconBitmap = remember(site.id, site.iconPng) {
        SiteIconMemoryCache.getOrDecode(site.id, site.iconPng)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(animatedCameraColor)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isPageLoaded,
                    exit = fadeOut()
                ) {
                    WebPageLoadingOverlay(
                        siteName = site.name,
                        badgeText = site.badgeText,
                        accentColorHex = site.colorHex,
                        iconBitmap = loadingIconBitmap
                    )
                }

                WebViewFloatingMenu(
                    targetView = webView,
                    isDarkTheme = isDarkTheme,
                    canGoBack = uiState.canGoBack,
                    canGoForward = uiState.canGoForward,
                    isRefreshing = isRefreshing,
                    totalAppRamMb = totalAppRamMb,
                    maxTransparencyPercent = uiState.floatingMenuMaxTransparencyPercent,
                    savedXFraction = uiState.floatingMenuXFraction,
                    savedYFraction = uiState.floatingMenuYFraction,
                    onPositionSaved = viewModel::saveFloatingMenuPosition,
                    onExitHome = viewModel::exitWebView,
                    onCloseSite = viewModel::closeCurrentSite,
                    siteIconBitmap = loadingIconBitmap,
                    siteBadgeText = site.badgeText,
                    siteAccentColorHex = site.colorHex,
                    onGoToSiteHomeUrl = {
                        BackgroundWebViewPool.navigateToSiteHomeUrl(webView, site.url)
                    },
                    onBack = { handleBackOrExit() },
                    onForward = {
                        if (webView.canGoForward()) {
                            webView.goForward()
                            viewModel.onNavigationStateChanged(webView.canGoBack(), webView.canGoForward())
                        }
                    },
                    onReload = {
                        isRefreshing = true
                        webView.reload()
                    },
                    showYouTubeControls = YouTubeMusicPlaybackHelper.isYouTubeUrl(
                        viewModel.activePageUrl.ifBlank { site.url }
                    ),
                    youTubeMenuTitle = if (
                        YouTubeMusicPlaybackHelper.isYouTubeMusicUrl(
                            viewModel.activePageUrl.ifBlank { site.url }
                        )
                    ) {
                        "YouTube Music"
                    } else {
                        "YouTube"
                    },
                    ytForceQuality = uiState.ytForceQuality,
                    ytAvailableQualities = uiState.ytAvailableQualities.map { it.value to it.label },
                    ytAudioStreamInfo = uiState.ytAudioStreamInfo,
                    ytHideVideoInBackground = uiState.ytHideVideoInBackground,
                    ytForceHideVideo = uiState.ytForceHideVideo,
                    onSelectYtForceQuality = viewModel::setYtForceQuality,
                    onToggleYtHideVideoInBackground = viewModel::setYtHideVideoInBackground,
                    onToggleYtForceHideVideo = viewModel::setYtForceHideVideo,
                    onRefreshYtQualities = { BackgroundWebViewPool.refreshYouTubeQualities(site.id) },
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        }

        val fullscreenOverlay = customFullscreenView
        DisposableEffect(fullscreenOverlay) {
            val activity = context as? Activity
            if (fullscreenOverlay != null && activity != null) {
                val previousOrientation = activity.requestedOrientation
                val window = activity.window
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
                onDispose {
                    activity.requestedOrientation = previousOrientation
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            } else {
                onDispose {}
            }
        }
        if (fullscreenOverlay != null) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        (fullscreenOverlay.parent as? ViewGroup)?.removeView(fullscreenOverlay)
                        addView(
                            fullscreenOverlay,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
