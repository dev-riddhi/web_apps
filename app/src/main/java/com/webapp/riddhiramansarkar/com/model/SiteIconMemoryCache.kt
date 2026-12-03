package com.webapp.riddhiramansarkar.com.model

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory cache of decoded site launcher icons keyed by site ID and content hash.
 */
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
