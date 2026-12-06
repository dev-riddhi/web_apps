package com.webapp.riddhiramansarkar.com.model

import androidx.annotation.Keep
import java.io.File

@Keep
data class AppUpdateInfo(
    val applicationId: String,
    val versionCode: Double,
    val versionName: String,
    val sha256: String,
    val iconUrl: String = "",
    val downloadUrl: String,
    val releaseNotes: String
)

sealed interface UpdateCheckStatus {
    object Idle : UpdateCheckStatus
    object Checking : UpdateCheckStatus
    object UpToDate : UpdateCheckStatus
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckStatus
    data class ReleasesLoaded(
        val releases: List<AppUpdateInfo>,
        val selectedIndex: Int = 0
    ) : UpdateCheckStatus {
        val selectedRelease: AppUpdateInfo?
            get() = releases.getOrNull(selectedIndex)
    }
    data class Error(val message: String) : UpdateCheckStatus
}

sealed interface UpdateDownloadProgress {
    object Idle : UpdateDownloadProgress
    data class Downloading(val progressPercent: Int) : UpdateDownloadProgress
    object VerifyingChecksum : UpdateDownloadProgress
    data class ReadyToInstall(val apkFile: File, val info: AppUpdateInfo) : UpdateDownloadProgress
    data class ReadyToDowngrade(val savedLocation: String, val info: AppUpdateInfo) : UpdateDownloadProgress
    data class Failed(val reason: String) : UpdateDownloadProgress
}
