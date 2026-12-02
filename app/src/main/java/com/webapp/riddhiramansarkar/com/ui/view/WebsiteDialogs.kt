package com.webapp.riddhiramansarkar.com.ui.view

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.webapp.riddhiramansarkar.com.model.DeviceCpuArch
import com.webapp.riddhiramansarkar.com.model.DeviceMaskProfile
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.SiteCookieExporter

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
    onExportCookies: () -> Unit,
    onImportCookies: () -> Unit,
    onSave: (
        adBlockEnabled: Boolean,
        javaScriptEnabled: Boolean,
        keepRunningInBackground: Boolean,
        deviceMaskProfile: String,
        deviceCpuArch: String
    ) -> Unit
) {
    var adBlockEnabled by remember(site.id) { mutableStateOf(site.adBlockEnabled) }
    var javaScriptEnabled by remember(site.id) { mutableStateOf(site.javaScriptEnabled) }
    var keepRunningInBackground by remember(site.id) { mutableStateOf(site.keepRunningInBackground) }
    var selectedProfile by remember(site.id) {
        mutableStateOf(DeviceMaskProfile.fromStorage(site.deviceMaskProfile))
    }
    var selectedCpuArch by remember(site.id) {
        mutableStateOf(DeviceCpuArch.fromStorage(site.deviceCpuArch))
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
                        Text(text = "Keep running on app exit or locking phone")
                        Text(
                            text = "Keep site active in background service when app is closed or screen is locked",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = keepRunningInBackground,
                        onCheckedChange = { keepRunningInBackground = it }
                    )
                }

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
                            selectedProfile = profile
                            selectedCpuArch = profile.recommendedCpuArch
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
                    }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "Cookies & Data",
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
                                text = "Export JSON",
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
                                text = "Import JSON",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = "Extracts or imports all & HttpOnly cookies (${SiteCookieExporter.buildExportFileName(site.url)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        adBlockEnabled,
                        javaScriptEnabled,
                        keepRunningInBackground,
                        selectedProfile.storageValue,
                        selectedCpuArch.storageValue
                    )
                }
            ) {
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
private fun <T> SettingsOptionDropdown(
    label: String,
    selectedTitle: String,
    selectedSubtitle: String,
    options: List<T>,
    isSelected: (T) -> Boolean,
    optionTitle: (T) -> String,
    optionSubtitle: (T) -> String,
    onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            onClick = { expanded = true },
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = selectedTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = selectedSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (expanded) "▴" else "▾",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            for (option in options) {
                val active = isSelected(option)
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = optionTitle(option),
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = optionSubtitle(option),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    }
                )
            }
        }
    }
}
