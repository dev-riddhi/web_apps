package com.webapp.riddhiramansarkar.com.model

import android.os.Debug
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shared in-memory app process RAM monitor backed by `Debug.getMemoryInfo`.
 */
object AppRamMonitor {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val reusableMemInfo = Debug.MemoryInfo()
    private val _ramUsageMb = MutableStateFlow(readAppRamUsageMb())
    val ramUsageMb: StateFlow<Int> = _ramUsageMb.asStateFlow()

    private var pollingJob: Job? = null

    fun setForegroundActive(isForeground: Boolean) {
        if (isForeground) {
            if (pollingJob?.isActive == true) return
            pollingJob = scope.launch {
                while (isActive) {
                    val ram = withContext(Dispatchers.Default) { readAppRamUsageMb() }
                    if (_ramUsageMb.value != ram) {
                        _ramUsageMb.value = ram
                    }
                    delay(4000L)
                }
            }
        } else {
            pollingJob?.cancel()
            pollingJob = null
        }
    }

    @Synchronized
    private fun readAppRamUsageMb(): Int {
        Debug.getMemoryInfo(reusableMemInfo)
        return (reusableMemInfo.totalPss / 1024f).toInt().coerceAtLeast(1)
    }
}
