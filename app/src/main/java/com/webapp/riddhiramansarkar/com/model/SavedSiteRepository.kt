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

    suspend fun getAllSites(): List<SavedSiteEntity> = withContext(Dispatchers.IO) {
        dao.getAll()
    }

    suspend fun ensureSeededAndFetchMissingIcons() = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS_SITE_MIGRATIONS, Context.MODE_PRIVATE)
        if (dao.count() == 0) {
            val initialSites = loadLegacyPrefsOrDefaults()
            dao.insertAll(initialSites)
            prefs.edit().putBoolean(KEY_SEEDED_SOCIAL_DEFAULTS, true).apply()
        } else if (!prefs.getBoolean(KEY_SEEDED_SOCIAL_DEFAULTS, false)) {
            val missingDefaults = computeMissingDefaultSites(
                existingSites = dao.getAll(),
                defaults = defaultSites()
            )
            if (missingDefaults.isNotEmpty()) {
                dao.insertAll(missingDefaults)
            }
            prefs.edit().putBoolean(KEY_SEEDED_SOCIAL_DEFAULTS, true).apply()
        }
        val missing = dao.getSitesMissingIcons()
        for (site in missing) {
            val iconBytes = SiteIconFetcher.fetchIconPng(site.url)
            if (iconBytes != null) {
                dao.updateIconIfMissing(site.id, iconBytes)
            }
        }
    }

    suspend fun addSite(
        nameInput: String,
        urlInput: String,
        targetPosition: Int? = null,
        adBlockEnabled: Boolean = true,
        javaScriptEnabled: Boolean = true,
        keepRunningMode: SiteKeepRunningMode = SiteKeepRunningMode.DEFAULT,
        deviceMaskProfile: String = DeviceMaskProfile.DEFAULT.storageValue,
        deviceCpuArch: String = DeviceCpuArch.DEFAULT.storageValue,
        lockSite: Boolean = false,
        hideSite: Boolean = false
    ): SavedSiteEntity =
        withContext(Dispatchers.IO) {
            val normalizedUrl = normalizeWebsiteUrl(urlInput)
            val derivedName = nameInput.trim().ifBlank { deriveSiteName(normalizedUrl) }
            val position = findTargetGridPosition(
                usedPositions = dao.getAllPositions(),
                requestedPosition = targetPosition
            )
            val iconBytes = SiteIconFetcher.fetchIconPng(normalizedUrl)
            val effectiveLock = lockSite || hideSite
            val entity = SavedSiteEntity(
                id = UUID.randomUUID().toString(),
                name = derivedName,
                url = normalizedUrl,
                position = position,
                badgeText = deriveBadgeText(derivedName),
                colorHex = pickAccentColor(normalizedUrl),
                iconPng = iconBytes,
                adBlockEnabled = adBlockEnabled,
                javaScriptEnabled = javaScriptEnabled,
                keepRunningInBackground = keepRunningMode.keepRunningOnExitOrLock,
                keepRunningMode = keepRunningMode.storageValue,
                deviceMaskProfile = deviceMaskProfile,
                deviceCpuArch = deviceCpuArch,
                lockSite = effectiveLock,
                hideSite = hideSite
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
        if (urlChanged) {
            SiteIconMemoryCache.invalidate(existing.id)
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
        keepRunningMode: SiteKeepRunningMode,
        deviceMaskProfile: String,
        deviceCpuArch: String,
        lockSite: Boolean,
        hideSite: Boolean
    ) = withContext(Dispatchers.IO) {
        val effectiveLockSite = lockSite || hideSite
        dao.updateSettings(
            id = siteId,
            adBlockEnabled = adBlockEnabled,
            javaScriptEnabled = javaScriptEnabled,
            keepRunningInBackground = keepRunningMode.keepRunningOnExitOrLock,
            keepRunningMode = keepRunningMode.storageValue,
            deviceMaskProfile = deviceMaskProfile,
            deviceCpuArch = deviceCpuArch,
            lockSite = effectiveLockSite,
            hideSite = hideSite
        )
    }

    suspend fun moveToSlot(
        movingId: String,
        fromSlot: Int,
        toSlot: Int,
        occupantId: String?
    ) = withContext(Dispatchers.IO) {
        dao.moveToSlot(
            movingId = movingId,
            fromSlot = fromSlot,
            toSlot = toSlot,
            occupantId = occupantId
        )
    }

    suspend fun updateIconIfMissingFromBitmap(siteId: String, bitmap: Bitmap) =
        withContext(Dispatchers.IO) {
            val bytes = SiteIconFetcher.bitmapToPngBytes(bitmap) ?: return@withContext
            dao.updateIconIfMissing(siteId, bytes)
        }

    suspend fun deleteSite(siteId: String) = withContext(Dispatchers.IO) {
        SiteIconMemoryCache.invalidate(siteId)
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

    private fun defaultSites(): List<SavedSiteEntity> = buildDefaultSites()

    companion object {
        private const val PREFS_SITE_MIGRATIONS = "saved_sites_prefs"
        private const val KEY_SEEDED_SOCIAL_DEFAULTS = "seeded_social_defaults_v1"
    }
}

internal fun buildDefaultSites(): List<SavedSiteEntity> = listOf(
    SavedSiteEntity("youtube", "YouTube", "https://m.youtube.com", 0, "YT", 0xFFE53935),
    SavedSiteEntity("youtube_music", "YouTube Music", "https://music.youtube.com", 1, "YTM", 0xFFFF0033),
    SavedSiteEntity("facebook", "Facebook", "https://m.facebook.com", 2, "FB", 0xFF1877F2),
    SavedSiteEntity("instagram", "Instagram", "https://www.instagram.com", 3, "IG", 0xFFE4405F),
    SavedSiteEntity("x", "X", "https://x.com", 4, "X", 0xFF14171A)
)

internal fun computeMissingDefaultSites(
    existingSites: List<SavedSiteEntity>,
    defaults: List<SavedSiteEntity> = buildDefaultSites()
): List<SavedSiteEntity> {
    val existingIds = existingSites.mapTo(HashSet()) { it.id }
    val existingHosts = existingSites.mapNotNullTo(HashSet()) { canonicalDefaultHost(it.url) }
    val usedPositions = existingSites.mapTo(mutableListOf()) { it.position }

    val toInsert = mutableListOf<SavedSiteEntity>()
    for (candidate in defaults) {
        val host = canonicalDefaultHost(candidate.url)
        if (candidate.id in existingIds || (host != null && host in existingHosts)) {
            continue
        }
        val freeSlot = findTargetGridPosition(usedPositions, requestedPosition = null)
        usedPositions.add(freeSlot)
        toInsert.add(candidate.copy(position = freeSlot))
    }
    return toInsert
}

private fun canonicalDefaultHost(url: String): String? {
    val host = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: return null
    val cleaned = host.removePrefix("www.").removePrefix("m.")
    return if (cleaned == "twitter.com") "x.com" else cleaned
}

internal fun findTargetGridPosition(usedPositions: List<Int>, requestedPosition: Int?): Int {
    val used = usedPositions.toHashSet()
    if (requestedPosition != null && requestedPosition >= 0 && requestedPosition !in used) {
        return requestedPosition
    }
    var candidate = 0
    while (candidate in used) {
        candidate++
    }
    return candidate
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
