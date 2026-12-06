package com.webapp.riddhiramansarkar.com

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.webapp.riddhiramansarkar.com.adblock.WebPageThemeBridge
import com.webapp.riddhiramansarkar.com.adblock.WebRequestBlocker
import com.webapp.riddhiramansarkar.com.media.WebMediaBridge
import com.webapp.riddhiramansarkar.com.model.AppRamMonitor
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.BulkSiteExportResult
import com.webapp.riddhiramansarkar.com.model.CookieExportResult
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.SiteIconMemoryCache
import com.webapp.riddhiramansarkar.com.model.SiteKeepRunningMode
import com.webapp.riddhiramansarkar.com.ui.components.GearIcon
import com.webapp.riddhiramansarkar.com.ui.components.HiddenLockIcon
import com.webapp.riddhiramansarkar.com.ui.components.HomeIconButton
import com.webapp.riddhiramansarkar.com.ui.components.PlusIcon
import com.webapp.riddhiramansarkar.com.ui.components.SystemBarsFullscreenEffect
import com.webapp.riddhiramansarkar.com.ui.components.TasksWindowIcon
import com.webapp.riddhiramansarkar.com.ui.theme.WebAppsTheme
import com.webapp.riddhiramansarkar.com.ui.view.AddWebsiteScreen
import com.webapp.riddhiramansarkar.com.ui.view.AppSettingsScreen
import com.webapp.riddhiramansarkar.com.ui.view.FullscreenWebViewScreen
import com.webapp.riddhiramansarkar.com.ui.view.HiddenSitesScreen
import com.webapp.riddhiramansarkar.com.ui.view.HomeScreen
import com.webapp.riddhiramansarkar.com.ui.view.RunningTasksScreen
import com.webapp.riddhiramansarkar.com.viewmodel.addsite.AddWebsiteViewModel
import com.webapp.riddhiramansarkar.com.viewmodel.common.BiometricAuthViewModel
import com.webapp.riddhiramansarkar.com.viewmodel.common.SecurityViewModel
import com.webapp.riddhiramansarkar.com.viewmodel.hidden.HiddenSitesViewModel
import com.webapp.riddhiramansarkar.com.viewmodel.home.HomeGridViewModel
import com.webapp.riddhiramansarkar.com.viewmodel.settings.AppSettingsViewModel
import com.webapp.riddhiramansarkar.com.viewmodel.tasks.RunningTasksViewModel
import com.webapp.riddhiramansarkar.com.viewmodel.webview.WebViewScreenViewModel
import com.webapp.riddhiramansarkar.com.webview.ActivityLifecycleEvent
import com.webapp.riddhiramansarkar.com.webview.BackgroundWebViewHostLayout
import com.webapp.riddhiramansarkar.com.webview.BackgroundWebViewPool
import kotlinx.coroutines.launch

private enum class HomeNavigationTab {
    HOME,
    TASKS,
    HIDDEN,
    ADD,
    SETTINGS
}

class MainActivity : FragmentActivity() {

    private val homeViewModel: HomeGridViewModel by viewModels()
    private val hiddenSitesViewModel: HiddenSitesViewModel by viewModels()
    private val tasksViewModel: RunningTasksViewModel by viewModels()
    private val addWebsiteViewModel: AddWebsiteViewModel by viewModels()
    private val settingsViewModel: AppSettingsViewModel by viewModels()
    private val webViewModel: WebViewScreenViewModel by viewModels()
    private val biometricAuthViewModel: BiometricAuthViewModel by viewModels()
    private val securityViewModel: SecurityViewModel by viewModels()

    private val permissionRefreshSignal = androidx.compose.runtime.mutableIntStateOf(0)
    private val pendingMediaTestUrlSignal = mutableStateOf<String?>(null)

    companion object {
        private const val MEDIA_TEST_SITE_ID = "__media_bridge_test__"
        private const val EXTRA_OPEN_MEDIA_TEST = "open_media_bridge_test"
        private const val EXTRA_AUTO_CYCLE_TEST = "auto_cycle_test"
        private const val MEDIA_TEST_BASE_URL =
            "https://appassets.androidplatform.net/assets/html/media_bridge_test.html"
    }

    private fun handleMediaTestIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_MEDIA_TEST, false) == true) {
            val auto = intent.getBooleanExtra(EXTRA_AUTO_CYCLE_TEST, false)
            pendingMediaTestUrlSignal.value = if (auto) {
                "$MEDIA_TEST_BASE_URL?auto=1"
            } else {
                MEDIA_TEST_BASE_URL
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleMediaTestIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleMediaTestIntent(intent)
        enableEdgeToEdge()
        BackgroundWebViewPool.dispatchActivityLifecycle(ActivityLifecycleEvent.ON_CREATE)

        // Route Service Worker fetches (used by SPAs like m.youtube.com) through the same blocker.
        ServiceWorkerController.getInstance().setServiceWorkerClient(
            object : ServiceWorkerClient() {
                override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? {
                    return WebRequestBlocker.intercept(
                        request = request,
                        activePageUrl = webViewModel.activePageUrl,
                        adBlockEnabled = webViewModel.activeAdBlockEnabled
                    )
                }
            }
        )

        setContent {
            val settingsState by settingsViewModel.uiState.collectAsState()
            val themeMode = settingsState.themeMode
            val systemDark = isSystemInDarkTheme()
            val resolvedDarkTheme = when (themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            WebAppsTheme(darkTheme = resolvedDarkTheme) {
                WebAppsRoot(
                    homeViewModel = homeViewModel,
                    hiddenSitesViewModel = hiddenSitesViewModel,
                    tasksViewModel = tasksViewModel,
                    addWebsiteViewModel = addWebsiteViewModel,
                    settingsViewModel = settingsViewModel,
                    webViewModel = webViewModel,
                    biometricAuthViewModel = biometricAuthViewModel,
                    securityViewModel = securityViewModel,
                    resolvedDarkTheme = resolvedDarkTheme,
                    permissionRefreshTick = permissionRefreshSignal.intValue,
                    pendingMediaTestUrl = pendingMediaTestUrlSignal.value,
                    onConsumeMediaTestUrl = { pendingMediaTestUrlSignal.value = null },
                    onOpenMediaTestPage = { url ->
                        webViewModel.openSite(
                            SavedSiteEntity(
                                id = MEDIA_TEST_SITE_ID,
                                name = "Media Bridge Test",
                                url = url,
                                position = -1,
                                badgeText = "MT",
                                colorHex = 0xFF1E88E5,
                                adBlockEnabled = false,
                                javaScriptEnabled = true,
                                keepRunningInBackground = true,
                                keepRunningMode = SiteKeepRunningMode.KEEP_RUNNING_ON_EXIT_OR_LOCK.storageValue
                            )
                        )
                    }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AppRamMonitor.setForegroundActive(true)
        BackgroundWebViewPool.dispatchActivityLifecycle(ActivityLifecycleEvent.ON_START)
    }

    override fun onResume() {
        super.onResume()
        permissionRefreshSignal.intValue++
        biometricAuthViewModel.refreshAvailability()
        BackgroundWebViewPool.dispatchActivityLifecycle(ActivityLifecycleEvent.ON_RESUME)
    }

    override fun onPause() {
        BackgroundWebViewPool.dispatchActivityLifecycle(ActivityLifecycleEvent.ON_PAUSE)
        super.onPause()
    }

    override fun onStop() {
        AppRamMonitor.setForegroundActive(false)
        biometricAuthViewModel.invalidateAllTaskAuth()
        if (!isChangingConfigurations) {
            val activeSite = webViewModel.uiState.value.selectedSite
            if (activeSite != null) {
                val isLocked = activeSite.lockSite || activeSite.hideSite
                when {
                    isLocked -> {
                        BackgroundWebViewPool.pauseAndMoveLockedToBackground(activeSite.id)
                        webViewModel.exitWebView(keepTaskEntry = true)
                    }
                    activeSite.resolvedKeepRunningMode == SiteKeepRunningMode.OFF -> {
                        webViewModel.exitWebView(keepTaskEntry = false)
                        BackgroundWebViewPool.destroy(activeSite.id)
                    }
                    else -> Unit
                }
            }
        }
        BackgroundWebViewPool.dispatchActivityLifecycle(ActivityLifecycleEvent.ON_STOP)
        super.onStop()
    }

    override fun onRestart() {
        super.onRestart()
        BackgroundWebViewPool.dispatchActivityLifecycle(ActivityLifecycleEvent.ON_RESTART)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        @Suppress("DEPRECATION")
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            SiteIconMemoryCache.clear()
        }
    }

    override fun onDestroy() {
        BackgroundWebViewPool.dispatchActivityLifecycle(
            event = ActivityLifecycleEvent.ON_DESTROY,
            isFinishing = isFinishing
        )
        if (isFinishing && !BackgroundWebViewPool.hasBackgroundSessions()) {
            BackgroundWebViewPool.destroyAll()
        }
        super.onDestroy()
    }
}

@SuppressLint("BatteryLife")
@Composable
private fun WebAppsRoot(
    homeViewModel: HomeGridViewModel,
    hiddenSitesViewModel: HiddenSitesViewModel,
    tasksViewModel: RunningTasksViewModel,
    addWebsiteViewModel: AddWebsiteViewModel,
    settingsViewModel: AppSettingsViewModel,
    webViewModel: WebViewScreenViewModel,
    biometricAuthViewModel: BiometricAuthViewModel,
    securityViewModel: SecurityViewModel,
    resolvedDarkTheme: Boolean,
    permissionRefreshTick: Int,
    pendingMediaTestUrl: String?,
    onConsumeMediaTestUrl: () -> Unit,
    onOpenMediaTestPage: (String) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val coroutineScope = rememberCoroutineScope()
    val settingsState by settingsViewModel.uiState.collectAsState()
    val webUiState by webViewModel.uiState.collectAsState()
    val tasksUiState by tasksViewModel.uiState.collectAsState()

    var selectedTab by rememberSaveable { mutableStateOf(HomeNavigationTab.HOME) }
    var askedPermissionForCurrentPlayback by remember { mutableStateOf(false) }
    var hasNotificationPermission by remember(permissionRefreshTick) {
        mutableStateOf(WebMediaBridge.hasNotificationPermission(context))
    }
    val hasInstallPackagesPermission = remember(permissionRefreshTick) {
        settingsViewModel.canRequestPackageInstalls()
    }
    val hasBatteryOptimizationExemption = remember(permissionRefreshTick) {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true
    }
    var pendingCookieExport by remember { mutableStateOf<CookieExportResult?>(null) }
    var pendingCookieImportSite by remember { mutableStateOf<SavedSiteEntity?>(null) }
    var pendingAllSitesExport by remember { mutableStateOf<BulkSiteExportResult?>(null) }
    val webBgColor = MaterialTheme.colorScheme.background.toArgb()

    val exportCookiesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { destinationUri ->
        val exportResult = pendingCookieExport
        pendingCookieExport = null
        if (destinationUri != null && exportResult != null) {
            coroutineScope.launch {
                val ok = homeViewModel.writeCookieExportToUri(destinationUri, exportResult.jsonContent)
                val message = if (ok) {
                    "Exported ${exportResult.cookieCount} cookies, ${exportResult.localStorageCount} localStorage & ${exportResult.sessionStorageCount} sessionStorage items to ${exportResult.fileName}"
                } else {
                    "Failed to save site data file"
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
                val result = homeViewModel.importCookiesFromUri(sourceUri, targetSite)
                val message = result.errorMessage
                    ?: "Imported ${result.importedCount} cookies, ${result.localStorageCount} localStorage & ${result.sessionStorageCount} sessionStorage items for ${targetSite.name}"
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportAllSitesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { destinationUri ->
        val exportResult = pendingAllSitesExport
        pendingAllSitesExport = null
        if (destinationUri != null && exportResult != null) {
            coroutineScope.launch {
                val ok = settingsViewModel.writeAllSitesExportToUri(
                    destinationUri,
                    exportResult.jsonContent
                )
                val message = if (ok) {
                    "Exported ${exportResult.siteCount} sites (${exportResult.cookieCount} cookies, ${exportResult.localStorageCount} localStorage, ${exportResult.sessionStorageCount} sessionStorage)"
                } else {
                    "Failed to save all-sites backup file"
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importAllSitesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { sourceUri ->
        if (sourceUri != null) {
            coroutineScope.launch {
                val result = settingsViewModel.importAllSitesDataFromUri(sourceUri)
                val message = result.errorMessage
                    ?: "Imported ${result.siteCount} sites (${result.importedCookieCount} cookies, ${result.localStorageCount} localStorage, ${result.sessionStorageCount} sessionStorage)"
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(settingsState.themeMode, resolvedDarkTheme, webBgColor) {
        BackgroundWebViewPool.updateThemeForAllSessions(
            context = context,
            themeMode = settingsState.themeMode,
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

    LaunchedEffect(pendingMediaTestUrl) {
        val url = pendingMediaTestUrl ?: return@LaunchedEffect
        onConsumeMediaTestUrl()
        askedPermissionForCurrentPlayback = false
        onOpenMediaTestPage(url)
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !WebMediaBridge.hasNotificationPermission(context) &&
            !settingsViewModel.hasRequestedInitialNotificationPermission()
        ) {
            settingsViewModel.markInitialNotificationPermissionRequested()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !WebMediaBridge.hasNotificationPermission(context) &&
            !askedPermissionForCurrentPlayback
        ) {
            askedPermissionForCurrentPlayback = true
            settingsViewModel.markInitialNotificationPermissionRequested()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val activeSite = webUiState.selectedSite
    LaunchedEffect(activeSite?.id) {
        if (activeSite == null) {
            biometricAuthViewModel.invalidateAllTaskAuth()
        }
    }
    LaunchedEffect(settingsState.showHiddenSitesTab) {
        if (!settingsState.showHiddenSitesTab && selectedTab == HomeNavigationTab.HIDDEN) {
            selectedTab = HomeNavigationTab.HOME
        }
    }
    val resolvedCameraBgArgb = if (activeSite != null) {
        WebPageThemeBridge.resolveCameraAreaColorArgb(
            siteUrl = activeSite.url,
            activePageUrl = webViewModel.activePageUrl,
            pageThemeColorArgb = webUiState.pageThemeColorArgb,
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

    val hostLayout = remember(context) { BackgroundWebViewHostLayout(context) }
    DisposableEffect(hostLayout) {
        BackgroundWebViewPool.attachHostLayout(hostLayout)
        onDispose {
            BackgroundWebViewPool.detachHostLayout(hostLayout)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { hostLayout },
            update = { layout ->
                val activeWebView = activeSite?.let { BackgroundWebViewPool.getWebView(it.id) }
                layout.setInteractionState(
                    activeWebView = activeWebView,
                    allowTouch = activeSite != null
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
        )

    if (activeSite == null) {
        BackHandler(enabled = selectedTab == HomeNavigationTab.HOME && BackgroundWebViewPool.hasBackgroundSessions()) {
            (context as? Activity)?.moveTaskToBack(true)
        }

        Scaffold(
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    NavigationBarItem(
                        selected = selectedTab == HomeNavigationTab.HOME,
                        onClick = { selectedTab = HomeNavigationTab.HOME },
                        icon = {
                            HomeIconButton(
                                tint = if (selectedTab == HomeNavigationTab.HOME) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                description = "Home Grid",
                                onClick = { selectedTab = HomeNavigationTab.HOME }
                            )
                        },
                        label = { Text("Home") }
                    )

                    NavigationBarItem(
                        selected = selectedTab == HomeNavigationTab.TASKS,
                        onClick = { selectedTab = HomeNavigationTab.TASKS },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (tasksUiState.tasks.isNotEmpty()) {
                                        Badge { Text("${tasksUiState.tasks.size}") }
                                    }
                                }
                            ) {
                                TasksWindowIcon(
                                    tint = if (selectedTab == HomeNavigationTab.TASKS) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    size = 20.dp
                                )
                            }
                        },
                        label = { Text("Tasks") }
                    )

                    if (settingsState.showHiddenSitesTab) {
                        NavigationBarItem(
                            selected = selectedTab == HomeNavigationTab.HIDDEN,
                            onClick = {
                                if (selectedTab != HomeNavigationTab.HIDDEN) {
                                    biometricAuthViewModel.authenticate(
                                        activity = activity,
                                        title = "Hidden Sites",
                                        subtitle = "Authenticate to open hidden apps",
                                        onSuccess = { selectedTab = HomeNavigationTab.HIDDEN },
                                        onError = { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                            },
                            icon = {
                                HiddenLockIcon(
                                    tint = if (selectedTab == HomeNavigationTab.HIDDEN) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    size = 20.dp
                                )
                            },
                            label = { Text("Hidden") }
                        )
                    }

                    NavigationBarItem(
                        selected = selectedTab == HomeNavigationTab.ADD,
                        onClick = { selectedTab = HomeNavigationTab.ADD },
                        icon = {
                            PlusIcon(
                                tint = if (selectedTab == HomeNavigationTab.ADD) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                size = 22.dp
                            )
                        },
                        label = { Text("Add") }
                    )

                    NavigationBarItem(
                        selected = selectedTab == HomeNavigationTab.SETTINGS,
                        onClick = { selectedTab = HomeNavigationTab.SETTINGS },
                        icon = {
                            GearIcon(
                                tint = if (selectedTab == HomeNavigationTab.SETTINGS) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                size = 20.dp
                            )
                        },
                        label = { Text("Settings") }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    HomeNavigationTab.HOME -> {
                        HomeScreen(
                            viewModel = homeViewModel,
                            biometricAuthViewModel = biometricAuthViewModel,
                            onSiteClick = { site ->
                                askedPermissionForCurrentPlayback = false
                                webViewModel.openSite(site)
                            },
                            onExportCookies = { site ->
                                coroutineScope.launch {
                                    val result = homeViewModel.prepareCookieExport(site)
                                    pendingCookieExport = result
                                    exportCookiesLauncher.launch(result.fileName)
                                }
                            },
                            onImportCookies = { site ->
                                pendingCookieImportSite = site
                                importCookiesLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onDeleteCookies = { site ->
                                val result = homeViewModel.deleteCookiesForSite(site)
                                val message = if (result.deletedCount > 0) {
                                    "Deleted ${result.deletedCount} cookies and site storage for ${site.name}"
                                } else {
                                    "Cleared site storage for ${site.name}"
                                }
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                            },
                            onEnsureBackgroundNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !WebMediaBridge.hasNotificationPermission(context)
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        )
                    }
                    HomeNavigationTab.TASKS -> {
                        RunningTasksScreen(
                            viewModel = tasksViewModel,
                            biometricAuthViewModel = biometricAuthViewModel,
                            onOpenTask = { siteId ->
                                askedPermissionForCurrentPlayback = false
                                webViewModel.openSiteById(siteId)
                            },
                            onBackToHome = { selectedTab = HomeNavigationTab.HOME }
                        )
                    }
                    HomeNavigationTab.HIDDEN -> {
                        HiddenSitesScreen(
                            viewModel = hiddenSitesViewModel,
                            biometricAuthViewModel = biometricAuthViewModel,
                            onSiteClick = { site ->
                                askedPermissionForCurrentPlayback = false
                                webViewModel.openSite(site)
                            },
                            onExportCookies = { site ->
                                coroutineScope.launch {
                                    val result = hiddenSitesViewModel.prepareCookieExport(site)
                                    pendingCookieExport = result
                                    exportCookiesLauncher.launch(result.fileName)
                                }
                            },
                            onImportCookies = { site ->
                                pendingCookieImportSite = site
                                importCookiesLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onDeleteCookies = { site ->
                                val result = hiddenSitesViewModel.deleteCookiesForSite(site)
                                val message = if (result.deletedCount > 0) {
                                    "Deleted ${result.deletedCount} cookies and site storage for ${site.name}"
                                } else {
                                    "Cleared site storage for ${site.name}"
                                }
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                            },
                            onEnsureBackgroundNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !WebMediaBridge.hasNotificationPermission(context)
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onBackToHome = { selectedTab = HomeNavigationTab.HOME }
                        )
                    }
                    HomeNavigationTab.ADD -> {
                        AddWebsiteScreen(
                            viewModel = addWebsiteViewModel,
                            biometricAuthViewModel = biometricAuthViewModel,
                            securityViewModel = securityViewModel,
                            onBackToHome = { selectedTab = HomeNavigationTab.HOME }
                        )
                    }
                    HomeNavigationTab.SETTINGS -> {
                        AppSettingsScreen(
                            viewModel = settingsViewModel,
                            biometricAuthViewModel = biometricAuthViewModel,
                            securityViewModel = securityViewModel,
                            hasNotificationPermission = hasNotificationPermission,
                            hasInstallPackagesPermission = hasInstallPackagesPermission,
                            hasBatteryOptimizationExemption = hasBatteryOptimizationExemption,
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onRequestInstallPackagesPermission = {
                                settingsViewModel.openInstallPermissionSettings()
                            },
                            onRequestBatteryOptimizationExemption = {
                                runCatching {
                                    val intent = Intent(
                                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                    context.startActivity(intent)
                                }.onFailure {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        )
                                    }
                                }
                            },
                            onNavigateToHiddenSites = {
                                selectedTab = HomeNavigationTab.HIDDEN
                            },
                            onOpenMediaTestPage = {
                                askedPermissionForCurrentPlayback = false
                                onOpenMediaTestPage("https://appassets.androidplatform.net/assets/html/media_bridge_test.html")
                            },
                            onExportAllSitesData = {
                                coroutineScope.launch {
                                    val result = settingsViewModel.prepareAllSitesDataExport()
                                    pendingAllSitesExport = result
                                    exportAllSitesLauncher.launch(result.fileName)
                                }
                            },
                            onImportAllSitesData = {
                                importAllSitesLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onDismiss = { selectedTab = HomeNavigationTab.HOME }
                        )
                    }
                }
            }
        }
    } else {
        FullscreenWebViewScreen(
            site = activeSite,
            viewModel = webViewModel,
            themeMode = settingsState.themeMode,
            isDarkTheme = resolvedDarkTheme,
            onNeedNotificationPermission = { requestNotificationPermissionIfNeeded() }
        )
    }
    }
}
