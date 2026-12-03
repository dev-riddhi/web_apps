package com.webapp.riddhiramansarkar.com.model

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class AppUpdateManager(private val context: Context) {

    companion object {
        const val GITHUB_RELEASES_API = "https://api.github.com/repos/dev-riddhi/web_apps/releases/latest"
    }

    suspend fun checkForUpdates(currentVersionCode: Int): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(GITHUB_RELEASES_API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "WebApps-Android/${context.packageName}")
                setRequestProperty("Accept", "application/vnd.github.v3+json")
            }
            try {
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("GitHub API returned HTTP ${connection.responseCode}")
                }
                val jsonText = connection.inputStream.bufferedReader().use { it.readText() }
                val releaseObj = JSONObject(jsonText)
                val tagName = releaseObj.optString("tag_name", "").removePrefix("v")
                val releaseNotes = releaseObj.optString("body", "No release notes provided.")
                val assets = releaseObj.optJSONArray("assets") ?: throw IllegalStateException("No assets in release")

                var metadataAssetUrl: String? = null
                var apkAssetUrl: String? = null

                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    val downloadUrl = asset.optString("browser_download_url", "")
                    if (name.equals("update.json", ignoreCase = true)) {
                        metadataAssetUrl = downloadUrl
                    } else if (name.endsWith(".apk", ignoreCase = true)) {
                        apkAssetUrl = downloadUrl
                    }
                }

                val updateInfo = if (!metadataAssetUrl.isNullOrBlank()) {
                    fetchUpdateJson(metadataAssetUrl)
                } else if (!apkAssetUrl.isNullOrBlank()) {
                    val parsedCode = parseVersionCodeFromTag(tagName)
                    AppUpdateInfo(
                        applicationId = context.packageName,
                        versionCode = parsedCode,
                        versionName = tagName,
                        sha256 = "",
                        downloadUrl = apkAssetUrl,
                        releaseNotes = releaseNotes
                    )
                } else {
                    null
                }

                if (updateInfo != null && updateInfo.versionCode > currentVersionCode) {
                    updateInfo
                } else {
                    null
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun fetchUpdateJson(metadataUrl: String): AppUpdateInfo {
        val connection = (URL(metadataUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "WebApps-Android/${context.packageName}")
        }
        try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("Failed to fetch update.json: HTTP ${connection.responseCode}")
            }
            val text = connection.inputStream.bufferedReader().use { it.readText() }
                .trimStart('\uFEFF', ' ', '\n', '\r', '\t')
            val json = JSONObject(text)
            return AppUpdateInfo(
                applicationId = json.optString("applicationId", context.packageName),
                versionCode = json.optInt("versionCode", 0),
                versionName = json.optString("versionName", ""),
                sha256 = json.optString("sha256", "").trim().lowercase(),
                downloadUrl = json.optString("downloadUrl", ""),
                releaseNotes = json.optString("releaseNotes", "")
            )
        } finally {
            connection.disconnect()
        }
    }

    suspend fun downloadAndVerifyApk(
        updateInfo: AppUpdateInfo,
        onProgress: (UpdateDownloadProgress) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val targetFile = File(updatesDir, "app-release-${updateInfo.versionCode}.apk")

            onProgress(UpdateDownloadProgress.Downloading(0))

            val connection = (URL(updateInfo.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 15000
                setRequestProperty("User-Agent", "WebApps-Android/${context.packageName}")
                instanceFollowRedirects = true
            }

            try {
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("Download failed with HTTP ${connection.responseCode}")
                }
                val totalBytes = connection.contentLengthLong.coerceAtLeast(1L)
                var downloadedBytes = 0L

                connection.inputStream.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            val percent = ((downloadedBytes * 100) / totalBytes).toInt().coerceIn(0, 100)
                            onProgress(UpdateDownloadProgress.Downloading(percent))
                        }
                    }
                }

                if (updateInfo.sha256.isNotBlank()) {
                    onProgress(UpdateDownloadProgress.VerifyingChecksum)
                    val calculatedSha256 = computeSha256(targetFile)
                    if (!calculatedSha256.equals(updateInfo.sha256, ignoreCase = true)) {
                        targetFile.delete()
                        throw IllegalStateException(
                            "SHA-256 Verification Failed!\nExpected: ${updateInfo.sha256}\nCalculated: $calculatedSha256"
                        )
                    }
                }

                onProgress(UpdateDownloadProgress.ReadyToInstall(targetFile, updateInfo))
                targetFile
            } catch (t: Throwable) {
                targetFile.delete()
                throw t
            } finally {
                connection.disconnect()
            }
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun promptInstallApk(apkFile: File) {
        if (!apkFile.exists()) return
        runCatching {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun parseVersionCodeFromTag(tagName: String): Int {
        val digits = tagName.filter { it.isDigit() }
        return digits.toIntOrNull() ?: 1
    }
}
