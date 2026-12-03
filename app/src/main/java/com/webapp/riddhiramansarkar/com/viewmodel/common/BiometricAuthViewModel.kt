package com.webapp.riddhiramansarkar.com.viewmodel.common

import android.app.Application
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.BiometricAuthHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BiometricAuthUiState(
    val unlockWithFingerprint: Boolean = false,
    val unlockWithFace: Boolean = false,
    val isFingerprintRegistered: Boolean = false,
    val isFaceRegistered: Boolean = false
)

class BiometricAuthViewModel(application: Application) : AndroidViewModel(application) {

    private val appSettingsStore = AppSettingsStore(application)
    private val unlockedTaskSiteIds = LinkedHashSet<String>()

    private val initialAvailability = BiometricAuthHelper.checkAvailability(application)
    private val _uiState = MutableStateFlow(
        BiometricAuthUiState(
            unlockWithFingerprint = appSettingsStore.getUnlockWithFingerprint(),
            unlockWithFace = appSettingsStore.getUnlockWithFace(),
            isFingerprintRegistered = initialAvailability.isFingerprintRegistered,
            isFaceRegistered = initialAvailability.isFaceRegistered
        )
    )
    val uiState: StateFlow<BiometricAuthUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            appSettingsStore.observeChanges().collect {
                _uiState.update {
                    it.copy(
                        unlockWithFingerprint = appSettingsStore.getUnlockWithFingerprint(),
                        unlockWithFace = appSettingsStore.getUnlockWithFace()
                    )
                }
            }
        }
    }

    fun refreshAvailability() {
        val availability = BiometricAuthHelper.checkAvailability(getApplication())
        _uiState.update {
            it.copy(
                isFingerprintRegistered = availability.isFingerprintRegistered,
                isFaceRegistered = availability.isFaceRegistered
            )
        }
    }

    fun setUnlockWithFingerprint(enabled: Boolean) {
        val saved = appSettingsStore.setUnlockWithFingerprint(enabled)
        _uiState.update { it.copy(unlockWithFingerprint = saved) }
    }

    fun setUnlockWithFace(enabled: Boolean) {
        val saved = appSettingsStore.setUnlockWithFace(enabled)
        _uiState.update { it.copy(unlockWithFace = saved) }
    }

    fun authenticate(
        activity: FragmentActivity?,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit = {}
    ) {
        if (activity == null) {
            onSuccess()
            return
        }
        val state = _uiState.value
        val allowBiometric = state.unlockWithFingerprint || state.unlockWithFace
        BiometricAuthHelper.authenticate(
            activity = activity,
            title = title,
            subtitle = subtitle,
            allowBiometric = allowBiometric,
            onSuccess = onSuccess,
            onError = onError
        )
    }

    @Synchronized
    fun isTaskUnlocked(siteId: String): Boolean = siteId in unlockedTaskSiteIds

    @Synchronized
    fun markTaskUnlocked(siteId: String) {
        unlockedTaskSiteIds.add(siteId)
    }

    @Synchronized
    fun invalidateTaskAuth(siteId: String) {
        unlockedTaskSiteIds.remove(siteId)
    }

    @Synchronized
    fun invalidateAllTaskAuth() {
        unlockedTaskSiteIds.clear()
    }
}
