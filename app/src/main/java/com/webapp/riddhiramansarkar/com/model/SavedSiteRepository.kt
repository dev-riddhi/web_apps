package com.webapp.riddhiramansarkar.com.model

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.URI
import java.util.UUID
import kotlin.math.absoluteValue

class SavedSiteRepository(private val context: Context) {
    private val dao = AppDatabase.getInstance(context).savedSiteDao()

    fun observeSites(): Flow<List<SavedSiteEntity>> = dao.observeAll()

    suspend fun ensureSeededAndFetchMissingIcons() = withContext(Dispatchers.IO) {
        if (dao.count() == 0) {
            val initialSites = loadLegacyPrefsOrDefaults()
            dao.insertAll(initialSites)
        }
        val missing = dao.getSitesMissingIcons()
        for (site in missing) {
            val iconBytes = SiteIconFetcher.fetchIconPng(site.url)
            if (iconBytes != null) {
                dao.updateIcon(site.id, iconBytes)
            }
        }
    }

    suspend fun addSite(nameInput: String, urlInput: String): SavedSiteEntity =
        withContext(Dispatchers.IO) {
            val normalizedUrl = normalizeWebsiteUrl(urlInput)
            val derivedName = nameInput.trim().ifBlank { deriveSiteName(normalizedUrl) }
            val position = dao.nextPosition()
            val iconBytes = SiteIconFetcher.fetchIconPng(normalizedUrl)
            val entity = SavedSiteEntity(
                id = UUID.randomUUID().toString(),
                name = derivedName,
                url = normalizedUrl,
                position = position,
                badgeText = deriveBadgeText(derivedName),
                colorHex = pickAccentColor(normalizedUrl),
                iconPng = iconBytes
            )
            dao.insert(entity)
            entity
        }

    suspend fun updateSite(
        existing: SavedSiteEntity,
        nameInput: String,
        urlInput: String
    ) = withContext(Dispatchers.IO) {
        val normalizedUrl = normalizeWebsiteUrl(urlInput)
        val updatedName = nameInput.trim().ifBlank { deriveSiteName(normalizedUrl) }
        val urlChanged = !normalizedUrl.equals(existing.url, ignoreCase = true)
        val updatedIcon = if (urlChanged || existing.iconPng == null) {
            SiteIconFetcher.fetchIconPng(normalizedUrl) ?: existing.iconPng
        } else {
            existing.iconPng
        }
        dao.updateDetails(
            id = existing.id,
            name = updatedName,
            url = normalizedUrl,
            badgeText = deriveBadgeText(updatedName),
            colorHex = if (urlChanged) pickAccentColor(normalizedUrl) else existing.colorHex,
            iconPng = updatedIcon
        )
    }

    suspend fun updateSiteSettings(
        siteId: String,
        adBlockEnabled: Boolean,
        javaScriptEnabled: Boolean,
        keepRunningInBackground: Boolean
    ) = withContext(Dispatchers.IO) {
        dao.updateSettings(siteId, adBlockEnabled, javaScriptEnabled, keepRunningInBackground)
    }

    suspend fun swapPositions(first: SavedSiteEntity, second: SavedSiteEntity) =
        withContext(Dispatchers.IO) {
            dao.swapPositions(
                firstId = first.id,
                firstNewPosition = second.position,
                secondId = second.id,
                secondNewPosition = first.position
            )
        }

    suspend fun updateIconFromBitmap(siteId: String, bitmap: Bitmap) =
        withContext(Dispatchers.IO) {
            val bytes = SiteIconFetcher.bitmapToPngBytes(bitmap) ?: return@withContext
            dao.updateIcon(siteId, bytes)
        }

    suspend fun deleteSite(siteId: String) = withContext(Dispatchers.IO) {
        dao.deleteById(siteId)
    }

    private fun loadLegacyPrefsOrDefaults(): List<SavedSiteEntity> {
        val prefs = context.getSharedPreferences("saved_sites_prefs", Context.MODE_PRIVATE)
        val raw = prefs.getString("saved_sites_json", null)
        if (!raw.isNullOrBlank()) {
            val migrated = runCatching {
                val array = JSONArray(raw)
                buildList(array.length()) {
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        add(
                            SavedSiteEntity(
                                id = obj.getString("id"),
                                name = obj.getString("name"),
                                url = obj.getString("url"),
                                position = i,
                                badgeText = obj.getString("badgeText"),
                                colorHex = obj.getLong("colorHex")
                            )
                        )
                    }
                }
            }.getOrNull()
            if (!migrated.isNullOrEmpty()) {
                prefs.edit().remove("saved_sites_json").apply()
                return migrated
            }
        }
        return defaultSites()
    }

    private fun defaultSites(): List<SavedSiteEntity> = listOf(
        SavedSiteEntity("youtube", "YouTube", "https://m.youtube.com", 0, "YT", 0xFFE53935),
        SavedSiteEntity("wikipedia", "Wikipedia", "https://en.m.wikipedia.org", 1, "W", 0xFF455A64),
        SavedSiteEntity("duckduckgo", "DuckDuckGo", "https://duckduckgo.com", 2, "DDG", 0xFFDE5833),
        SavedSiteEntity("github", "GitHub", "https://github.com", 3, "GH", 0xFF24292E),
        SavedSiteEntity("reddit", "Reddit", "https://www.reddit.com", 4, "R", 0xFFFF4500),
        SavedSiteEntity("hackernews", "Hacker News", "https://news.ycombinator.com", 5, "HN", 0xFFFF6600),
        SavedSiteEntity("bbc", "BBC News", "https://www.bbc.com/news", 6, "BBC", 0xFFBB1919),
        SavedSiteEntity("mdn", "MDN Docs", "https://developer.mozilla.org", 7, "MDN", 0xFF1B75BB),
        SavedSiteEntity("stackoverflow", "Stack Overflow", "https://stackoverflow.com", 8, "SO", 0xFFF48024)
    )
}

internal fun normalizeWebsiteUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "https://example.com"
    return if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
    ) {
        trimmed
    } else {
        "https://$trimmed"
    }
}

private fun deriveSiteName(url: String): String {
    val host = runCatching { URI(url).host }.getOrNull().orEmpty()
    val clean = host.removePrefix("www.").removePrefix("m.")
    val label = clean.substringBefore('.').ifBlank { clean }
    return label.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        .ifBlank { "Website" }
}

private fun deriveBadgeText(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase()
        words.size == 1 -> words[0].take(3).uppercase()
        else -> "W"
    }
}

private fun pickAccentColor(url: String): Long {
    val palette = longArrayOf(
        0xFF1E88E5,
        0xFF43A047,
        0xFF8E24AA,
        0xFFF4511E,
        0xFF00897B,
        0xFF3949AB,
        0xFFD81B60,
        0xFF546E7A
    )
    val index = (url.hashCode().absoluteValue) % palette.size
    return palette[index]
}
