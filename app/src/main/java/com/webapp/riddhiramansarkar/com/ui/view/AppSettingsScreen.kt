package com.webapp.riddhiramansarkar.com.ui.view

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.AppUpdateInfo
import com.webapp.riddhiramansarkar.com.model.UpdateCheckStatus
import com.webapp.riddhiramansarkar.com.model.UpdateDownloadProgress

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsScreen(
    hasNotificationPermission: Boolean,
    gridColumns: Int,
    gridRows: Int,
    siteIconSizeDp: Int,
    showRamCardOnHome: Boolean,
    themeMode: AppThemeMode,
    floatingMenuMaxTransparencyPercent: Int,
    currentVersionName: String,
    updateCheckStatus: UpdateCheckStatus,
    updateDownloadProgress: UpdateDownloadProgress,
    onCheckForUpdates: () -> Unit,
    onDownloadAndInstallUpdate: (AppUpdateInfo) -> Unit,
    canRequestPackageInstalls: Boolean,
    onOpenInstallPermissionSettings: () -> Unit,
    onToggleShowRamCardOnHome: (Boolean) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onFloatingMenuMaxTransparencyChange: (Int) -> Unit,
    onIncreaseGridColumns: () -> Unit,
    onDecreaseGridColumns: () -> Unit,
    onIncreaseGridRows: () -> Unit,
    onDecreaseGridRows: () -> Unit,
    onIncreaseSiteIconSize: () -> Unit,
    onDecreaseSiteIconSize: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    Scaffold(
        contentWindowInsets = WindowInsets.systemBars,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { paddingValues ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // Section 1: Appearance & Display
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth()
                ) {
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

                        // Theme Mode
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
                                        selected = themeMode == mode,
                                        onClick = { onThemeModeChange(mode) },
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

                        // RAM Card Toggle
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
                                    text = "Displays live total RAM and per-site background usage on home screen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = showRamCardOnHome,
                                onCheckedChange = onToggleShowRamCardOnHome
                            )
                        }

                        // Floating Menu Max Transparency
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
                                    text = "$floatingMenuMaxTransparencyPercent%",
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
                            Slider(
                                value = floatingMenuMaxTransparencyPercent.toFloat(),
                                onValueChange = { onFloatingMenuMaxTransparencyChange(it.roundToInt()) },
                                valueRange = AppSettingsStore.MIN_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT.toFloat()..
                                    AppSettingsStore.MAX_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT.toFloat(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Section 2: Home Grid Layout
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth()
                ) {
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
                            valueText = "$gridColumns columns",
                            canDecrease = gridColumns > AppSettingsStore.MIN_GRID_COLUMNS,
                            canIncrease = gridColumns < AppSettingsStore.MAX_GRID_COLUMNS,
                            onDecrease = onDecreaseGridColumns,
                            onIncrease = onIncreaseGridColumns
                        )

                        SettingStepperSection(
                            title = "Grid Rows",
                            valueText = "$gridRows rows",
                            canDecrease = gridRows > AppSettingsStore.MIN_GRID_ROWS,
                            canIncrease = gridRows < AppSettingsStore.MAX_GRID_ROWS,
                            onDecrease = onDecreaseGridRows,
                            onIncrease = onIncreaseGridRows
                        )

                        SettingStepperSection(
                            title = "Website Icon Size",
                            valueText = "$siteIconSizeDp dp",
                            canDecrease = siteIconSizeDp > AppSettingsStore.MIN_SITE_ICON_SIZE_DP,
                            canIncrease = siteIconSizeDp < AppSettingsStore.MAX_SITE_ICON_SIZE_DP,
                            onDecrease = onDecreaseSiteIconSize,
                            onIncrease = onIncreaseSiteIconSize
                        )
                    }
                }

                // Section 3: Notifications & Background Controls
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth()
                ) {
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
                            text = if (hasNotificationPermission) {
                                "Media playback notifications and background controls are enabled."
                            } else {
                                "Grant notification permission to show media controls when websites run in background."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!hasNotificationPermission) {
                            Button(onClick = onRequestNotificationPermission) {
                                Text("Allow Notification Permission")
                            }
                        }
                    }
                }

                // Section 4: App Updates
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth()
                ) {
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
                                    text = "v$currentVersionName",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            FilledTonalButton(
                                onClick = onCheckForUpdates,
                                enabled = updateCheckStatus !is UpdateCheckStatus.Checking
                            ) {
                                Text(if (updateCheckStatus is UpdateCheckStatus.Checking) "Checking..." else "Check Updates")
                            }
                        }

                        when (updateCheckStatus) {
                            is UpdateCheckStatus.UpToDate -> {
                                Text(
                                    text = "App is up to date.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            is UpdateCheckStatus.Error -> {
                                Text(
                                    text = updateCheckStatus.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            is UpdateCheckStatus.UpdateAvailable -> {
                                val info = updateCheckStatus.info
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(16.dp)
                                    ) {
                                        Text(
                                            text = "New Update Available: v${info.versionName}",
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

                                        when (updateDownloadProgress) {
                                            is UpdateDownloadProgress.Idle -> {
                                                Button(
                                                    onClick = { onDownloadAndInstallUpdate(info) },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text("Download & Install Update")
                                                }
                                            }
                                            is UpdateDownloadProgress.Downloading -> {
                                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(
                                                        text = "Downloading update... ${updateDownloadProgress.progressPercent}%",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                    LinearProgressIndicator(
                                                        progress = { updateDownloadProgress.progressPercent / 100f },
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
                                                    if (!canRequestPackageInstalls) {
                                                        Button(
                                                            onClick = onOpenInstallPermissionSettings,
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Text("Allow Install Permission")
                                                        }
                                                    } else {
                                                        Button(
                                                            onClick = { onDownloadAndInstallUpdate(info) },
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Text("Install Package")
                                                        }
                                                    }
                                                }
                                            }
                                            is UpdateDownloadProgress.Failed -> {
                                                Text(
                                                    text = "Error: ${updateDownloadProgress.reason}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                                Button(
                                                    onClick = { onDownloadAndInstallUpdate(info) },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text("Retry Download")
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

                // Section 5: Creator Signature
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "Creator Signature",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Riddhi Raman Sarkar",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingStepperSection(
    title: String,
    valueText: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            FilledTonalButton(
                onClick = onDecrease,
                enabled = canDecrease
            ) {
                Text("−")
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = onIncrease,
                enabled = canIncrease
            ) {
                Text("+")
            }
        }
    }
}
