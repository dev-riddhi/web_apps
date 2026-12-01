package com.webapp.riddhiramansarkar.com

import android.Manifest
import android.app.Activity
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.webapp.riddhiramansarkar.com.adblock.WebRequestBlocker
import com.webapp.riddhiramansarkar.com.media.WebMediaBridge
import com.webapp.riddhiramansarkar.com.ui.view.AppSettingsDialog
import com.webapp.riddhiramansarkar.com.ui.view.BackgroundWebViewPool
import com.webapp.riddhiramansarkar.com.ui.view.FullscreenWebViewScreen
import com.webapp.riddhiramansarkar.com.ui.view.SavedSitesGridScreen
import com.webapp.riddhiramansarkar.com.ui.view.SystemBarsFullscreenEffect
import com.webapp.riddhiramansarkar.com.ui.view.WebsiteEditorDialog
import com.webapp.riddhiramansarkar.com.ui.view.WebsiteSettingsDialog
import com.webapp.riddhiramansarkar.com.ui.theme.WebAppsTheme
import com.webapp.riddhiramansarkar.com.ui.viewmodel.WebAppsViewModel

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
            WebAppsTheme {
                WebAppsRoot(viewModel = viewModel)
            }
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
private fun WebAppsRoot(viewModel: WebAppsViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var askedPermissionForCurrentPlayback by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        WebMediaBridge.onNotificationPermissionResult(granted)
    }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !WebMediaBridge.hasNotificationPermission(context) &&
            !askedPermissionForCurrentPlayback
        ) {
            askedPermissionForCurrentPlayback = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    SystemBarsFullscreenEffect(isFullscreen = uiState.selectedSite != null)

    val activeSite = uiState.selectedSite
    if (activeSite == null) {
        BackHandler(enabled = BackgroundWebViewPool.hasBackgroundSessions()) {
            (context as? Activity)?.moveTaskToBack(true)
        }

        SavedSitesGridScreen(
            sites = uiState.sites,
            draggingId = uiState.draggingId,
            menuSiteId = uiState.menuSiteId,
            ramUsageMb = uiState.ramUsageMb,
            onDismissMenu = viewModel::dismissSiteMenu,
            onOpenMenu = viewModel::openSiteMenu,
            onStartDragging = viewModel::startDragging,
            onFinishDragging = viewModel::finishDragging,
            onAddClick = viewModel::openAddDialog,
            onAppSettingsClick = viewModel::openAppSettings,
            onSiteClick = { site ->
                askedPermissionForCurrentPlayback = false
                viewModel.openSite(site)
            },
            onEditSite = viewModel::openEditDialog,
            onDeleteSite = viewModel::deleteSite,
            onSiteSettings = viewModel::openSiteSettings,
            onSwapPositions = viewModel::swapSites
        )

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

        if (uiState.showAppSettingsDialog) {
            AppSettingsDialog(
                hasNotificationPermission = WebMediaBridge.hasNotificationPermission(context),
                cameraPaddingExtraDp = uiState.cameraPaddingExtraDp,
                onIncreaseCameraPadding = viewModel::increaseCameraPadding,
                onDecreaseCameraPadding = viewModel::decreaseCameraPadding,
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onDismiss = viewModel::dismissAppSettings
            )
        }
    } else {
        FullscreenWebViewScreen(
            site = activeSite,
            canGoBack = uiState.canGoBack,
            canGoForward = uiState.canGoForward,
            ramUsageMb = uiState.ramUsageMb,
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
