package com.webapp.riddhiramansarkar.com.model

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

object SiteIconMemoryCache {
    private data class CachedEntry(
        val byteSize: Int,
        val contentHash: Int,
        val bitmap: ImageBitmap
    )

    private val entries = ConcurrentHashMap<String, CachedEntry>()

    fun getOrDecode(siteId: String, iconPng: ByteArray?): ImageBitmap? {
        if (iconPng == null || iconPng.isEmpty()) {
            entries.remove(siteId)
            return null
        }
        val hash = iconPng.contentHashCode()
        val existing = entries[siteId]
        if (existing != null && existing.byteSize == iconPng.size && existing.contentHash == hash) {
            return existing.bitmap
        }
        val decoded = BitmapFactory.decodeByteArray(iconPng, 0, iconPng.size)?.asImageBitmap()
            ?: return null
        entries[siteId] = CachedEntry(
            byteSize = iconPng.size,
            contentHash = hash,
            bitmap = decoded
        )
        return decoded
    }

    fun invalidate(siteId: String) {
        entries.remove(siteId)
    }

    fun clear() {
        entries.clear()
    }
}

object SiteIconFetcher {
    private const val TIMEOUT_MS = 4000
    private const val MAX_ICON_BYTES = 512 * 1024
    private const val TARGET_SIZE_PX = 128

    fun fetchIconPng(siteUrl: String): ByteArray? {
        val host = extractHost(siteUrl) ?: return null
        val candidates = listOf(
            "https://$host/apple-touch-icon.png",
            "https://www.google.com/s2/favicons?domain=$host&sz=128",
            "https://icons.duckduckgo.com/ip3/$host.ico",
            "https://$host/favicon.ico"
        )
        for (candidate in candidates) {
            val raw = downloadBytes(candidate) ?: continue
            val png = decodeAndNormalizeToPng(raw)
            if (png != null) return png
        }
        return null
    }

    fun bitmapToPngBytes(bitmap: Bitmap): ByteArray? {
        if (bitmap.width <= 0 || bitmap.height <= 0) return null
        val scaled = if (bitmap.width > TARGET_SIZE_PX || bitmap.height > TARGET_SIZE_PX) {
            bitmap.scale(TARGET_SIZE_PX, TARGET_SIZE_PX)
        } else {
            bitmap
        }
        return ByteArrayOutputStream().use { out ->
            val ok = scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
            if (scaled !== bitmap) scaled.recycle()
            if (ok) out.toByteArray() else null
        }
    }

    private fun extractHost(siteUrl: String): String? = runCatching {
        URI(siteUrl).host?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun downloadBytes(iconUrl: String): ByteArray? = runCatching {
        val connection = (URL(iconUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0")
        }
        try {
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                val out = ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_ICON_BYTES) return null
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    private fun decodeAndNormalizeToPng(raw: ByteArray): ByteArray? {
        val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return null
        return try {
            bitmapToPngBytes(decoded)
        } finally {
            decoded.recycle()
        }
    }
}
