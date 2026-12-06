package com.webapp.riddhiramansarkar.com.adblock

import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.webapp.riddhiramansarkar.com.webview.JsAssetLoader
import org.json.JSONObject

/**
 * Installs document-start YouTube player/feed ad pruning and injects adblock cosmetic CSS.
 */
object YouTubeAdBlocker {

    private val YOUTUBE_ORIGINS = setOf("https://*.youtube.com", "https://youtube.com")
    private const val ASSET_AD_BLOCKER = "js/youtube_ad_blocker.js"
    private const val ASSET_COSMETIC_CSS = "js/youtube_cosmetic_css.js"

    fun installDocumentStartHook(webView: WebView) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val script = JsAssetLoader.load(webView.context, ASSET_AD_BLOCKER)
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(
                    webView,
                    script,
                    YOUTUBE_ORIGINS
                )
            }
        }
    }

    fun injectFallbackHookIfNeeded(webView: WebView, url: String?) {
        if (url.isNullOrBlank() || !url.contains("youtube.com", ignoreCase = true)) return
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val script = JsAssetLoader.load(webView.context, ASSET_AD_BLOCKER)
            webView.evaluateJavascript(script, null)
        }
    }

    fun injectCosmeticCss(webView: WebView, css: String) {
        if (css.isBlank()) return
        val quotedCss = JSONObject.quote(css)
        val script = JsAssetLoader.loadWithArgs(
            webView.context,
            ASSET_COSMETIC_CSS,
            mapOf("__WEBAPPS_COSMETIC_CSS__" to quotedCss)
        )
        webView.evaluateJavascript(script, null)
    }
}
