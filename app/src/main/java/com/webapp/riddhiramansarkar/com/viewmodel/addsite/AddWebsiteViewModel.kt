package com.webapp.riddhiramansarkar.com.viewmodel.addsite

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webapp.riddhiramansarkar.com.model.DeviceCpuArch
import com.webapp.riddhiramansarkar.com.model.DeviceMaskProfile
import com.webapp.riddhiramansarkar.com.model.SavedSiteRepository
import com.webapp.riddhiramansarkar.com.model.SiteKeepRunningMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AddWebsiteViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SavedSiteRepository(application)
    private val _uiState = MutableStateFlow(AddWebsiteUiState())
    val uiState: StateFlow<AddWebsiteUiState> = _uiState.asStateFlow()

    fun saveNewSite(
        name: String,
        url: String,
        adBlockEnabled: Boolean = true,
        javaScriptEnabled: Boolean = true,
        keepRunningMode: SiteKeepRunningMode = SiteKeepRunningMode.DEFAULT,
        deviceMaskProfile: String = DeviceMaskProfile.DEFAULT.storageValue,
        deviceCpuArch: String = DeviceCpuArch.DEFAULT.storageValue,
        lockSite: Boolean = false,
        hideSite: Boolean = false,
        onSaved: () -> Unit
    ) {
        if (_uiState.value.isSaving || url.isBlank()) return
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                repository.addSite(
                    nameInput = name,
                    urlInput = url,
                    adBlockEnabled = adBlockEnabled,
                    javaScriptEnabled = javaScriptEnabled,
                    keepRunningMode = keepRunningMode,
                    deviceMaskProfile = deviceMaskProfile,
                    deviceCpuArch = deviceCpuArch,
                    lockSite = lockSite || hideSite,
                    hideSite = hideSite
                )
                onSaved()
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }
}
