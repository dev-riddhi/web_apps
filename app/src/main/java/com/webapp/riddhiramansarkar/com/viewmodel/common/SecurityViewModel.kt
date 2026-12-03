package com.webapp.riddhiramansarkar.com.viewmodel.common

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.SavedSiteRepository
import com.webapp.riddhiramansarkar.com.model.UrlRestrictionMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UrlFilterResult {
    data object Allowed : UrlFilterResult
    data class Blocked(val reason: String) : UrlFilterResult
}

data class SecurityUiState(
    val urlRestrictionMode: UrlRestrictionMode = UrlRestrictionMode.DEFAULT
)

class SecurityViewModel(application: Application) : AndroidViewModel(application) {

    private val appSettingsStore = AppSettingsStore(application)
    private val repository = SavedSiteRepository(application)

    private val _uiState = MutableStateFlow(
        SecurityUiState(urlRestrictionMode = appSettingsStore.getUrlRestrictionMode())
    )
    val uiState: StateFlow<SecurityUiState> = _uiState.asStateFlow()

    @Volatile
    private var savedSites: List<SavedSiteEntity> = emptyList()

    init {
        viewModelScope.launch {
            repository.observeSites().collect { sites ->
                savedSites = sites
            }
        }
        viewModelScope.launch {
            appSettingsStore.observeChanges().collect {
                _uiState.update {
                    it.copy(urlRestrictionMode = appSettingsStore.getUrlRestrictionMode())
                }
            }
        }
    }

    fun setUrlRestrictionMode(mode: UrlRestrictionMode) {
        val saved = appSettingsStore.setUrlRestrictionMode(mode)
        _uiState.update { it.copy(urlRestrictionMode = saved) }
    }

    fun checkUrlAllowed(candidateUrl: String): UrlFilterResult {
        val mode = _uiState.value.urlRestrictionMode
        if (mode == UrlRestrictionMode.OFF) return UrlFilterResult.Allowed

        val candidateDomain = extractCanonicalDomain(candidateUrl)
        if (candidateDomain.isEmpty()) return UrlFilterResult.Allowed

        val restrictedSites = when (mode) {
            UrlRestrictionMode.OFF -> emptyList()
            UrlRestrictionMode.LOCKED_SITES -> savedSites.filter { it.lockSite || it.hideSite }
            UrlRestrictionMode.HIDDEN_SITES -> savedSites.filter { it.hideSite }
            UrlRestrictionMode.ALL_SITES -> savedSites
        }

        val matchingSite = restrictedSites.firstOrNull { existing ->
            val existingDomain = extractCanonicalDomain(existing.url)
            existingDomain.isNotEmpty() && existingDomain.equals(candidateDomain, ignoreCase = true)
        }

        return if (matchingSite != null) {
            UrlFilterResult.Blocked(
                "Adding another URL for ${matchingSite.name} ($candidateDomain) is blocked by ${mode.label}."
            )
        } else {
            UrlFilterResult.Allowed
        }
    }

    companion object {
        private val SCHEME_AND_SUBDOMAIN_REGEX =
            Regex("""^(?:https?://)?(?:(?:www|m|mobile|app)\.)*""", RegexOption.IGNORE_CASE)
        private val HOST_EXTRACT_REGEX = Regex("""^([^/:?#]+)""")
        private val BASE_DOMAIN_REGEX =
            Regex("""([a-z0-9-]+\.[a-z]{2,})$""", RegexOption.IGNORE_CASE)

        internal fun extractCanonicalDomain(rawUrl: String): String {
            val trimmed = rawUrl.trim().lowercase()
            if (trimmed.isEmpty()) return ""
            val withoutPrefix = SCHEME_AND_SUBDOMAIN_REGEX.replaceFirst(trimmed, "")
            val host = HOST_EXTRACT_REGEX.find(withoutPrefix)?.groupValues?.get(1).orEmpty()
            if (host.isEmpty()) return ""
            return BASE_DOMAIN_REGEX.find(host)?.groupValues?.get(1) ?: host
        }
    }
}
