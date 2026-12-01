package com.webapp.riddhiramansarkar.com.adblock

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import com.webapp.riddhiramansarkar.com.AdBlockEngine

object WebRequestBlocker {

    fun intercept(
        request: WebResourceRequest,
        activePageUrl: String,
        adBlockEnabled: Boolean
    ): WebResourceResponse? {
        if (!adBlockEnabled) return null
        val requestUrl = request.url?.toString() ?: return null
        val scheme = request.url?.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") {
            return null
        }

        val referer = headerIgnoreCase(request.requestHeaders, "Referer")
        val sourceUrl = if (request.isForMainFrame) {
            requestUrl
        } else {
            activePageUrl.ifBlank { referer.orEmpty() }.ifBlank { requestUrl }
        }
        val requestType = inferRequestType(request)

        return if (AdBlockEngine.shouldBlock(requestUrl, sourceUrl, requestType)) {
            WebResourceResponse("text/plain", "utf-8", null)
        } else {
            null
        }
    }

    private fun headerIgnoreCase(headers: Map<String, String>?, name: String): String? {
        if (headers.isNullOrEmpty()) return null
        return headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
    }

    private fun inferRequestType(request: WebResourceRequest): String {
        if (request.isForMainFrame) return "document"

        val headers = request.requestHeaders
        val secFetchDest = headerIgnoreCase(headers, "Sec-Fetch-Dest")?.lowercase()
        when (secFetchDest) {
            "script" -> return "script"
            "style" -> return "stylesheet"
            "image" -> return "image"
            "font" -> return "font"
            "audio", "video" -> return "media"
            "iframe" -> return "subdocument"
            "empty" -> return "xmlhttprequest"
            "document" -> return "document"
        }

        val accept = headerIgnoreCase(headers, "Accept")?.lowercase().orEmpty()
        val path = request.url?.encodedPath?.lowercase().orEmpty()
        val requestedWith = headerIgnoreCase(headers, "X-Requested-With")?.lowercase().orEmpty()

        return when {
            path.endsWith(".js") || path.endsWith(".mjs") || "javascript" in accept -> "script"
            path.endsWith(".css") || "text/css" in accept -> "stylesheet"
            path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
                path.endsWith(".gif") || path.endsWith(".webp") || path.endsWith(".svg") ||
                path.endsWith(".ico") || path.endsWith(".avif") || "image/" in accept -> "image"
            path.endsWith(".woff") || path.endsWith(".woff2") || path.endsWith(".ttf") ||
                path.endsWith(".otf") || "font/" in accept -> "font"
            path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".mp3") ||
                "video/" in accept || "audio/" in accept -> "media"
            requestedWith == "xmlhttprequest" ||
                "application/json" in accept ||
                request.method.equals("POST", ignoreCase = true) ||
                headerIgnoreCase(headers, "Origin") != null -> "xmlhttprequest"
            else -> "other"
        }
    }
}
