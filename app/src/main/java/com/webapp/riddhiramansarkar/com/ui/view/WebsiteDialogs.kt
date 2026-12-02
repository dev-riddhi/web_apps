package com.webapp.riddhiramansarkar.com.ui.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.AppUpdateInfo
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.UpdateCheckStatus
import com.webapp.riddhiramansarkar.com.model.UpdateDownloadProgress

@Composable
fun WebsiteEditorDialog(
    title: String,
    initialName: String,
    initialUrl: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, url: String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name (optional)") },
                    singleLine = true,
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Website URL") },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    enabled = !isSaving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, url) },
                enabled = !isSaving && url.isNotBlank()
            ) {
                Text(if (isSaving) "Saving..." else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun WebsiteSettingsDialog(
    site: SavedSiteEntity,
    onDismiss: () -> Unit,
    onSave: (adBlockEnabled: Boolean, javaScriptEnabled: Boolean, keepRunningInBackground: Boolean) -> Unit
) {
    var adBlockEnabled by remember(site.id) { mutableStateOf(site.adBlockEnabled) }
    var javaScriptEnabled by remember(site.id) { mutableStateOf(site.javaScriptEnabled) }
    var keepRunningInBackground by remember(site.id) { mutableStateOf(site.keepRunningInBackground) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${site.name} Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = site.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Ad Blocking",
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = adBlockEnabled,
                        onCheckedChange = { adBlockEnabled = it }
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "JavaScript",
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = javaScriptEnabled,
                        onCheckedChange = { javaScriptEnabled = it }
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Keep running in background")
                        Text(
                            text = "Keep page alive when minimized or returning home",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = keepRunningInBackground,
                        onCheckedChange = { keepRunningInBackground = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(adBlockEnabled, javaScriptEnabled, keepRunningInBackground) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun AppSettingsDialog(
    hasNotificationPermission: Boolean,
    cameraPaddingExtraDp: Int,
    gridColumns: Int,
    gridRows: Int,
    siteIconSizeDp: Int,
    themeMode: AppThemeMode,
    currentVersionName: String,
    currentVersionCode: Int,
    updateCheckStatus: UpdateCheckStatus,
    updateDownloadProgress: UpdateDownloadProgress,
    onCheckForUpdates: () -> Unit,
    onDownloadAndInstallUpdate: (AppUpdateInfo) -> Unit,
    canRequestPackageInstalls: Boolean,
    onOpenInstallPermissionSettings: () -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onIncreaseGridColumns: () -> Unit,
    onDecreaseGridColumns: () -> Unit,
    onIncreaseGridRows: () -> Unit,
    onDecreaseGridRows: () -> Unit,
    onIncreaseSiteIconSize: () -> Unit,
    onDecreaseSiteIconSize: () -> Unit,
    onIncreaseCameraPadding: () -> Unit,
    onDecreaseCameraPadding: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    val themeModes = AppThemeMode.entries
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "App & WebView Theme",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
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

                SettingStepperSection(
                    title = "Grid Columns",
                    valueText = "$gridColumns cols",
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

                SettingStepperSection(
                    title = "Camera Padding Size",
                    valueText = "+$cameraPaddingExtraDp dp",
                    canDecrease = cameraPaddingExtraDp > AppSettingsStore.MIN_CAMERA_PADDING_EXTRA_DP,
                    canIncrease = cameraPaddingExtraDp < AppSettingsStore.MAX_CAMERA_PADDING_EXTRA_DP,
                    onDecrease = onDecreaseCameraPadding,
                    onIncrease = onIncreaseCameraPadding
                )

                Text(
                    text = if (hasNotificationPermission) {
                        "Media playback notifications are enabled."
                    } else {
                        "Grant notification permission to show background media playback controls."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!hasNotificationPermission) {
                    Button(onClick = onRequestNotificationPermission) {
                        Text("Allow Notifications")
                    }
                }

                HorizontalDivider()

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "App Updates",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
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
                                text = "v$currentVersionName ($currentVersionCode)",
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
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Text(
                                        text = "New Version Available: v${info.versionName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = info.releaseNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 3,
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
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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

                HorizontalDivider()

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "Creator Signature",
                            style = MaterialTheme.typography.labelSmall,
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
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
