package com.webapp.riddhiramansarkar.com.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webapp.riddhiramansarkar.com.model.DeviceCpuArch
import com.webapp.riddhiramansarkar.com.model.DeviceMaskProfile
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.SiteKeepRunningMode

@Composable
fun WebsiteSettingsDialog(
    site: SavedSiteEntity,
    cookieFileName: String,
    onDismiss: () -> Unit,
    onExportCookies: () -> Unit,
    onImportCookies: () -> Unit,
    onDeleteCookies: () -> Unit,
    onSave: (
        adBlockEnabled: Boolean,
        javaScriptEnabled: Boolean,
        keepRunningMode: SiteKeepRunningMode,
        deviceMaskProfile: String,
        deviceCpuArch: String,
        lockSite: Boolean,
        hideSite: Boolean
    ) -> Unit
) {
    var adBlockEnabled by remember(site.id, site.adBlockEnabled) { mutableStateOf(site.adBlockEnabled) }
    var javaScriptEnabled by remember(site.id, site.javaScriptEnabled) { mutableStateOf(site.javaScriptEnabled) }
    var lockSite by remember(site.id, site.lockSite, site.hideSite) {
        mutableStateOf(site.lockSite || site.hideSite)
    }
    var hideSite by remember(site.id, site.hideSite) { mutableStateOf(site.hideSite) }
    var selectedKeepMode by remember(site.id, site.keepRunningMode, site.keepRunningInBackground) {
        mutableStateOf(site.resolvedKeepRunningMode)
    }
    var selectedProfile by remember(site.id, site.deviceMaskProfile) {
        mutableStateOf(DeviceMaskProfile.fromStorage(site.deviceMaskProfile))
    }
    var selectedCpuArch by remember(site.id, site.deviceCpuArch) {
        mutableStateOf(DeviceCpuArch.fromStorage(site.deviceCpuArch))
    }

    fun emitSave(
        nextAdBlock: Boolean = adBlockEnabled,
        nextJs: Boolean = javaScriptEnabled,
        nextKeepMode: SiteKeepRunningMode = selectedKeepMode,
        nextProfile: DeviceMaskProfile = selectedProfile,
        nextCpuArch: DeviceCpuArch = selectedCpuArch,
        nextLockSite: Boolean = lockSite,
        nextHideSite: Boolean = hideSite
    ) {
        onSave(
            nextAdBlock,
            nextJs,
            nextKeepMode,
            nextProfile.storageValue,
            nextCpuArch.storageValue,
            nextLockSite || nextHideSite,
            nextHideSite
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${site.name} Settings") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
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
                        onCheckedChange = {
                            adBlockEnabled = it
                            emitSave(nextAdBlock = it)
                        }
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
                        onCheckedChange = {
                            javaScriptEnabled = it
                            emitSave(nextJs = it)
                        }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "Security",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Lock Site")
                        if (hideSite) {
                            Text(
                                text = "Hidden sites auto-lock",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = lockSite || hideSite,
                        enabled = !hideSite,
                        onCheckedChange = {
                            emitSave(nextLockSite = it)
                        }
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Hide Site")
                        Text(
                            text = "Hide from Home grid (auto-locks)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = hideSite,
                        onCheckedChange = { enabled ->
                            emitSave(
                                nextLockSite = if (enabled) true else lockSite,
                                nextHideSite = enabled
                            )
                        }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "Background",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                SettingsOptionDropdown(
                    label = "Keep Running",
                    selectedTitle = selectedKeepMode.label,
                    selectedSubtitle = selectedKeepMode.subtitle,
                    options = SiteKeepRunningMode.entries,
                    isSelected = { it == selectedKeepMode },
                    optionTitle = { it.label },
                    optionSubtitle = { it.subtitle },
                    onSelect = { mode ->
                        selectedKeepMode = mode
                        emitSave(nextKeepMode = mode)
                    }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "Device Masking",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                SettingsOptionDropdown(
                    label = "Masking Device",
                    selectedTitle = selectedProfile.label,
                    selectedSubtitle = selectedProfile.subtitle,
                    options = DeviceMaskProfile.entries,
                    isSelected = { it == selectedProfile },
                    optionTitle = { it.label },
                    optionSubtitle = { it.subtitle },
                    onSelect = { profile ->
                        if (profile != selectedProfile) {
                            val nextArch = profile.recommendedCpuArch
                            selectedProfile = profile
                            selectedCpuArch = nextArch
                            emitSave(nextProfile = profile, nextCpuArch = nextArch)
                        }
                    }
                )

                SettingsOptionDropdown(
                    label = "CPU Architecture",
                    selectedTitle = selectedCpuArch.label,
                    selectedSubtitle = "Arch: ${selectedCpuArch.chArchitecture} (${selectedCpuArch.bitness}-bit)",
                    options = DeviceCpuArch.entries,
                    isSelected = { it == selectedCpuArch },
                    optionTitle = { it.label },
                    optionSubtitle = { "${it.chArchitecture} • ${it.bitness}-bit" },
                    onSelect = { arch ->
                        selectedCpuArch = arch
                        emitSave(nextCpuArch = arch)
                    }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "Site Data (Cookies & Storage)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = onExportCookies,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Export All JSON",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onImportCookies,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Import All JSON",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onDeleteCookies,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Delete All Site Data",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Exports, imports, or deletes Cookies, localStorage & sessionStorage ($cookieFileName)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}
