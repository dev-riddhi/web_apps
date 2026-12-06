package com.webapp.riddhiramansarkar.com.model

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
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
        const val GITHUB_RELEASES_LIST_API = "https://api.github.com/repos/dev-riddhi/web_apps/releases?per_page=20"
    }

    suspend fun fetchAllReleases(): Result<List<AppUpdateInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(GITHUB_RELEASES_LIST_API).openConnection() as HttpURLConnection).apply {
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
                val releasesArray = org.json.JSONArray(jsonText)
                val parsed = mutableListOf<AppUpdateInfo>()
                for (i in 0 until releasesArray.length()) {
                    val obj = releasesArray.optJSONObject(i) ?: continue
                    if (obj.optBoolean("draft", false)) continue
                    parseReleaseObject(obj)?.let { parsed.add(it) }
                }
                parsed.sortedByDescending { it.versionCode }
            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun checkForUpdates(currentVersionCode: Double): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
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
                val updateInfo = parseReleaseObject(JSONObject(jsonText))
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

    private fun parseReleaseObject(releaseObj: JSONObject): AppUpdateInfo? {
        val tagName = releaseObj.optString("tag_name", "").removePrefix("v")
        val releaseNotes = releaseObj.optString("body", "No release notes provided.")
        val assets = releaseObj.optJSONArray("assets") ?: return null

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

        return if (!metadataAssetUrl.isNullOrBlank()) {
            runCatching { fetchUpdateJson(metadataAssetUrl) }.getOrNull()
                ?: apkAssetUrl?.let {
                    AppUpdateInfo(
                        applicationId = context.packageName,
                        versionCode = parseVersionCodeFromTag(tagName),
                        versionName = tagName,
                        sha256 = "",
                        downloadUrl = it,
                        releaseNotes = releaseNotes
                    )
                }
        } else if (!apkAssetUrl.isNullOrBlank()) {
            AppUpdateInfo(
                applicationId = context.packageName,
                versionCode = parseVersionCodeFromTag(tagName),
                versionName = tagName,
                sha256 = "",
                downloadUrl = apkAssetUrl,
                releaseNotes = releaseNotes
            )
        } else {
            null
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
            val pkgName = json.optString("packageName", "").ifBlank {
                json.optString("applicationId", context.packageName)
            }
            val parsedCode = json.optDouble("versionCode", Double.NaN)
                .takeIf { !it.isNaN() }
                ?: json.optString("versionName", "1.0").toDoubleOrNull()
                ?: 1.0
            val parsedName = json.optString("versionName", "").ifBlank { parsedCode.toString() }
            return AppUpdateInfo(
                applicationId = pkgName,
                versionCode = parsedCode,
                versionName = parsedName,
                sha256 = json.optString("sha256", "").trim().lowercase(),
                iconUrl = json.optString("iconUrl", ""),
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

    fun saveApkToDownloads(apkFile: File, versionName: String): String {
        val fileName = "WebApps-v$versionName.apk"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Unable to create file in Downloads")
            try {
                resolver.openOutputStream(uri)?.use { output ->
                    apkFile.inputStream().use { input ->
                        input.copyTo(output)
                    }
                } ?: throw IllegalStateException("Unable to write APK to Downloads")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return "Downloads/$fileName"
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                .apply { mkdirs() }
            val destFile = File(downloadsDir, fileName)
            apkFile.copyTo(destFile, overwrite = true)
            return "Downloads/$fileName"
        }
    }

    fun promptUninstallSelf() {
        runCatching {
            val intent = Intent(Intent.ACTION_DELETE).apply {
                data = Uri.parse("package:${context.packageName}")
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

    private fun parseVersionCodeFromTag(tagName: String): Double {
        return tagName.trim().toDoubleOrNull() ?: 1.0
    }
}
