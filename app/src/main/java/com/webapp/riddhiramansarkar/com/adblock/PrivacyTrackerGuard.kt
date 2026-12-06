package com.webapp.riddhiramansarkar.com.adblock

import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.webapp.riddhiramansarkar.com.webview.JsAssetLoader
import java.net.URI

/**
 * Strips client-side tracking beacons (`navigator.sendBeacon`), short-circuits
 * first-party Meta/X/YouTube telemetry bursts (`fetch` / `XMLHttpRequest`), and
 * cleans known tracking query parameters (`fbclid`, `igsh`, `utm_*`, etc.).
 */
object PrivacyTrackerGuard {
    private val ALL_ORIGINS = setOf("*")

    private val TRACKER_EXACT_OR_SUBDOMAINS = arrayOf(
        "pixel.facebook.com",
        "an.facebook.com",
        "analytics.facebook.com",
        "analytics.twitter.com",
        "analytics.x.com",
        "ads-twitter.com",
        "ads-api.twitter.com",
        "ads-api.x.com",
        "static.ads-twitter.com",
        "doubleclick.net",
        "googlesyndication.com",
        "google-analytics.com",
        "googletagmanager.com",
        "googletagservices.com",
        "app-measurement.com",
        "scorecardresearch.com",
        "quantserve.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "segment.com",
        "amplitude.com",
        "appsflyer.com",
        "adjust.com",
        "branch.io",
        "clarity.ms",
        "bat.bing.com",
        "analytics.tiktok.com",
        "px.ads.linkedin.com",
        "snap.licdn.com"
    )

    private val META_FIRST_PARTY_TELEMETRY_PATHS = arrayOf(
        "/ajax/bz",
        "/logging/falco",
        "/logging_client_events",
        "/api/v1/logging/",
        "/qp/batch_fetch_web/",
        "/tr/",
        "/tr?"
    )

    private val X_FIRST_PARTY_TELEMETRY_PATHS = arrayOf(
        "/i/api/1.1/jot/",
        "/1.1/jot/",
        "/i/jot"
    )

    private const val ASSET_PATH = "js/privacy_tracker_guard.js"

    fun installDocumentStartHook(webView: WebView) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val script = JsAssetLoader.load(webView.context, ASSET_PATH)
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, script, ALL_ORIGINS)
            }
        }
    }

    fun injectFallbackIfNeeded(webView: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val script = JsAssetLoader.load(webView.context, ASSET_PATH)
            webView.evaluateJavascript(script, null)
        }
    }

    internal fun isKnownTrackerUrl(rawUrl: String): Boolean {
        val parsed = runCatching { URI(rawUrl) }.getOrNull() ?: return false
        val host = parsed.host?.lowercase() ?: return false
        val path = parsed.rawPath?.lowercase().orEmpty()
        val lowerUrl = rawUrl.lowercase()

        for (domain in TRACKER_EXACT_OR_SUBDOMAINS) {
            if (host == domain || host.endsWith(".$domain")) {
                return true
            }
        }

        if (host == "connect.facebook.net" || host.endsWith(".connect.facebook.net")) {
            if (path.contains("fbevents.js") || path.startsWith("/signals/")) {
                return true
            }
        }

        if (host == "facebook.com" || host.endsWith(".facebook.com") ||
            host == "instagram.com" || host.endsWith(".instagram.com")
        ) {
            if (path == "/tr" || path.endsWith("/logging_client_events")) {
                return true
            }
            for (trackerPath in META_FIRST_PARTY_TELEMETRY_PATHS) {
                if (lowerUrl.contains(trackerPath)) {
                    return true
                }
            }
        }

        if (host == "x.com" || host.endsWith(".x.com") ||
            host == "twitter.com" || host.endsWith(".twitter.com")
        ) {
            for (jotPath in X_FIRST_PARTY_TELEMETRY_PATHS) {
                if (path.startsWith(jotPath)) {
                    return true
                }
            }
        }

        if (host == "youtube.com" || host.endsWith(".youtube.com")) {
            if (path.startsWith("/youtubei/v1/log_event") || path.startsWith("/api/stats/atr")) {
                return true
            }
        }

        return false
    }
}
