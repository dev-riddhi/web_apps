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
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.webapp.riddhiramansarkar.com.adblock.WebRequestBlocker
import com.webapp.riddhiramansarkar.com.media.WebMediaBridge
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.SiteIconMemoryCache
import com.webapp.riddhiramansarkar.com.ui.theme.WebAppsTheme
import com.webapp.riddhiramansarkar.com.ui.view.AppSettingsScreen
import com.webapp.riddhiramansarkar.com.ui.view.BackgroundWebViewPool
import com.webapp.riddhiramansarkar.com.ui.view.FullscreenWebViewScreen
import com.webapp.riddhiramansarkar.com.ui.view.RunningTasksOverlay
import com.webapp.riddhiramansarkar.com.ui.view.SavedSitesGridScreen
import com.webapp.riddhiramansarkar.com.ui.view.SystemBarsFullscreenEffect
import com.webapp.riddhiramansarkar.com.ui.view.WebsiteEditorDialog
import com.webapp.riddhiramansarkar.com.ui.view.WebsiteSettingsDialog
import com.webapp.riddhiramansarkar.com.ui.viewmodel.WebAppsViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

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
    val uiState by viewModel.uiState.collectAsState()
    var askedPermissionForCurrentPlayback by remember { mutableStateOf(false) }
    var hasNotificationPermission by remember {
        mutableStateOf(WebMediaBridge.hasNotificationPermission(context))
    }
    val webBgColor = MaterialTheme.colorScheme.background.toArgb()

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

    SystemBarsFullscreenEffect(
        isFullscreen = uiState.selectedSite != null,
        isDarkTheme = resolvedDarkTheme
    )

    val activeSite = uiState.selectedSite
    if (activeSite == null) {
        if (uiState.showAppSettingsDialog) {
            AppSettingsScreen(
                hasNotificationPermission = hasNotificationPermission,
                cameraPaddingExtraDp = uiState.cameraPaddingExtraDp,
                gridColumns = uiState.gridColumns,
                gridRows = uiState.gridRows,
                siteIconSizeDp = uiState.siteIconSizeDp,
                themeMode = uiState.themeMode,
                currentVersionName = uiState.currentVersionName,
                updateCheckStatus = uiState.updateCheckStatus,
                updateDownloadProgress = uiState.updateDownloadProgress,
                onCheckForUpdates = { viewModel.checkForUpdates(silent = false) },
                onDownloadAndInstallUpdate = { info -> viewModel.downloadAndInstallUpdate(info) },
                canRequestPackageInstalls = viewModel.canRequestPackageInstalls(),
                onOpenInstallPermissionSettings = viewModel::openInstallPermissionSettings,
                onThemeModeChange = viewModel::setThemeMode,
                onIncreaseGridColumns = viewModel::increaseGridColumns,
                onDecreaseGridColumns = viewModel::decreaseGridColumns,
                onIncreaseGridRows = viewModel::increaseGridRows,
                onDecreaseGridRows = viewModel::decreaseGridRows,
                onIncreaseSiteIconSize = viewModel::increaseSiteIconSize,
                onDecreaseSiteIconSize = viewModel::decreaseSiteIconSize,
                onIncreaseCameraPadding = viewModel::increaseCameraPadding,
                onDecreaseCameraPadding = viewModel::decreaseCameraPadding,
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onDismiss = viewModel::dismissAppSettings
            )
        } else {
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
                runningTasksCount = uiState.runningTasks.size,
                onTasksClick = viewModel::openRunningTasksOverlay,
                onDismissMenu = viewModel::dismissSiteMenu,
                onOpenMenu = viewModel::openSiteMenu,
                onStartDragging = viewModel::startDragging,
                onFinishDragging = viewModel::finishDragging,
                onAddClick = { viewModel.openAddDialog() },
                onEmptySlotClick = { },
                onAppSettingsClick = viewModel::openAppSettings,
                onSiteClick = { site ->
                    askedPermissionForCurrentPlayback = false
                    viewModel.openSite(site)
                },
                onEditSite = viewModel::openEditDialog,
                onDeleteSite = viewModel::deleteSite,
                onSiteSettings = viewModel::openSiteSettings,
                onMoveOrSwapSlot = viewModel::moveOrSwapSite
            )

            if (uiState.showRunningTasksOverlay) {
                RunningTasksOverlay(
                    tasks = uiState.runningTasks,
                    onOpenTask = viewModel::openTaskFromOverlay,
                    onCloseTask = viewModel::closeRunningTask,
                    onCloseAllTasks = viewModel::closeAllRunningTasks,
                    onDismiss = viewModel::dismissRunningTasksOverlay
                )
            }

            if (uiState.showAddDialog) {
                WebsiteEditorDialog(
                    title = "Add Website",
                    initialName = "",
                    initialUrl = "",
                    isSaving = uiState.isSavingSite,
                    onDismiss = viewModel::dismissAddDialog,
                    onSave = viewModel::saveNewSite
                )
            }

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
                    onSave = { adBlock, js, keepInBackground ->
                        if (keepInBackground &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !WebMediaBridge.hasNotificationPermission(context)
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        viewModel.saveSiteSettings(settingsSite.id, adBlock, js, keepInBackground)
                    }
                )
            }
        }
    } else {
        FullscreenWebViewScreen(
            site = activeSite,
            themeMode = uiState.themeMode,
            isDarkTheme = resolvedDarkTheme,
            canGoBack = uiState.canGoBack,
            canGoForward = uiState.canGoForward,
            ramUsageMbFlow = viewModel.ramUsageMb,
            cameraPaddingExtraDp = uiState.cameraPaddingExtraDp,
            pageThemeColorArgb = uiState.pageThemeColorArgb,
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
