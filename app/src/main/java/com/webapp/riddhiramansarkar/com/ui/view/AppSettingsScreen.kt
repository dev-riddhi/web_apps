package com.webapp.riddhiramansarkar.com.ui.view

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.UpdateCheckStatus
import com.webapp.riddhiramansarkar.com.model.UpdateDownloadProgress
import com.webapp.riddhiramansarkar.com.model.UrlRestrictionMode
import com.webapp.riddhiramansarkar.com.ui.components.ChevronButton
import com.webapp.riddhiramansarkar.com.ui.components.CreatorSignatureCard
import com.webapp.riddhiramansarkar.com.ui.components.PageTopBar
import com.webapp.riddhiramansarkar.com.ui.components.SettingStepperSection
import com.webapp.riddhiramansarkar.com.ui.components.SettingsOptionDropdown
import com.webapp.riddhiramansarkar.com.viewmodel.common.BiometricAuthViewModel
import com.webapp.riddhiramansarkar.com.viewmodel.common.SecurityViewModel
import com.webapp.riddhiramansarkar.com.viewmodel.settings.AppSettingsViewModel
import kotlin.math.roundToInt

@Composable
fun AppSettingsScreen(
    viewModel: AppSettingsViewModel,
    biometricAuthViewModel: BiometricAuthViewModel,
    securityViewModel: SecurityViewModel,
    hasNotificationPermission: Boolean,
    hasInstallPackagesPermission: Boolean,
    hasBatteryOptimizationExemption: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestInstallPackagesPermission: () -> Unit,
    onRequestBatteryOptimizationExemption: () -> Unit,
    onNavigateToHiddenSites: () -> Unit,
    onOpenMediaTestPage: () -> Unit,
    onExportAllSitesData: () -> Unit,
    onImportAllSitesData: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val uiState by viewModel.uiState.collectAsState()
    val biometricState by biometricAuthViewModel.uiState.collectAsState()
    val securityState by securityViewModel.uiState.collectAsState()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageTopBar(title = "Settings")

            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // Section 1: Appearance & Display
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Appearance & Display",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "App & WebView Theme",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            val themeModes = AppThemeMode.entries
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                themeModes.forEachIndexed { index, mode ->
                                    SegmentedButton(
                                        selected = uiState.themeMode == mode,
                                        onClick = { viewModel.setThemeMode(mode) },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = index,
                                            count = themeModes.size
                                        ),
                                        icon = {}
                                    ) {
                                        Text(
                                            text = mode.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Show RAM Usage Card on Home",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Displays live total RAM usage by the app on home screen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.showRamCardOnHome,
                                onCheckedChange = viewModel::setShowRamCardOnHome
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Floating Icon Max Transparency",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${uiState.floatingMenuMaxTransparencyPercent}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "Idle transparency of the WebView floating button (0% opaque – 100% invisible)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            @Suppress("DEPRECATION")
                            Slider(
                                value = uiState.floatingMenuMaxTransparencyPercent.toFloat(),
                                onValueChange = { viewModel.setFloatingMenuMaxTransparencyPercent(it.roundToInt()) },
                                valueRange = AppSettingsStore.MIN_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT.toFloat()..
                                    AppSettingsStore.MAX_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT.toFloat(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Section 2: Home Grid Layout
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Home Grid Layout",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        SettingStepperSection(
                            title = "Grid Columns",
                            valueText = "${uiState.gridColumns} columns",
                            canDecrease = uiState.gridColumns > AppSettingsStore.MIN_GRID_COLUMNS,
                            canIncrease = uiState.gridColumns < AppSettingsStore.MAX_GRID_COLUMNS,
                            onDecrease = viewModel::decreaseGridColumns,
                            onIncrease = viewModel::increaseGridColumns
                        )

                        SettingStepperSection(
                            title = "Grid Rows",
                            valueText = "${uiState.gridRows} rows",
                            canDecrease = uiState.gridRows > AppSettingsStore.MIN_GRID_ROWS,
                            canIncrease = uiState.gridRows < AppSettingsStore.MAX_GRID_ROWS,
                            onDecrease = viewModel::decreaseGridRows,
                            onIncrease = viewModel::increaseGridRows
                        )

                        SettingStepperSection(
                            title = "Website Icon Size",
                            valueText = "${uiState.siteIconSizeDp} dp",
                            canDecrease = uiState.siteIconSizeDp > AppSettingsStore.MIN_SITE_ICON_SIZE_DP,
                            canIncrease = uiState.siteIconSizeDp < AppSettingsStore.MAX_SITE_ICON_SIZE_DP,
                            onDecrease = viewModel::decreaseSiteIconSize,
                            onIncrease = viewModel::increaseSiteIconSize
                        )
                    }
                }

                // Section 3: Notifications & Background Controls
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Permissions & Background Controls",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (hasNotificationPermission &&
                                hasInstallPackagesPermission &&
                                hasBatteryOptimizationExemption
                            ) {
                                "All required permissions for media notifications, background playback, and app updates are granted."
                            } else {
                                "Grant each permission below for background playback controls, unrestricted background running, and in-app updates."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onRequestNotificationPermission,
                            enabled = !hasNotificationPermission,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (hasNotificationPermission) {
                                    "Notification Permission Granted"
                                } else {
                                    "Allow Notification Permission"
                                }
                            )
                        }
                        Button(
                            onClick = onRequestInstallPackagesPermission,
                            enabled = !hasInstallPackagesPermission,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (hasInstallPackagesPermission) {
                                    "App Update Installs Allowed"
                                } else {
                                    "Allow App Update Installs"
                                }
                            )
                        }
                        Button(
                            onClick = onRequestBatteryOptimizationExemption,
                            enabled = !hasBatteryOptimizationExemption,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (hasBatteryOptimizationExemption) {
                                    "Unrestricted Background Allowed"
                                } else {
                                    "Allow Unrestricted Background"
                                }
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenMediaTestPage,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open Media Bridge Test Page")
                        }
                    }
                }

                // Section 4: Security
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Security",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Unlock with Fingerprint",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (biometricState.isFingerprintRegistered) {
                                        "Use registered fingerprint for locked sites"
                                    } else {
                                        "Fingerprint not registered on device"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = biometricState.unlockWithFingerprint && biometricState.isFingerprintRegistered,
                                enabled = biometricState.isFingerprintRegistered,
                                onCheckedChange = biometricAuthViewModel::setUnlockWithFingerprint
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Unlock with Face",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (biometricState.isFaceRegistered) {
                                        "Use registered face unlock for locked sites"
                                    } else {
                                        "Face unlock not registered on device"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = biometricState.unlockWithFace && biometricState.isFaceRegistered,
                                enabled = biometricState.isFaceRegistered,
                                onCheckedChange = biometricAuthViewModel::setUnlockWithFace
                            )
                        }

                        SettingsOptionDropdown(
                            label = "URL Duplicate Restriction",
                            selectedTitle = securityState.urlRestrictionMode.label,
                            selectedSubtitle = securityState.urlRestrictionMode.subtitle,
                            options = UrlRestrictionMode.entries,
                            isSelected = { it == securityState.urlRestrictionMode },
                            optionTitle = { it.label },
                            optionSubtitle = { it.subtitle },
                            onSelect = { mode ->
                                if (mode != securityState.urlRestrictionMode) {
                                    biometricAuthViewModel.authenticate(
                                        activity = activity,
                                        title = "URL Restriction",
                                        subtitle = "Authenticate to change URL restriction mode",
                                        onSuccess = { securityViewModel.setUrlRestrictionMode(mode) },
                                        onError = { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                            }
                        )
                    }
                }

                // Section 5: Hidden Sites
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Hidden Sites",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Hidden websites are removed from your Home grid and auto-locked.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Show Hidden Sites in Navigation Bar",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Show or hide the Hidden tab in the bottom bar",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.showHiddenSitesTab,
                                onCheckedChange = viewModel::setShowHiddenSitesTab
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                biometricAuthViewModel.authenticate(
                                    activity = activity,
                                    title = "Hidden Sites",
                                    subtitle = "Authenticate to open hidden sites",
                                    onSuccess = onNavigateToHiddenSites,
                                    onError = { msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("View Hidden Sites (${uiState.hiddenSites.size})")
                        }
                    }
                }

                // Section 6: Backup & Restore (All Sites Data)
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Backup & Restore (All Sites Data)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Export or import Cookies, localStorage, and sessionStorage for all saved sites as JSON.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilledTonalButton(
                                onClick = onExportAllSitesData,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Export All JSON")
                            }
                            OutlinedButton(
                                onClick = onImportAllSitesData,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Import All JSON")
                            }
                        }
                    }
                }

                // Section 7: App Updates
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "App Updates",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Text(
                                    text = "Installed Version",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "v${uiState.currentVersionName}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            FilledTonalButton(
                                onClick = { viewModel.checkForUpdates(silent = false) },
                                enabled = uiState.updateCheckStatus !is UpdateCheckStatus.Checking
                            ) {
                                Text(
                                    if (uiState.updateCheckStatus is UpdateCheckStatus.Checking) {
                                        "Checking..."
                                    } else {
                                        "Check Updates"
                                    }
                                )
                            }
                        }

                        when (val checkStatus = uiState.updateCheckStatus) {
                            is UpdateCheckStatus.UpToDate -> {
                                Text(
                                    text = "App is up to date.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            is UpdateCheckStatus.Error -> {
                                Text(
                                    text = checkStatus.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            is UpdateCheckStatus.UpdateAvailable,
                            is UpdateCheckStatus.ReleasesLoaded -> {
                                val releasesLoaded = checkStatus as? UpdateCheckStatus.ReleasesLoaded
                                val info = releasesLoaded?.selectedRelease
                                    ?: (checkStatus as? UpdateCheckStatus.UpdateAvailable)?.info
                                if (info != null) {
                                    val isNewer = info.versionCode > uiState.currentVersionCode
                                    val isCurrent = info.versionCode == uiState.currentVersionCode
                                    val isOlder = info.versionCode < uiState.currentVersionCode
                                    val statusBadge = when {
                                        isNewer -> "New Update Available"
                                        isCurrent -> "Installed Version"
                                        else -> "Previous Version"
                                    }

                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.padding(16.dp)
                                        ) {
                                            if (releasesLoaded != null && releasesLoaded.releases.size > 1) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    ChevronButton(
                                                        isLeft = true,
                                                        enabled = releasesLoaded.selectedIndex > 0,
                                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        description = "Newer Release",
                                                        onClick = viewModel::selectNewerRelease
                                                    )
                                                    Text(
                                                        text = if (releasesLoaded.selectedIndex == 0) {
                                                            "Latest (${releasesLoaded.selectedIndex + 1}/${releasesLoaded.releases.size})"
                                                        } else {
                                                            "Release ${releasesLoaded.selectedIndex + 1}/${releasesLoaded.releases.size}"
                                                        },
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                    ChevronButton(
                                                        isLeft = false,
                                                        enabled = releasesLoaded.selectedIndex < releasesLoaded.releases.lastIndex,
                                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        description = "Previous Release",
                                                        onClick = viewModel::selectPreviousRelease
                                                    )
                                                }
                                            }

                                            Text(
                                                text = "$statusBadge: v${info.versionName}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Text(
                                                text = info.releaseNotes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (info.sha256.isNotBlank()) {
                                                Text(
                                                    text = "SHA-256: ${info.sha256.take(16)}...",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                                )
                                            }
                                            if (isOlder) {
                                                Text(
                                                    text = "Note: Android requires uninstalling the newer version before installing an older APK.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                                )
                                            }

                                            when (val dlStatus = uiState.updateDownloadProgress) {
                                                is UpdateDownloadProgress.Idle -> {
                                                    Button(
                                                        onClick = { viewModel.downloadAndInstallUpdate(info) },
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Text(
                                                            when {
                                                                isNewer -> "Download & Update"
                                                                isCurrent -> "Reinstall v${info.versionName}"
                                                                else -> "Download v${info.versionName}"
                                                            }
                                                        )
                                                    }
                                                }
                                            is UpdateDownloadProgress.Downloading -> {
                                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(
                                                        text = "Downloading update... ${dlStatus.progressPercent}%",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                    LinearProgressIndicator(
                                                        progress = { dlStatus.progressPercent / 100f },
                                                        modifier = Modifier.fillMaxWidth()
                                                    )
                                                }
                                            }
                                            is UpdateDownloadProgress.VerifyingChecksum -> {
                                                Text(
                                                    text = "Verifying SHA-256 Checksum...",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                            is UpdateDownloadProgress.ReadyToInstall -> {
                                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(
                                                        text = "Checksum Verified ✓",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                    if (!viewModel.canRequestPackageInstalls()) {
                                                        Text(
                                                            text = "Permission is required to install unknown apps. Enable 'Allow from this source' in settings to install updates.",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                                        )
                                                        Button(
                                                            onClick = viewModel::openInstallPermissionSettings,
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Text("Allow Install Permission")
                                                        }
                                                    } else {
                                                        Button(
                                                            onClick = { viewModel.promptInstallApk(dlStatus.apkFile) },
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Text("Install Package")
                                                        }
                                                    }
                                                }
                                            }
                                            is UpdateDownloadProgress.ReadyToDowngrade -> {
                                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Text(
                                                        text = "Saved to ${dlStatus.savedLocation} (Checksum Verified ✓)",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                    Text(
                                                        text = "To downgrade: back up your WebView login data first, then uninstall this version and install ${dlStatus.savedLocation} from your Downloads folder.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                    OutlinedButton(
                                                        onClick = onExportAllSitesData,
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Text("Backup All Sites Data (JSON)")
                                                    }
                                                    Button(
                                                        onClick = viewModel::promptUninstallSelf,
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Text("Uninstall Current App")
                                                    }
                                                }
                                            }
                                            is UpdateDownloadProgress.Failed -> {
                                                Text(
                                                    text = "Error: ${dlStatus.reason}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                                Button(
                                                    onClick = { viewModel.downloadAndInstallUpdate(info) },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text("Retry Download")
                                                }
                                            }
                                        }
                                    }
                                }
                                }
                            }
                            else -> {}
                        }
                    }
                }

                CreatorSignatureCard()
            }
        }
    }
}
