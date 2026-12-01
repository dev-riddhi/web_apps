package com.webapp.riddhiramansarkar.com.ui.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity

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
    onIncreaseCameraPadding: () -> Unit,
    onDecreaseCameraPadding: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Camera Padding Size",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalButton(
                            onClick = onDecreaseCameraPadding,
                            enabled = cameraPaddingExtraDp > AppSettingsStore.MIN_CAMERA_PADDING_EXTRA_DP
                        ) {
                            Text("−")
                        }
                        Text(
                            text = "+$cameraPaddingExtraDp dp",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = onIncreaseCameraPadding,
                            enabled = cameraPaddingExtraDp < AppSettingsStore.MAX_CAMERA_PADDING_EXTRA_DP
                        ) {
                            Text("+")
                        }
                    }
                }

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
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
