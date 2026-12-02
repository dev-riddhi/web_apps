package com.webapp.riddhiramansarkar.com.ui.view

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.webapp.riddhiramansarkar.com.adblock.WebPageThemeBridge
import com.webapp.riddhiramansarkar.com.media.WebMediaBridge
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.SiteIconMemoryCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

@Composable
fun SystemBarsFullscreenEffect(isFullscreen: Boolean, isDarkTheme: Boolean) {
    val view = LocalView.current
    val context = LocalContext.current

    DisposableEffect(view, isFullscreen, isDarkTheme) {
        val window = context.findActivity()?.window
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val attrs = window.attributes
                attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                window.attributes = attrs
            }
            val controller = WindowInsetsControllerCompat(window, view)
            controller.isAppearanceLightStatusBars = !isDarkTheme
            controller.isAppearanceLightNavigationBars = !isDarkTheme
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            window?.let {
                WindowInsetsControllerCompat(it, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun FullscreenWebViewScreen(
    site: SavedSiteEntity,
    themeMode: AppThemeMode,
    isDarkTheme: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    ramUsageMbFlow: StateFlow<Int>,
    pageThemeColorArgb: Int?,
    floatingMenuMaxTransparencyPercent: Int,
    floatingMenuXFraction: Float,
    floatingMenuYFraction: Float,
    onFloatingMenuPositionSaved: (xFraction: Float, yFraction: Float) -> Unit,
    getActivePageUrl: () -> String,
    onActivePageUrlChanged: (String) -> Unit,
    onNavigationStateChanged: (canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    onPageThemeColorChanged: (Int?) -> Unit,
    onNeedNotificationPermission: () -> Unit,
    onIconReceived: (pageUrl: String, icon: Bitmap) -> Unit,
    onExitWebView: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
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
        site.url,
        site.adBlockEnabled,
        site.javaScriptEnabled,
        site.deviceMaskProfile,
        site.deviceCpuArch
    ) {
        BackgroundWebViewPool.acquire(
            context = context,
            site = site,
            themeMode = themeMode,
            isDarkTheme = isDarkTheme,
            webBgColor = webBgColor,
            callbacks = WebViewSessionCallbacks(
                getActivePageUrl = getActivePageUrl,
                onActivePageUrlChanged = onActivePageUrlChanged,
                onNavigationStateChanged = onNavigationStateChanged,
                onPageLoadedChanged = { loaded -> isPageLoaded = loaded },
                onPageFinished = {
                    isRefreshing = false
                },
                onPageThemeColorChanged = onPageThemeColorChanged,
                onNeedNotificationPermission = onNeedNotificationPermission,
                onIconReceived = onIconReceived,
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

    LaunchedEffect(session, site.keepRunningInBackground) {
        session.keepInBackground = site.keepRunningInBackground
        BackgroundWebViewPool.applyRendererPriority(webView, site.keepRunningInBackground)
        WebMediaBridge.updateBackgroundKeepSetting(
            enabled = site.keepRunningInBackground,
            siteName = site.name,
            iconBytes = site.iconPng
        )
    }

    DisposableEffect(lifecycleOwner, session, site.keepRunningInBackground) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    webView.onResume()
                    webView.resumeTimers()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (!site.keepRunningInBackground) {
                        WebMediaBridge.dispatchAction("pause")
                        WebMediaBridge.stopService()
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
            onNavigationStateChanged(webView.canGoBack(), webView.canGoForward())
        } else {
            onExitWebView()
        }
    }

    BackHandler {
        handleBackOrExit()
    }

    DisposableEffect(session, site.keepRunningInBackground) {
        onDispose {
            customViewCallback?.onCustomViewHidden()
            customViewCallback = null
            customFullscreenView = null
            BackgroundWebViewPool.release(session, site.keepRunningInBackground)
        }
    }

    val targetCameraColor = Color(
        WebPageThemeBridge.resolveCameraAreaColorArgb(
            siteUrl = site.url,
            activePageUrl = getActivePageUrl(),
            pageThemeColorArgb = pageThemeColorArgb,
            isDarkTheme = isDarkTheme,
            fallbackArgb = webBgColor
        )
    )
    val animatedCameraColor by animateColorAsState(
        targetValue = targetCameraColor,
        animationSpec = tween(durationMillis = 220),
        label = "cameraAreaColor"
    )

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
                    .background(fallbackBg)
            ) {
                // Edge-to-Edge WebView below camera/status bar cutout band
                AndroidView(
                    factory = {
                        (webView.parent as? ViewGroup)?.removeView(webView)
                        webView
                    },
                    modifier = Modifier.fillMaxSize()
                )

                androidx.compose.animation.AnimatedVisibility(
                    visible = !isPageLoaded,
                    exit = fadeOut()
                ) {
                    WebPageLoadingOverlay(site = site)
                }

                // Custom Floating WebView Controls Menu
                WebViewFloatingMenu(
                    targetView = webView,
                    isDarkTheme = isDarkTheme,
                    canGoBack = canGoBack,
                    canGoForward = canGoForward,
                    isRefreshing = isRefreshing,
                    ramUsageMbFlow = ramUsageMbFlow,
                    maxTransparencyPercent = floatingMenuMaxTransparencyPercent,
                    savedXFraction = floatingMenuXFraction,
                    savedYFraction = floatingMenuYFraction,
                    onPositionSaved = onFloatingMenuPositionSaved,
                    onExitHome = onExitWebView,
                    onBack = { handleBackOrExit() },
                    onForward = {
                        if (webView.canGoForward()) {
                            webView.goForward()
                            onNavigationStateChanged(webView.canGoBack(), webView.canGoForward())
                        }
                    },
                    onReload = {
                        isRefreshing = true
                        webView.reload()
                    },
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        }

        val fullscreenOverlay = customFullscreenView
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

@Composable
private fun WebPageLoadingOverlay(site: SavedSiteEntity) {
    val iconBitmap = remember(site.id, site.iconPng) {
        SiteIconMemoryCache.getOrDecode(site.id, site.iconPng)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = if (iconBitmap != null) {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                } else {
                    Color(site.colorHex)
                },
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.size(84.dp)
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = site.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = site.badgeText,
                            color = Color.White,
                            fontSize = if (site.badgeText.length >= 3) 24.sp else 28.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(26.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
