package com.webapp.riddhiramansarkar.com

import android.Manifest
import android.app.Activity
import android.content.ComponentCallbacks2
import android.os.Build
import android.os.Bundle
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.webapp.riddhiramansarkar.com.adblock.WebPageThemeBridge
import com.webapp.riddhiramansarkar.com.adblock.WebRequestBlocker
import com.webapp.riddhiramansarkar.com.media.WebMediaBridge
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.CookieExportResult
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.SiteCookieExporter
import com.webapp.riddhiramansarkar.com.model.SiteIconMemoryCache
import com.webapp.riddhiramansarkar.com.ui.theme.WebAppsTheme
import com.webapp.riddhiramansarkar.com.ui.view.BackgroundWebViewPool
import com.webapp.riddhiramansarkar.com.ui.view.FullscreenWebViewScreen
import com.webapp.riddhiramansarkar.com.ui.view.SavedSitesGridScreen
import com.webapp.riddhiramansarkar.com.ui.view.SystemBarsFullscreenEffect
import com.webapp.riddhiramansarkar.com.ui.view.WebsiteEditorDialog
import com.webapp.riddhiramansarkar.com.ui.view.WebsiteSettingsDialog
import com.webapp.riddhiramansarkar.com.ui.viewmodel.WebAppsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val viewModel: WebAppsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Route Service Worker fetches (used by SPAs like m.youtube.com) through the same blocker.
        ServiceWorkerController.getInstance().setServiceWorkerClient(
            object : ServiceWorkerClient() {
                override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? {
                    return WebRequestBlocker.intercept(
                        request = request,
                        activePageUrl = viewModel.activePageUrl,
                        adBlockEnabled = viewModel.activeAdBlockEnabled
                    )
                }
            }
        )

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            val themeMode = uiState.themeMode
            val systemDark = isSystemInDarkTheme()
            val resolvedDarkTheme = when (themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            WebAppsTheme(darkTheme = resolvedDarkTheme) {
                WebAppsRoot(
                    viewModel = viewModel,
                    resolvedDarkTheme = resolvedDarkTheme
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.setForegroundActive(true)
    }

    override fun onStop() {
        viewModel.setForegroundActive(false)
        super.onStop()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        @Suppress("DEPRECATION")
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            SiteIconMemoryCache.clear()
        }
    }

    override fun onDestroy() {
        if (isFinishing && !BackgroundWebViewPool.hasBackgroundSessions()) {
            BackgroundWebViewPool.destroyAll()
        }
        super.onDestroy()
    }
}

@Composable
private fun WebAppsRoot(
    viewModel: WebAppsViewModel,
    resolvedDarkTheme: Boolean
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()
    var askedPermissionForCurrentPlayback by remember { mutableStateOf(false) }
    var hasNotificationPermission by remember {
        mutableStateOf(WebMediaBridge.hasNotificationPermission(context))
    }
    var pendingCookieExport by remember { mutableStateOf<CookieExportResult?>(null) }
    var pendingCookieImportSite by remember { mutableStateOf<SavedSiteEntity?>(null) }
    val webBgColor = MaterialTheme.colorScheme.background.toArgb()

    val exportCookiesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { destinationUri ->
        val exportResult = pendingCookieExport
        pendingCookieExport = null
        if (destinationUri != null && exportResult != null) {
            coroutineScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    SiteCookieExporter.writeJsonToUri(context, destinationUri, exportResult.jsonContent)
                }
                val message = if (ok) {
                    "Exported ${exportResult.cookieCount} cookies to ${exportResult.fileName}"
                } else {
                    "Failed to save cookies file"
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importCookiesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { sourceUri ->
        val targetSite = pendingCookieImportSite
        pendingCookieImportSite = null
        if (sourceUri != null && targetSite != null) {
            coroutineScope.launch {
                val result = withContext(Dispatchers.IO) {
                    SiteCookieExporter.importSiteCookiesFromUri(context, sourceUri, targetSite)
                }
                if (result.errorMessage == null && result.importedCount > 0) {
                    BackgroundWebViewPool.destroy(targetSite.id)
                }
                val message = result.errorMessage
                    ?: "Imported ${result.importedCount} cookies for ${targetSite.name}"
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(uiState.themeMode, resolvedDarkTheme, webBgColor) {
        BackgroundWebViewPool.updateThemeForAllSessions(
            context = context,
            themeMode = uiState.themeMode,
            isDarkTheme = resolvedDarkTheme,
            webBgColor = webBgColor
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted || WebMediaBridge.hasNotificationPermission(context)
        WebMediaBridge.onNotificationPermissionResult(granted)
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !WebMediaBridge.hasNotificationPermission(context) &&
            !viewModel.hasRequestedInitialNotificationPermission()
        ) {
            viewModel.markInitialNotificationPermissionRequested()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !WebMediaBridge.hasNotificationPermission(context) &&
            !askedPermissionForCurrentPlayback
        ) {
            askedPermissionForCurrentPlayback = true
            viewModel.markInitialNotificationPermissionRequested()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val activeSite = uiState.selectedSite
    val resolvedCameraBgArgb = if (activeSite != null) {
        WebPageThemeBridge.resolveCameraAreaColorArgb(
            siteUrl = activeSite.url,
            activePageUrl = viewModel.activePageUrl,
            pageThemeColorArgb = uiState.pageThemeColorArgb,
            isDarkTheme = resolvedDarkTheme,
            fallbackArgb = webBgColor
        )
    } else {
        webBgColor
    }

    SystemBarsFullscreenEffect(
        isFullscreen = activeSite != null,
        isDarkTheme = if (activeSite != null) {
            WebPageThemeBridge.isDarkColor(resolvedCameraBgArgb)
        } else {
            resolvedDarkTheme
        }
    )

    if (activeSite == null) {
        BackHandler(enabled = BackgroundWebViewPool.hasBackgroundSessions()) {
            (context as? Activity)?.moveTaskToBack(true)
        }

        SavedSitesGridScreen(
            sites = uiState.sites,
            gridColumns = uiState.gridColumns,
            gridRows = uiState.gridRows,
            siteIconSizeDp = uiState.siteIconSizeDp,
            draggingId = uiState.draggingId,
            menuSiteId = uiState.menuSiteId,
            ramUsageMbFlow = viewModel.ramUsageMb,
            runningTasks = uiState.runningTasks,
            showRamCardOnHome = uiState.showRamCardOnHome,
            hasNotificationPermission = hasNotificationPermission,
            themeMode = uiState.themeMode,
            floatingMenuMaxTransparencyPercent = uiState.floatingMenuMaxTransparencyPercent,
            currentVersionName = uiState.currentVersionName,
            updateCheckStatus = uiState.updateCheckStatus,
            updateDownloadProgress = uiState.updateDownloadProgress,
            isSavingSite = uiState.isSavingSite,
            canRequestPackageInstalls = viewModel.canRequestPackageInstalls(),
            onOpenInstallPermissionSettings = viewModel::openInstallPermissionSettings,
            onCheckForUpdates = { viewModel.checkForUpdates(silent = false) },
            onDownloadAndInstallUpdate = { info -> viewModel.downloadAndInstallUpdate(info) },
            onToggleShowRamCardOnHome = viewModel::setShowRamCardOnHome,
            onThemeModeChange = viewModel::setThemeMode,
            onFloatingMenuMaxTransparencyChange = viewModel::setFloatingMenuMaxTransparencyPercent,
            onIncreaseGridColumns = viewModel::increaseGridColumns,
            onDecreaseGridColumns = viewModel::decreaseGridColumns,
            onIncreaseGridRows = viewModel::increaseGridRows,
            onDecreaseGridRows = viewModel::decreaseGridRows,
            onIncreaseSiteIconSize = viewModel::increaseSiteIconSize,
            onDecreaseSiteIconSize = viewModel::decreaseSiteIconSize,
            onRequestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onOpenTask = viewModel::openTaskFromOverlay,
            onCloseTask = viewModel::closeRunningTask,
            onCloseAllTasks = viewModel::closeAllRunningTasks,
            onSaveNewSite = viewModel::saveNewSite,
            onDismissMenu = viewModel::dismissSiteMenu,
            onOpenMenu = viewModel::openSiteMenu,
            onStartDragging = viewModel::startDragging,
            onFinishDragging = viewModel::finishDragging,
            onEmptySlotClick = { },
            onSiteClick = { site ->
                askedPermissionForCurrentPlayback = false
                viewModel.openSite(site)
            },
            onEditSite = viewModel::openEditDialog,
            onDeleteSite = viewModel::deleteSite,
            onSiteSettings = viewModel::openSiteSettings,
            onMoveOrSwapSlot = viewModel::moveOrSwapSite
        )

        val editingSite = uiState.editingSite
        if (editingSite != null) {
            WebsiteEditorDialog(
                title = "Edit Website",
                initialName = editingSite.name,
                initialUrl = editingSite.url,
                isSaving = uiState.isSavingSite,
                onDismiss = viewModel::dismissEditDialog,
                onSave = { name, url -> viewModel.saveEditedSite(editingSite, name, url) }
            )
        }

        val settingsSite = uiState.settingsSite
        if (settingsSite != null) {
            WebsiteSettingsDialog(
                site = settingsSite,
                onDismiss = viewModel::dismissSiteSettings,
                onExportCookies = {
                    val result = SiteCookieExporter.exportSiteCookies(settingsSite)
                    pendingCookieExport = result
                    exportCookiesLauncher.launch(result.fileName)
                },
                onImportCookies = {
                    pendingCookieImportSite = settingsSite
                    importCookiesLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onSave = { adBlock, js, keepInBackground, deviceProfile, cpuArch ->
                    if (keepInBackground &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !WebMediaBridge.hasNotificationPermission(context)
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    viewModel.saveSiteSettings(
                        siteId = settingsSite.id,
                        adBlockEnabled = adBlock,
                        javaScriptEnabled = js,
                        keepRunningInBackground = keepInBackground,
                        deviceMaskProfile = deviceProfile,
                        deviceCpuArch = cpuArch
                    )
                }
            )
        }
    } else {
        FullscreenWebViewScreen(
            site = activeSite,
            themeMode = uiState.themeMode,
            isDarkTheme = resolvedDarkTheme,
            canGoBack = uiState.canGoBack,
            canGoForward = uiState.canGoForward,
            ramUsageMbFlow = viewModel.ramUsageMb,
            pageThemeColorArgb = uiState.pageThemeColorArgb,
            floatingMenuMaxTransparencyPercent = uiState.floatingMenuMaxTransparencyPercent,
            floatingMenuXFraction = uiState.floatingMenuXFraction,
            floatingMenuYFraction = uiState.floatingMenuYFraction,
            onFloatingMenuPositionSaved = viewModel::saveFloatingMenuPosition,
            getActivePageUrl = { viewModel.activePageUrl },
            onActivePageUrlChanged = viewModel::onPageUrlChanged,
            onNavigationStateChanged = viewModel::onNavigationStateChanged,
            onPageThemeColorChanged = viewModel::onPageThemeColorChanged,
            onNeedNotificationPermission = { requestNotificationPermissionIfNeeded() },
            onIconReceived = viewModel::onWebIconReceived,
            onExitWebView = viewModel::exitWebView
        )
    }
}
