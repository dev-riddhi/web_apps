package com.webapp.riddhiramansarkar.com.ui.view

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.webapp.riddhiramansarkar.com.model.DeviceCpuArch
import com.webapp.riddhiramansarkar.com.model.DeviceMaskProfile
import com.webapp.riddhiramansarkar.com.model.SiteKeepRunningMode
import com.webapp.riddhiramansarkar.com.ui.components.PageTopBar
import com.webapp.riddhiramansarkar.com.ui.components.SettingsOptionDropdown
import com.webapp.riddhiramansarkar.com.viewmodel.addsite.AddWebsiteViewModel
import com.webapp.riddhiramansarkar.com.viewmodel.common.BiometricAuthViewModel
import com.webapp.riddhiramansarkar.com.viewmodel.common.SecurityViewModel
import com.webapp.riddhiramansarkar.com.viewmodel.common.UrlFilterResult

@Composable
fun AddWebsiteScreen(
    viewModel: AddWebsiteViewModel,
    biometricAuthViewModel: BiometricAuthViewModel,
    securityViewModel: SecurityViewModel,
    onBackToHome: () -> Unit
) {
    BackHandler(onBack = onBackToHome)
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val uiState by viewModel.uiState.collectAsState()

    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var urlError by remember { mutableStateOf<String?>(null) }

    var adBlockEnabled by remember { mutableStateOf(true) }
    var javaScriptEnabled by remember { mutableStateOf(true) }
    var lockSite by remember { mutableStateOf(false) }
    var hideSite by remember { mutableStateOf(false) }
    var keepRunningMode by remember { mutableStateOf(SiteKeepRunningMode.DEFAULT) }
    var deviceProfile by remember { mutableStateOf(DeviceMaskProfile.DEFAULT) }
    var deviceCpuArch by remember { mutableStateOf(DeviceCpuArch.DEFAULT) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageTopBar(title = "Add Website")

            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Add a website launcher icon to your home grid.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name (optional)") },
                    placeholder = { Text("e.g. YouTube") },
                    singleLine = true,
                    enabled = !uiState.isSaving,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        urlError = null
                    },
                    label = { Text("Website URL") },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    enabled = !uiState.isSaving,
                    isError = urlError != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )

                if (urlError != null) {
                    Text(
                        text = urlError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = "Ad Blocking", modifier = Modifier.weight(1f))
                    Switch(
                        checked = adBlockEnabled,
                        enabled = !uiState.isSaving,
                        onCheckedChange = { adBlockEnabled = it }
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = "JavaScript", modifier = Modifier.weight(1f))
                    Switch(
                        checked = javaScriptEnabled,
                        enabled = !uiState.isSaving,
                        onCheckedChange = { javaScriptEnabled = it }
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
                        enabled = !uiState.isSaving && !hideSite,
                        onCheckedChange = { lockSite = it }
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
                        enabled = !uiState.isSaving,
                        onCheckedChange = { enabled ->
                            hideSite = enabled
                            if (enabled) {
                                lockSite = true
                            }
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
                    selectedTitle = keepRunningMode.label,
                    selectedSubtitle = keepRunningMode.subtitle,
                    options = SiteKeepRunningMode.entries,
                    isSelected = { it == keepRunningMode },
                    optionTitle = { it.label },
                    optionSubtitle = { it.subtitle },
                    onSelect = { keepRunningMode = it }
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
                    selectedTitle = deviceProfile.label,
                    selectedSubtitle = deviceProfile.subtitle,
                    options = DeviceMaskProfile.entries,
                    isSelected = { it == deviceProfile },
                    optionTitle = { it.label },
                    optionSubtitle = { it.subtitle },
                    onSelect = { profile ->
                        if (profile != deviceProfile) {
                            deviceProfile = profile
                            deviceCpuArch = profile.recommendedCpuArch
                        }
                    }
                )

                SettingsOptionDropdown(
                    label = "CPU Architecture",
                    selectedTitle = deviceCpuArch.label,
                    selectedSubtitle = "Arch: ${deviceCpuArch.chArchitecture} (${deviceCpuArch.bitness}-bit)",
                    options = DeviceCpuArch.entries,
                    isSelected = { it == deviceCpuArch },
                    optionTitle = { it.label },
                    optionSubtitle = { "${it.chArchitecture} • ${it.bitness}-bit" },
                    onSelect = { deviceCpuArch = it }
                )

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = {
                        when (val filter = securityViewModel.checkUrlAllowed(url)) {
                            is UrlFilterResult.Blocked -> {
                                urlError = filter.reason
                                return@Button
                            }
                            UrlFilterResult.Allowed -> Unit
                        }
                        val performSave = {
                            viewModel.saveNewSite(
                                name = name,
                                url = url,
                                adBlockEnabled = adBlockEnabled,
                                javaScriptEnabled = javaScriptEnabled,
                                keepRunningMode = keepRunningMode,
                                deviceMaskProfile = deviceProfile.storageValue,
                                deviceCpuArch = deviceCpuArch.storageValue,
                                lockSite = lockSite || hideSite,
                                hideSite = hideSite,
                                onSaved = onBackToHome
                            )
                        }
                        if (lockSite || hideSite) {
                            biometricAuthViewModel.authenticate(
                                activity = activity,
                                title = "Secure New Site",
                                subtitle = "Authenticate to lock or hide this website",
                                onSuccess = performSave,
                                onError = { msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            )
                        } else {
                            performSave()
                        }
                    },
                    enabled = !uiState.isSaving && url.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (uiState.isSaving) "Saving Website..." else "Add Website")
                }
            }
        }
    }
}
