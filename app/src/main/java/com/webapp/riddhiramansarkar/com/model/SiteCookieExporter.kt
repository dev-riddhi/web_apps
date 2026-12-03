package com.webapp.riddhiramansarkar.com.model

import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.net.URI
import java.time.Instant
import kotlin.coroutines.resume

data class CookieExportEntry(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
    val secure: Boolean
)

data class ImportedCookieEntry(
    val name: String,
    val value: String,
    val domain: String = "",
    val path: String = "/",
    val secure: Boolean = true,
    val httpOnly: Boolean = false
)

data class CookieExportResult(
    val fileName: String,
    val cookieCount: Int,
    val jsonContent: String,
    val localStorageCount: Int = 0,
    val sessionStorageCount: Int = 0
)

data class CookieImportResult(
    val importedCount: Int,
    val errorMessage: String? = null,
    val localStorageCount: Int = 0,
    val sessionStorageCount: Int = 0,
    val localStorage: Map<String, String> = emptyMap(),
    val sessionStorage: Map<String, String> = emptyMap()
)

data class CookieDeleteResult(
    val deletedCount: Int
)

data class ParsedImportSiteData(
    val cookies: List<ImportedCookieEntry>,
    val localStorage: Map<String, String>,
    val sessionStorage: Map<String, String>
)

data class BulkSiteExportResult(
    val fileName: String,
    val siteCount: Int,
    val cookieCount: Int,
    val localStorageCount: Int,
    val sessionStorageCount: Int,
    val jsonContent: String
)

data class BulkSiteImportEntry(
    val site: SavedSiteEntity,
    val importedCookieCount: Int,
    val localStorage: Map<String, String>,
    val sessionStorage: Map<String, String>
)

data class BulkSiteImportResult(
    val siteCount: Int,
    val importedCookieCount: Int,
    val localStorageCount: Int,
    val sessionStorageCount: Int,
    val importedSites: List<BulkSiteImportEntry> = emptyList(),
    val errorMessage: String? = null
)

/**
 * Extracts site cookies (including `HttpOnly` cookies exposed by Android [CookieManager])
 * and serializes them into formatted JSON for user-initiated export.
 */
object SiteCookieExporter {

    fun exportSiteCookies(
        site: SavedSiteEntity,
        localStorage: Map<String, String> = emptyMap(),
        sessionStorage: Map<String, String> = emptyMap()
    ): CookieExportResult {
        val entries = collectCookiesForSite(site)
        return CookieExportResult(
            fileName = buildExportFileName(site.url),
            cookieCount = entries.size,
            jsonContent = buildExportJson(
                siteName = site.name,
                siteUrl = site.url,
                cookies = entries,
                localStorage = localStorage,
                sessionStorage = sessionStorage
            ),
            localStorageCount = localStorage.size,
            sessionStorageCount = sessionStorage.size
        )
    }

    fun exportAllSitesData(
        sites: List<SavedSiteEntity>,
        storageBySiteId: Map<String, Pair<Map<String, String>, Map<String, String>>> = emptyMap(),
        exportedAtIso: String = Instant.now().toString()
    ): BulkSiteExportResult {
        var totalCookies = 0
        var totalLocalStorage = 0
        var totalSessionStorage = 0

        val sb = StringBuilder(512 + sites.size * 512)
        sb.append("{\n")
        sb.append("  \"app\": \"WebApps\",\n")
        sb.append("  \"exportedAt\": ").append(quoteJson(exportedAtIso)).append(",\n")
        sb.append("  \"siteCount\": ").append(sites.size).append(",\n")
        sb.append("  \"sites\": [")
        if (sites.isEmpty()) {
            sb.append("]\n")
        } else {
            sb.append('\n')
            sites.forEachIndexed { index, site ->
                val cookies = collectCookiesForSite(site)
                val (ls, ss) = storageBySiteId[site.id] ?: (emptyMap<String, String>() to emptyMap())
                totalCookies += cookies.size
                totalLocalStorage += ls.size
                totalSessionStorage += ss.size

                sb.append("    {\n")
                sb.append("      \"siteId\": ").append(quoteJson(site.id)).append(",\n")
                sb.append("      \"siteName\": ").append(quoteJson(site.name)).append(",\n")
                sb.append("      \"siteUrl\": ").append(quoteJson(site.url)).append(",\n")
                sb.append("      \"includesHttpOnlyCookies\": true,\n")
                sb.append("      \"cookies\": ")
                appendCookiesArray(sb, cookies, indent = "      ")
                sb.append(",\n")
                sb.append("      \"localStorage\": ").append(buildStringMapJson(ls)).append(",\n")
                sb.append("      \"sessionStorage\": ").append(buildStringMapJson(ss)).append('\n')
                sb.append("    }")
                if (index < sites.lastIndex) sb.append(',')
                sb.append('\n')
            }
            sb.append("  ]\n")
        }
        sb.append('}')

        return BulkSiteExportResult(
            fileName = "webapps_all_sites_data.json",
            siteCount = sites.size,
            cookieCount = totalCookies,
            localStorageCount = totalLocalStorage,
            sessionStorageCount = totalSessionStorage,
            jsonContent = sb.toString()
        )
    }

    fun importAllSitesDataFromUri(
        context: Context,
        sourceUri: Uri,
        savedSites: List<SavedSiteEntity>
    ): BulkSiteImportResult {
        val rawJson = runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                val bytes = input.readBytes()
                if (bytes.size > 10 * 1024 * 1024) {
                    return BulkSiteImportResult(0, 0, 0, 0, errorMessage = "Backup file is too large")
                }
                bytes.toString(Charsets.UTF_8)
            }
        }.getOrNull() ?: return BulkSiteImportResult(0, 0, 0, 0, errorMessage = "Unable to read selected file")

        val root = runCatching { SimpleJsonReader(rawJson).parseValue() as? Map<*, *> }.getOrNull()
            ?: return BulkSiteImportResult(0, 0, 0, 0, errorMessage = "Invalid all-sites backup JSON")

        val rawSites = root["sites"] as? List<*>
            ?: return BulkSiteImportResult(0, 0, 0, 0, errorMessage = "Missing 'sites' array in backup JSON")

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)

        val importedEntries = mutableListOf<BulkSiteImportEntry>()
        var totalCookies = 0
        var totalLs = 0
        var totalSs = 0

        for (item in rawSites) {
            val obj = item as? Map<*, *> ?: continue
            val siteId = (obj["siteId"] as? String)?.trim().orEmpty()
            val siteUrl = (obj["siteUrl"] as? String)?.trim().orEmpty()
            val targetSite = findMatchingSite(savedSites, siteId, siteUrl) ?: continue

            val defaultHost = runCatching { URI(targetSite.url).host }.getOrNull().orEmpty()
            val defaultScheme = runCatching { URI(targetSite.url).scheme }.getOrNull()
                ?.takeIf { it.equals("http", ignoreCase = true) || it.equals("https", ignoreCase = true) }
                ?: "https"

            val rawCookies = obj["cookies"] as? List<*>
            val cookies = if (rawCookies != null) parseCookieEntryList(rawCookies, defaultHost) else emptyList()
            val ls = parseStringMap(obj["localStorage"])
            val ss = parseStringMap(obj["sessionStorage"])

            var appliedCookies = 0
            for (entry in cookies) {
                val cleanDomain = entry.domain.trim().removePrefix(".")
                val targetHost = cleanDomain.ifBlank { defaultHost }
                if (targetHost.isBlank()) continue
                val scheme = if (entry.secure) "https" else defaultScheme
                val path = entry.path.trim().ifBlank { "/" }
                val targetUrl = "$scheme://$targetHost${if (path.startsWith("/")) path else "/$path"}"
                val header = buildSetCookieHeader(entry, cleanDomain)
                runCatching {
                    cookieManager.setCookie(targetUrl, header)
                    appliedCookies++
                }
            }

            totalCookies += appliedCookies
            totalLs += ls.size
            totalSs += ss.size
            importedEntries.add(
                BulkSiteImportEntry(
                    site = targetSite,
                    importedCookieCount = appliedCookies,
                    localStorage = ls,
                    sessionStorage = ss
                )
            )
        }
        runCatching { cookieManager.flush() }

        if (importedEntries.isEmpty()) {
            return BulkSiteImportResult(0, 0, 0, 0, errorMessage = "No matching saved sites found in backup")
        }

        return BulkSiteImportResult(
            siteCount = importedEntries.size,
            importedCookieCount = totalCookies,
            localStorageCount = totalLs,
            sessionStorageCount = totalSs,
            importedSites = importedEntries
        )
    }

    private fun findMatchingSite(
        savedSites: List<SavedSiteEntity>,
        siteId: String,
        siteUrl: String
    ): SavedSiteEntity? {
        if (siteId.isNotEmpty()) {
            savedSites.firstOrNull { it.id == siteId }?.let { return it }
        }
        if (siteUrl.isNotEmpty()) {
            savedSites.firstOrNull { it.url.equals(siteUrl, ignoreCase = true) }?.let { return it }
            val targetHost = runCatching { URI(siteUrl).host?.lowercase() }.getOrNull()
            if (!targetHost.isNullOrBlank()) {
                savedSites.firstOrNull {
                    runCatching { URI(it.url).host?.lowercase() }.getOrNull() == targetHost
                }?.let { return it }
            }
        }
        return null
    }

    private fun collectCookiesForSite(site: SavedSiteEntity): List<CookieExportEntry> {
        val cookieManager = CookieManager.getInstance()
        runCatching { cookieManager.flush() }

        val candidateUrls = buildCandidateCookieUrls(site.url)
        val collected = LinkedHashMap<String, CookieExportEntry>()

        for (candidateUrl in candidateUrls) {
            val rawHeader = runCatching { cookieManager.getCookie(candidateUrl) }.getOrNull()
            if (rawHeader.isNullOrBlank()) continue
            val host = runCatching { URI(candidateUrl).host }.getOrNull() ?: site.url
            val isSecure = candidateUrl.startsWith("https://", ignoreCase = true)
            for ((name, value) in parseCookieHeader(rawHeader)) {
                if (!collected.containsKey(name)) {
                    collected[name] = CookieExportEntry(
                        name = name,
                        value = value,
                        domain = host,
                        secure = isSecure
                    )
                }
            }
        }
        return collected.values.toList()
    }

    private fun appendCookiesArray(
        sb: StringBuilder,
        cookies: List<CookieExportEntry>,
        indent: String
    ) {
        sb.append('[')
        if (cookies.isEmpty()) {
            sb.append(']')
            return
        }
        sb.append('\n')
        cookies.forEachIndexed { index, entry ->
            sb.append(indent).append("  {\n")
            sb.append(indent).append("    \"name\": ").append(quoteJson(entry.name)).append(",\n")
            sb.append(indent).append("    \"value\": ").append(quoteJson(entry.value)).append(",\n")
            sb.append(indent).append("    \"domain\": ").append(quoteJson(entry.domain)).append(",\n")
            sb.append(indent).append("    \"path\": ").append(quoteJson(entry.path)).append(",\n")
            sb.append(indent).append("    \"secure\": ").append(entry.secure).append(",\n")
            sb.append(indent).append("    \"httpOnlyIncluded\": true\n")
            sb.append(indent).append("  }")
            if (index < cookies.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append(indent).append(']')
    }

    fun writeJsonToUri(context: Context, destinationUri: Uri, jsonContent: String): Boolean {
        return runCatching {
            context.contentResolver.openOutputStream(destinationUri)?.use { output ->
                output.write(jsonContent.toByteArray(Charsets.UTF_8))
                output.flush()
            } ?: return false
            true
        }.getOrDefault(false)
    }

    fun importSiteCookiesFromUri(
        context: Context,
        sourceUri: Uri,
        site: SavedSiteEntity
    ): CookieImportResult {
        val rawJson = runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                val bytes = input.readBytes()
                if (bytes.size > 2 * 1024 * 1024) {
                    return CookieImportResult(0, "Cookie file is too large")
                }
                bytes.toString(Charsets.UTF_8)
            }
        }.getOrNull() ?: return CookieImportResult(0, "Unable to read selected file")

        val parsedData = runCatching { parseImportSiteDataJson(rawJson, site.url) }.getOrNull()
            ?: return CookieImportResult(0, "Invalid site data JSON format")

        val entries = parsedData.cookies
        val localStorage = parsedData.localStorage
        val sessionStorage = parsedData.sessionStorage

        if (entries.isEmpty() && localStorage.isEmpty() && sessionStorage.isEmpty()) {
            return CookieImportResult(0, "No valid cookies or storage found in file")
        }

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        var applied = 0
        val defaultHost = runCatching { URI(site.url).host }.getOrNull().orEmpty()
        val defaultScheme = runCatching { URI(site.url).scheme }.getOrNull()
            ?.takeIf { it.equals("http", ignoreCase = true) || it.equals("https", ignoreCase = true) }
            ?: "https"

        for (entry in entries) {
            val cleanDomain = entry.domain.trim().removePrefix(".")
            val targetHost = cleanDomain.ifBlank { defaultHost }
            if (targetHost.isBlank()) continue
            val scheme = if (entry.secure) "https" else defaultScheme
            val path = entry.path.trim().ifBlank { "/" }
            val targetUrl = "$scheme://$targetHost${if (path.startsWith("/")) path else "/$path"}"

            val header = buildSetCookieHeader(entry, cleanDomain)
            runCatching {
                cookieManager.setCookie(targetUrl, header)
                applied++
            }
        }
        runCatching { cookieManager.flush() }
        return CookieImportResult(
            importedCount = applied,
            localStorageCount = localStorage.size,
            sessionStorageCount = sessionStorage.size,
            localStorage = localStorage,
            sessionStorage = sessionStorage
        )
    }

    fun deleteSiteCookies(site: SavedSiteEntity): CookieDeleteResult {
        val cookieManager = CookieManager.getInstance()
        runCatching { cookieManager.flush() }

        val candidateUrls = buildCandidateCookieUrls(site.url)
        val deletedNames = LinkedHashSet<String>()

        for (candidateUrl in candidateUrls) {
            val rawHeader = runCatching { cookieManager.getCookie(candidateUrl) }.getOrNull()
            if (rawHeader.isNullOrBlank()) continue
            val parsedUri = runCatching { URI(candidateUrl) }.getOrNull()
            val host = parsedUri?.host?.lowercase().orEmpty()
            val strippedHost = host.removePrefix("m.").removePrefix("www.")
            val isSecure = candidateUrl.startsWith("https://", ignoreCase = true)

            for ((name, _) in parseCookieHeader(rawHeader)) {
                deletedNames.add(name)
                for (expiredHeader in buildDeleteCookieHeaders(name, strippedHost, isSecure)) {
                    runCatching { cookieManager.setCookie(candidateUrl, expiredHeader) }
                }
            }
        }
        runCatching { cookieManager.flush() }
        return CookieDeleteResult(deletedNames.size)
    }

    internal fun buildDeleteCookieHeaders(
        cookieName: String,
        parentDomain: String,
        isSecure: Boolean
    ): List<String> {
        val expiry = "Expires=Thu, 01 Jan 1970 00:00:00 GMT; Max-Age=0"
        val headers = mutableListOf(
            "$cookieName=; Path=/; $expiry"
        )
        if (isSecure) {
            headers.add("$cookieName=; Path=/; Secure; $expiry")
        }
        if (parentDomain.isNotBlank()) {
            headers.add("$cookieName=; Path=/; Domain=$parentDomain; $expiry")
            if (isSecure) {
                headers.add("$cookieName=; Path=/; Domain=$parentDomain; Secure; $expiry")
            }
        }
        return headers
    }

    internal fun buildSetCookieHeader(entry: ImportedCookieEntry, cleanDomain: String): String {
        val sb = StringBuilder()
        sb.append(entry.name).append('=').append(entry.value)
        val path = entry.path.trim().ifBlank { "/" }
        sb.append("; Path=").append(if (path.startsWith("/")) path else "/$path")
        if (entry.domain.trim().startsWith(".") && cleanDomain.isNotEmpty()) {
            sb.append("; Domain=").append(cleanDomain)
        }
        if (entry.secure) {
            sb.append("; Secure")
        }
        if (entry.httpOnly) {
            sb.append("; HttpOnly")
        }
        return sb.toString()
    }

    suspend fun extractWebStorageFromWebView(
        webView: WebView
    ): Pair<Map<String, String>, Map<String, String>> = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val script = """
                (function() {
                    try {
                        var ls = {};
                        for (var i = 0; i < window.localStorage.length; i++) {
                            var k = window.localStorage.key(i);
                            if (k !== null) ls[k] = String(window.localStorage.getItem(k));
                        }
                        var ss = {};
                        for (var j = 0; j < window.sessionStorage.length; j++) {
                            var k2 = window.sessionStorage.key(j);
                            if (k2 !== null) ss[k2] = String(window.sessionStorage.getItem(k2));
                        }
                        return JSON.stringify({ localStorage: ls, sessionStorage: ss });
                    } catch (e) {
                        return "{}";
                    }
                })();
            """.trimIndent()
            webView.evaluateJavascript(script) { rawResult ->
                if (!cont.isActive) return@evaluateJavascript
                val parsed = runCatching {
                    val outer = SimpleJsonReader(rawResult ?: "null").parseValue()
                    val innerJson = outer as? String ?: return@runCatching emptyMap<String, String>() to emptyMap()
                    val obj = SimpleJsonReader(innerJson).parseValue() as? Map<*, *>
                        ?: return@runCatching emptyMap<String, String>() to emptyMap()
                    parseStringMap(obj["localStorage"]) to parseStringMap(obj["sessionStorage"])
                }.getOrElse { emptyMap<String, String>() to emptyMap() }
                cont.resume(parsed)
            }
        }
    }

    fun applyWebStorageToWebView(
        webView: WebView,
        localStorage: Map<String, String>,
        sessionStorage: Map<String, String>
    ) {
        if (localStorage.isEmpty() && sessionStorage.isEmpty()) return
        val lsJson = buildStringMapJson(localStorage)
        val ssJson = buildStringMapJson(sessionStorage)
        val script = """
            (function() {
                try {
                    var ls = $lsJson;
                    for (var k in ls) {
                        if (Object.prototype.hasOwnProperty.call(ls, k)) {
                            window.localStorage.setItem(k, ls[k]);
                        }
                    }
                    var ss = $ssJson;
                    for (var k2 in ss) {
                        if (Object.prototype.hasOwnProperty.call(ss, k2)) {
                            window.sessionStorage.setItem(k2, ss[k2]);
                        }
                    }
                } catch (e) {}
            })();
        """.trimIndent()
        webView.post {
            runCatching { webView.evaluateJavascript(script, null) }
        }
    }

    fun clearWebStorage(webView: WebView?, siteUrl: String) {
        if (webView != null) {
            webView.post {
                runCatching {
                    webView.evaluateJavascript(
                        "try{window.localStorage.clear();window.sessionStorage.clear();}catch(e){}",
                        null
                    )
                }
            }
        }
        val webStorage = runCatching { WebStorage.getInstance() }.getOrNull() ?: return
        for (candidateUrl in buildCandidateCookieUrls(siteUrl)) {
            val parsed = runCatching { URI(candidateUrl) }.getOrNull() ?: continue
            val scheme = parsed.scheme ?: continue
            val host = parsed.host ?: continue
            val port = if (parsed.port > 0) ":${parsed.port}" else ""
            val origin = "$scheme://$host$port"
            runCatching { webStorage.deleteOrigin(origin) }
        }
    }

    internal fun parseImportSiteDataJson(
        rawJson: String,
        fallbackSiteUrl: String
    ): ParsedImportSiteData? {
        val parsed = SimpleJsonReader(rawJson).parseValue() ?: return null
        val defaultHost = runCatching { URI(fallbackSiteUrl).host }.getOrNull().orEmpty()
        return when (parsed) {
            is List<*> -> ParsedImportSiteData(
                cookies = parseCookieEntryList(parsed, defaultHost),
                localStorage = emptyMap(),
                sessionStorage = emptyMap()
            )
            is Map<*, *> -> {
                val rawCookies = parsed["cookies"] as? List<*>
                val cookies = if (rawCookies != null) parseCookieEntryList(rawCookies, defaultHost) else emptyList()
                val localStorage = parseStringMap(parsed["localStorage"])
                val sessionStorage = parseStringMap(parsed["sessionStorage"])
                if (rawCookies == null && localStorage.isEmpty() && sessionStorage.isEmpty()) {
                    return null
                }
                ParsedImportSiteData(
                    cookies = cookies,
                    localStorage = localStorage,
                    sessionStorage = sessionStorage
                )
            }
            else -> null
        }
    }

    internal fun parseImportCookiesJson(
        rawJson: String,
        fallbackSiteUrl: String
    ): List<ImportedCookieEntry>? {
        val parsed = SimpleJsonReader(rawJson).parseValue() ?: return null
        val defaultHost = runCatching { URI(fallbackSiteUrl).host }.getOrNull().orEmpty()
        val rawList: List<*> = when (parsed) {
            is List<*> -> parsed
            is Map<*, *> -> (parsed["cookies"] as? List<*>) ?: return null
            else -> return null
        }
        return parseCookieEntryList(rawList, defaultHost)
    }

    private fun parseCookieEntryList(rawList: List<*>, defaultHost: String): List<ImportedCookieEntry> {
        val entries = mutableListOf<ImportedCookieEntry>()
        for (item in rawList) {
            val obj = item as? Map<*, *> ?: continue
            val name = (obj["name"] as? String)?.trim().orEmpty()
            val value = (obj["value"] as? String) ?: continue
            if (name.isEmpty()) continue
            val domain = (obj["domain"] as? String)?.trim()?.ifBlank { defaultHost } ?: defaultHost
            val path = (obj["path"] as? String)?.trim()?.ifBlank { "/" } ?: "/"
            val secure = (obj["secure"] as? Boolean) ?: true
            val httpOnly = (obj["httpOnly"] as? Boolean)
                ?: (obj["httpOnlyIncluded"] as? Boolean)
                ?: false
            entries.add(
                ImportedCookieEntry(
                    name = name,
                    value = value,
                    domain = domain,
                    path = path,
                    secure = secure,
                    httpOnly = httpOnly
                )
            )
        }
        return entries
    }

    private fun parseStringMap(raw: Any?): Map<String, String> {
        val obj = raw as? Map<*, *> ?: return emptyMap()
        val out = LinkedHashMap<String, String>(obj.size)
        for ((k, v) in obj) {
            val key = k as? String ?: continue
            val value = v?.toString() ?: continue
            out[key] = value
        }
        return out
    }

    private fun buildStringMapJson(map: Map<String, String>): String {
        if (map.isEmpty()) return "{}"
        val sb = StringBuilder(map.size * 32)
        sb.append('{')
        var first = true
        for ((k, v) in map) {
            if (!first) sb.append(',')
            first = false
            sb.append(quoteJson(k)).append(':').append(quoteJson(v))
        }
        sb.append('}')
        return sb.toString()
    }

    internal fun buildCandidateCookieUrls(siteUrl: String): List<String> {
        val urls = LinkedHashSet<String>()
        urls.add(siteUrl)
        val parsed = runCatching { URI(siteUrl) }.getOrNull() ?: return urls.toList()
        val scheme = parsed.scheme?.lowercase()?.takeIf { it == "http" || it == "https" } ?: "https"
        val host = parsed.host?.lowercase()?.takeIf { it.isNotBlank() } ?: return urls.toList()

        urls.add("$scheme://$host/")
        val strippedHost = host.removePrefix("m.").removePrefix("www.")
        if (strippedHost.isNotBlank() && strippedHost != host) {
            urls.add("$scheme://$strippedHost/")
            urls.add("$scheme://www.$strippedHost/")
        }
        return urls.toList()
    }

    internal fun parseCookieHeader(rawHeader: String?): List<Pair<String, String>> {
        if (rawHeader.isNullOrBlank()) return emptyList()
        val result = mutableListOf<Pair<String, String>>()
        for (segment in rawHeader.split(';')) {
            val trimmed = segment.trim()
            if (trimmed.isEmpty()) continue
            val eqIndex = trimmed.indexOf('=')
            if (eqIndex <= 0) continue
            val name = trimmed.substring(0, eqIndex).trim()
            val value = trimmed.substring(eqIndex + 1).trim()
            if (name.isNotEmpty()) {
                result.add(name to value)
            }
        }
        return result
    }

    internal fun buildExportFileName(siteUrl: String): String {
        val withoutScheme = siteUrl.trim()
            .replaceFirst(Regex("""^https?://""", RegexOption.IGNORE_CASE), "")
            .trimEnd('/')
        val sanitized = withoutScheme
            .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
            .replace(Regex("""_+"""), "_")
            .trim('_', '.')
            .ifBlank { "site_cookies" }
            .take(120)
        return "$sanitized.json"
    }

    internal fun buildExportJson(
        siteName: String,
        siteUrl: String,
        cookies: List<CookieExportEntry>,
        localStorage: Map<String, String> = emptyMap(),
        sessionStorage: Map<String, String> = emptyMap(),
        exportedAtIso: String = Instant.now().toString()
    ): String {
        val sb = StringBuilder(256 + cookies.size * 128)
        sb.append("{\n")
        sb.append("  \"siteName\": ").append(quoteJson(siteName)).append(",\n")
        sb.append("  \"siteUrl\": ").append(quoteJson(siteUrl)).append(",\n")
        sb.append("  \"exportedAt\": ").append(quoteJson(exportedAtIso)).append(",\n")
        sb.append("  \"includesHttpOnlyCookies\": true,\n")
        sb.append("  \"cookieCount\": ").append(cookies.size).append(",\n")
        sb.append("  \"cookies\": [")
        if (cookies.isEmpty()) {
            sb.append("],\n")
        } else {
            sb.append('\n')
            cookies.forEachIndexed { index, entry ->
                sb.append("    {\n")
                sb.append("      \"name\": ").append(quoteJson(entry.name)).append(",\n")
                sb.append("      \"value\": ").append(quoteJson(entry.value)).append(",\n")
                sb.append("      \"domain\": ").append(quoteJson(entry.domain)).append(",\n")
                sb.append("      \"path\": ").append(quoteJson(entry.path)).append(",\n")
                sb.append("      \"secure\": ").append(entry.secure).append(",\n")
                sb.append("      \"httpOnlyIncluded\": true\n")
                sb.append("    }")
                if (index < cookies.lastIndex) sb.append(',')
                sb.append('\n')
            }
            sb.append("  ],\n")
        }
        sb.append("  \"localStorage\": ").append(buildStringMapJson(localStorage)).append(",\n")
        sb.append("  \"sessionStorage\": ").append(buildStringMapJson(sessionStorage)).append('\n')
        sb.append('}')
        return sb.toString()
    }

    private fun quoteJson(value: String): String {
        val out = StringBuilder(value.length + 4)
        out.append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\b' -> out.append("\\b")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        out.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        out.append(ch)
                    }
                }
            }
        }
        out.append('"')
        return out.toString()
    }

    private class SimpleJsonReader(private val text: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= text.length) return null
            return when (text[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected character at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (pos < text.length && text[pos] == '}') {
                pos++
                return map
            }
            while (pos < text.length) {
                skipWhitespace()
                if (pos >= text.length || text[pos] != '"') {
                    throw IllegalArgumentException("Expected string key at $pos")
                }
                val key = parseString()
                skipWhitespace()
                if (pos >= text.length || text[pos] != ':') {
                    throw IllegalArgumentException("Expected ':' at $pos")
                }
                pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos < text.length && text[pos] == ',') {
                    pos++
                } else if (pos < text.length && text[pos] == '}') {
                    pos++
                    return map
                } else {
                    throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
            throw IllegalArgumentException("Unterminated object")
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (pos < text.length && text[pos] == ']') {
                pos++
                return list
            }
            while (pos < text.length) {
                list.add(parseValue())
                skipWhitespace()
                if (pos < text.length && text[pos] == ',') {
                    pos++
                } else if (pos < text.length && text[pos] == ']') {
                    pos++
                    return list
                } else {
                    throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
            throw IllegalArgumentException("Unterminated array")
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < text.length) {
                val ch = text[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= text.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = text[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > text.length) throw IllegalArgumentException("Invalid unicode escape")
                                val code = text.substring(pos, pos + 4).toInt(16)
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseBoolean(): Boolean {
            return if (text.startsWith("true", pos)) {
                pos += 4
                true
            } else if (text.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                throw IllegalArgumentException("Invalid boolean at $pos")
            }
        }

        private fun parseNull(): Any? {
            if (text.startsWith("null", pos)) {
                pos += 4
                return null
            }
            throw IllegalArgumentException("Invalid null at $pos")
        }

        private fun parseNumber(): Number {
            val start = pos
            while (pos < text.length && text[pos] in "-0123456789.eE+") {
                pos++
            }
            val token = text.substring(start, pos)
            return token.toLongOrNull() ?: token.toDouble()
        }

        private fun skipWhitespace() {
            while (pos < text.length && text[pos].isWhitespace()) {
                pos++
            }
        }
    }
}
