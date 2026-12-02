package com.webapp.riddhiramansarkar.com.adblock

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import com.webapp.riddhiramansarkar.com.AdBlockEngine
import java.io.ByteArrayInputStream

object WebRequestBlocker {
    private const val DECISION_CACHE_CAPACITY = 1024
    private const val MAX_CACHEABLE_URL_LENGTH = 260
    private val EMPTY_BYTES = ByteArray(0)
    private val EMPTY_JSON_BYTES = "{}".toByteArray(Charsets.UTF_8)

    private val decisionCache = object : LinkedHashMap<String, Boolean>(
        DECISION_CACHE_CAPACITY,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean {
            return size > DECISION_CACHE_CAPACITY
        }
    }

    private val cacheLock = Any()

    fun intercept(
        request: WebResourceRequest,
        activePageUrl: String,
        adBlockEnabled: Boolean
    ): WebResourceResponse? {
        if (!adBlockEnabled) return null
        val uri = request.url ?: return null
        val scheme = uri.scheme
        if (!scheme.equals("http", ignoreCase = true) && !scheme.equals("https", ignoreCase = true)) {
            return null
        }

        val requestUrl = uri.toString()
        val headers = request.requestHeaders
        var referer: String? = null
        var secFetchDest: String? = null
        var accept: String? = null
        var requestedWith: String? = null
        var hasOrigin = false

        if (!headers.isNullOrEmpty()) {
            for ((key, value) in headers) {
                when {
                    key.equals("Referer", ignoreCase = true) -> referer = value
                    key.equals("Sec-Fetch-Dest", ignoreCase = true) -> secFetchDest = value
                    key.equals("Accept", ignoreCase = true) -> accept = value
                    key.equals("X-Requested-With", ignoreCase = true) -> requestedWith = value
                    key.equals("Origin", ignoreCase = true) -> hasOrigin = true
                }
            }
        }

        val sourceUrl = if (request.isForMainFrame) {
            requestUrl
        } else {
            activePageUrl.ifBlank { referer.orEmpty() }.ifBlank { requestUrl }
        }
        val requestType = inferRequestType(
            isMainFrame = request.isForMainFrame,
            method = request.method,
            encodedPath = uri.encodedPath,
            secFetchDest = secFetchDest,
            accept = accept,
            requestedWith = requestedWith,
            hasOrigin = hasOrigin
        )

        if (!request.isForMainFrame && PrivacyTrackerGuard.isKnownTrackerUrl(requestUrl)) {
            return buildBlockedResponse(requestType)
        }

        val shouldBlock = if (requestUrl.length <= MAX_CACHEABLE_URL_LENGTH) {
            val cacheKey = "$requestType|${uri.host.orEmpty()}|${sourceUrl.substringBefore('#')}|$requestUrl"
            val cached = synchronized(cacheLock) { decisionCache[cacheKey] }
            cached ?: AdBlockEngine.shouldBlock(requestUrl, sourceUrl, requestType).also { result ->
                synchronized(cacheLock) { decisionCache[cacheKey] = result }
            }
        } else {
            AdBlockEngine.shouldBlock(requestUrl, sourceUrl, requestType)
        }

        return if (shouldBlock) {
            buildBlockedResponse(requestType)
        } else {
            null
        }
    }

    private fun buildBlockedResponse(requestType: String): WebResourceResponse {
        return if (requestType == "xmlhttprequest") {
            WebResourceResponse(
                "application/json",
                "utf-8",
                200,
                "OK",
                emptyMap(),
                ByteArrayInputStream(EMPTY_JSON_BYTES)
            )
        } else {
            WebResourceResponse(
                "text/plain",
                "utf-8",
                204,
                "No Content",
                emptyMap(),
                ByteArrayInputStream(EMPTY_BYTES)
            )
        }
    }

    private fun inferRequestType(
        isMainFrame: Boolean,
        method: String?,
        encodedPath: String?,
        secFetchDest: String?,
        accept: String?,
        requestedWith: String?,
        hasOrigin: Boolean
    ): String {
        if (isMainFrame) return "document"

        if (secFetchDest != null) {
            when {
                secFetchDest.equals("script", ignoreCase = true) -> return "script"
                secFetchDest.equals("style", ignoreCase = true) -> return "stylesheet"
                secFetchDest.equals("image", ignoreCase = true) -> return "image"
                secFetchDest.equals("font", ignoreCase = true) -> return "font"
                secFetchDest.equals("audio", ignoreCase = true) ||
                    secFetchDest.equals("video", ignoreCase = true) -> return "media"
                secFetchDest.equals("iframe", ignoreCase = true) -> return "subdocument"
                secFetchDest.equals("empty", ignoreCase = true) -> return "xmlhttprequest"
                secFetchDest.equals("document", ignoreCase = true) -> return "document"
            }
        }

        val path = encodedPath.orEmpty()
        val acceptHeader = accept.orEmpty()
        return when {
            path.endsWith(".js", ignoreCase = true) ||
                path.endsWith(".mjs", ignoreCase = true) ||
                acceptHeader.contains("javascript", ignoreCase = true) -> "script"
            path.endsWith(".css", ignoreCase = true) ||
                acceptHeader.contains("text/css", ignoreCase = true) -> "stylesheet"
            path.endsWith(".png", ignoreCase = true) ||
                path.endsWith(".jpg", ignoreCase = true) ||
                path.endsWith(".jpeg", ignoreCase = true) ||
                path.endsWith(".gif", ignoreCase = true) ||
                path.endsWith(".webp", ignoreCase = true) ||
                path.endsWith(".svg", ignoreCase = true) ||
                path.endsWith(".ico", ignoreCase = true) ||
                path.endsWith(".avif", ignoreCase = true) ||
                acceptHeader.contains("image/", ignoreCase = true) -> "image"
            path.endsWith(".woff", ignoreCase = true) ||
                path.endsWith(".woff2", ignoreCase = true) ||
                path.endsWith(".ttf", ignoreCase = true) ||
                path.endsWith(".otf", ignoreCase = true) ||
                acceptHeader.contains("font/", ignoreCase = true) -> "font"
            path.endsWith(".mp4", ignoreCase = true) ||
                path.endsWith(".webm", ignoreCase = true) ||
                path.endsWith(".mp3", ignoreCase = true) ||
                acceptHeader.contains("video/", ignoreCase = true) ||
                acceptHeader.contains("audio/", ignoreCase = true) -> "media"
            requestedWith.equals("xmlhttprequest", ignoreCase = true) ||
                acceptHeader.contains("application/json", ignoreCase = true) ||
                method.equals("POST", ignoreCase = true) ||
                hasOrigin -> "xmlhttprequest"
            else -> "other"
        }
    }
}
