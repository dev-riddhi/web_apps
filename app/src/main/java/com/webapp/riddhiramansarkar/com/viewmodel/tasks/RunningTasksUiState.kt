package com.webapp.riddhiramansarkar.com.viewmodel.tasks

import com.webapp.riddhiramansarkar.com.model.WebTaskNode

data class RunningTasksUiState(
    val tasks: List<WebTaskNode> = emptyList()
)
