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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
                attrs.layoutInDisplayCutoutMode = if (isFullscreen) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                }
                window.attributes = attrs
            }
            val controller = WindowInsetsControllerCompat(window, view)
            controller.isAppearanceLightStatusBars = !isDarkTheme
            controller.isAppearanceLightNavigationBars = !isDarkTheme
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isFullscreen) {
                controller.hide(WindowInsetsCompat.Type.statusBars())
                controller.show(WindowInsetsCompat.Type.navigationBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (isFullscreen && window != null) {
                WindowInsetsControllerCompat(window, view)
                    .show(WindowInsetsCompat.Type.systemBars())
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
    cameraPaddingExtraDp: Int,
    pageThemeColorArgb: Int?,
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

    val session = remember(site.id, site.url, site.adBlockEnabled, site.javaScriptEnabled) {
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(fallbackBg)
    ) {
        // Full Edge-to-Edge WebView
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

        // Grouped Floating Action Cards
        WebViewFloatingControlsFab(
            isDarkTheme = isDarkTheme,
            canGoBack = canGoBack,
            canGoForward = canGoForward,
            isRefreshing = isRefreshing,
            ramUsageMbFlow = ramUsageMbFlow,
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
private fun WebViewFloatingControlsFab(
    isDarkTheme: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isRefreshing: Boolean,
    ramUsageMbFlow: StateFlow<Int>,
    onExitHome: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var isIdleTransparent by remember { mutableStateOf(false) }
    val totalAppRamMb by ramUsageMbFlow.collectAsState()
    val webViewRamMb = (totalAppRamMb - 32).coerceAtLeast(14)

    val cardBgColor = if (isDarkTheme) Color.Black else Color.White
    val cardContentColor = if (isDarkTheme) Color.White else Color.Black
    val cardBorder = BorderStroke(
        width = 1.dp,
        color = if (isDarkTheme) Color.White.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.2f)
    )

    LaunchedEffect(expanded, isIdleTransparent) {
        if (!expanded) {
            delay(2000L)
            isIdleTransparent = true
        }
    }

    val fabAlpha by animateFloatAsState(
        targetValue = if (expanded) 1f else if (isIdleTransparent) 0.22f else 0.85f,
        animationSpec = tween(durationMillis = 400),
        label = "fabAlpha"
    )

    Box(
        contentAlignment = Alignment.BottomEnd,
        modifier = modifier
            .padding(16.dp)
            .graphicsLayer { alpha = fabAlpha }
            .semantics { contentDescription = "WebView Controls Menu" }
    ) {
        if (expanded) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 68.dp)
            ) {
                // Card 1: Current Active WebView Memory Usage
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardBgColor,
                    border = cardBorder,
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        RamChipIcon(
                            tint = cardContentColor,
                            size = 18.dp
                        )
                        Text(
                            text = "$webViewRamMb MB",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = cardContentColor
                        )
                    }
                }

                // Card 2: Page Controls (Reload & Exit Home)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardBgColor,
                    border = cardBorder,
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        ReloadIconButton(
                            tint = cardContentColor,
                            isRefreshing = isRefreshing,
                            description = "Reload Page",
                            onClick = onReload
                        )
                        HomeIconButton(
                            tint = cardContentColor,
                            description = "Exit to Home",
                            onClick = onExitHome
                        )
                    }
                }

                // Card 3: Navigation Controls (Back & Forward)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardBgColor,
                    border = cardBorder,
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        ChevronButton(
                            isLeft = true,
                            enabled = canGoBack,
                            tint = cardContentColor,
                            description = "Go Back",
                            onClick = onBack
                        )
                        ChevronButton(
                            isLeft = false,
                            enabled = canGoForward,
                            tint = cardContentColor,
                            description = "Go Forward",
                            onClick = onForward
                        )
                    }
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = cardBgColor,
            border = cardBorder,
            shadowElevation = 6.dp,
            modifier = Modifier
                .size(56.dp)
                .pointerInput(Unit) {
                    var lastTapTime = 0L
                    var lastTapPosition = Offset.Zero
                    val doubleTapTimeout = viewConfiguration.doubleTapTimeoutMillis

                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull() ?: continue

                            if (change.changedToDown()) {
                                val currentTime = System.currentTimeMillis()
                                val currentPosition = change.position
                                val timeDiff = currentTime - lastTapTime
                                val dist = (currentPosition - lastTapPosition).getDistance()

                                if (timeDiff in 40L..doubleTapTimeout && dist < 100f) {
                                    // Double tap detected: consume event, wake up visibility and toggle expanded menu!
                                    change.consume()
                                    lastTapTime = 0L
                                    isIdleTransparent = false
                                    expanded = !expanded
                                } else {
                                    // Single tap: DO NOT consume change, allowing single clicks to pass through to the WebView underneath!
                                    lastTapTime = currentTime
                                    lastTapPosition = currentPosition
                                }
                            }
                        }
                    }
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (expanded) {
                    CloseCrossIcon(
                        tint = cardContentColor,
                        size = 20.dp
                    )
                } else {
                    GearIcon(
                        tint = cardContentColor,
                        size = 22.dp
                    )
                }
            }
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
