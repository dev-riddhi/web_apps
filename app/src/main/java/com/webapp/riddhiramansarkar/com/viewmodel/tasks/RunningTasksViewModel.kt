package com.webapp.riddhiramansarkar.com.viewmodel.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.webapp.riddhiramansarkar.com.model.WebTaskRegistry
import com.webapp.riddhiramansarkar.com.webview.BackgroundWebViewPool
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RunningTasksViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(
        RunningTasksUiState(tasks = WebTaskRegistry.tasks.value)
    )
    val uiState: StateFlow<RunningTasksUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            WebTaskRegistry.tasks.collect { tasks ->
                _uiState.update { it.copy(tasks = tasks) }
            }
        }
    }

    fun closeTask(siteId: String) {
        WebTaskRegistry.remove(siteId)
        BackgroundWebViewPool.destroy(siteId)
    }

    fun closeAllTasks() {
        WebTaskRegistry.clear()
        BackgroundWebViewPool.destroyAll()
    }
}
