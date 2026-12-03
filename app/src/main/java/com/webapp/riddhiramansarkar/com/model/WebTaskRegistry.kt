package com.webapp.riddhiramansarkar.com.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared observable in-memory registry wrapping [WebTaskLinkedList] so separate
 * screen ViewModels (Home, Tasks, WebView) stay synchronized without sharing a ViewModel.
 */
object WebTaskRegistry {
    private val linkedList = WebTaskLinkedList()
    private val _tasks = MutableStateFlow<List<WebTaskNode>>(emptyList())
    val tasks: StateFlow<List<WebTaskNode>> = _tasks.asStateFlow()

    @Synchronized
    fun addOrUpdate(
        siteId: String,
        siteName: String,
        url: String,
        iconBytes: ByteArray?,
        keepRunningMode: SiteKeepRunningMode,
        lockSite: Boolean = false,
        hideSite: Boolean = false
    ) {
        linkedList.addOrUpdate(
            siteId = siteId,
            siteName = siteName,
            url = url,
            iconBytes = iconBytes,
            keepRunningMode = keepRunningMode,
            lockSite = lockSite,
            hideSite = hideSite
        )
        _tasks.value = linkedList.toList()
    }

    @Synchronized
    fun updateKeepRunningMode(siteId: String, mode: SiteKeepRunningMode) {
        val node = linkedList.find(siteId) ?: return
        node.keepRunningMode = mode
        _tasks.value = linkedList.toList()
    }

    @Synchronized
    fun updateSecurity(siteId: String, lockSite: Boolean, hideSite: Boolean) {
        val node = linkedList.find(siteId) ?: return
        node.lockSite = lockSite
        node.hideSite = hideSite
        _tasks.value = linkedList.toList()
    }

    @Synchronized
    fun remove(siteId: String) {
        if (linkedList.remove(siteId) != null) {
            _tasks.value = linkedList.toList()
        }
    }

    @Synchronized
    fun clear() {
        linkedList.clear()
        _tasks.value = emptyList()
    }
}
