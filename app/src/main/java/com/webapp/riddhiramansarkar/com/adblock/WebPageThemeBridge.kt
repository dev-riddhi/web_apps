package com.webapp.riddhiramansarkar.com.adblock

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.webapp.riddhiramansarkar.com.webview.JsAssetLoader
import java.lang.ref.WeakReference
import java.net.URI
import kotlin.math.pow

/**
 * Provides curated camera/status-bar cutout theme colors for default sites and
 * live DOM/meta theme extraction (`<header>`, `theme-color`, `body`/`html`) for all other websites.
 */
object WebPageThemeBridge {
    private val mainHandler: Handler by lazy {
        Handler(Looper.getMainLooper())
    }
    private val ALL_ORIGINS = setOf("*")

    private data class SiteCameraPalette(
        val lightArgb: Int,
        val darkArgb: Int
    )

    private val YT_PALETTE = SiteCameraPalette(
        lightArgb = 0xFFFFFFFF.toInt(),
        darkArgb = 0xFF0F0F0F.toInt()
    )
    private val YTM_PALETTE = SiteCameraPalette(
        lightArgb = 0xFF030303.toInt(),
        darkArgb = 0xFF030303.toInt()
    )
    private val FB_PALETTE = SiteCameraPalette(
        lightArgb = 0xFFFFFFFF.toInt(),
        darkArgb = 0xFF242526.toInt()
    )
    private val IG_PALETTE = SiteCameraPalette(
        lightArgb = 0xFFFFFFFF.toInt(),
        darkArgb = 0xFF000000.toInt()
    )
    private val X_PALETTE = SiteCameraPalette(
        lightArgb = 0xFFFFFFFF.toInt(),
        darkArgb = 0xFF000000.toInt()
    )

    @Volatile
    private var activeWebViewRef: WeakReference<WebView>? = null

    @Volatile
    private var listener: ((Int?) -> Unit)? = null

    private const val ASSET_PATH = "js/web_page_theme_observer.js"
    private const val REFRESH_ASSET_PATH = "js/web_page_theme_refresh.js"

    @SuppressLint("JavascriptInterface")
    fun attachWebView(
        webView: WebView,
        onThemeColorChanged: (Int?) -> Unit
    ) {
        activeWebViewRef = WeakReference(webView)
        listener = onThemeColorChanged
        webView.addJavascriptInterface(JsBridge(webView), "AndroidThemeBridge")
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val script = JsAssetLoader.load(webView.context, ASSET_PATH)
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, script, ALL_ORIGINS)
            }
        }
    }

    fun refreshThemeColor(webView: WebView) {
        val observerScript = JsAssetLoader.load(webView.context, ASSET_PATH)
        val refreshScript = JsAssetLoader.load(webView.context, REFRESH_ASSET_PATH)
        webView.evaluateJavascript("$observerScript\n$refreshScript", null)
    }

    fun detachWebView(webView: WebView) {
        if (activeWebViewRef?.get() === webView) {
            activeWebViewRef = null
            listener = null
        }
    }

    /**
     * Resolves the camera cutout / status bar background color:
     * - For the 5 default sites (YouTube, YouTube Music, Facebook, Instagram, X), snaps to a
     *   curated light/dark header surface matching the site's active brightness (preventing cutout
     *   flicker during feed scroll).
     * - For all other sites, uses the extracted live theme color from [WebPageThemeBridge] with
     *   fallback to [fallbackArgb].
     */
    fun resolveCameraAreaColorArgb(
        siteUrl: String,
        activePageUrl: String,
        pageThemeColorArgb: Int?,
        isDarkTheme: Boolean,
        fallbackArgb: Int
    ): Int {
        val palette = findDefaultPalette(activePageUrl) ?: findDefaultPalette(siteUrl)
        if (palette != null) {
            // In dark app mode, WebView applies algorithmic darkening to light pages, so keep the
            // site's dark header cutout color even if DOM CSS still reports white.
            val useDarkVariant = isDarkTheme ||
                (pageThemeColorArgb != null && isDarkColor(pageThemeColorArgb))
            return if (useDarkVariant) palette.darkArgb else palette.lightArgb
        }
        val extracted = pageThemeColorArgb ?: return fallbackArgb
        if (isDarkTheme && calculateLuminance(extracted) > 0.75) {
            return fallbackArgb
        }
        return extracted
    }

    private fun findDefaultPalette(rawUrl: String): SiteCameraPalette? {
        if (rawUrl.isBlank()) return null
        val host = runCatching { URI(rawUrl).host?.lowercase() }.getOrNull() ?: return null
        return when {
            host == "music.youtube.com" || host.endsWith(".music.youtube.com") -> YTM_PALETTE
            host == "youtube.com" || host.endsWith(".youtube.com") -> YT_PALETTE
            host == "facebook.com" || host.endsWith(".facebook.com") -> FB_PALETTE
            host == "instagram.com" || host.endsWith(".instagram.com") -> IG_PALETTE
            host == "x.com" || host.endsWith(".x.com") ||
                host == "twitter.com" || host.endsWith(".twitter.com") -> X_PALETTE
            else -> null
        }
    }

    fun isDarkColor(argb: Int): Boolean {
        return calculateLuminance(argb) < 0.5
    }

    private fun calculateLuminance(argb: Int): Double {
        val r = linearizeChannel(((argb ushr 16) and 0xFF) / 255.0)
        val g = linearizeChannel(((argb ushr 8) and 0xFF) / 255.0)
        val b = linearizeChannel((argb and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun linearizeChannel(channel: Double): Double {
        return if (channel <= 0.04045) {
            channel / 12.92
        } else {
            ((channel + 0.055) / 1.055).pow(2.4)
        }
    }

    internal fun parseCssColorToArgb(raw: String?): Int? {
        val text = raw?.trim()?.lowercase() ?: return null
        if (text.isEmpty() || text == "transparent" || text == "none" || text == "inherit") {
            return null
        }
        if (text.startsWith("#")) {
            val hex = text.removePrefix("#")
            return when (hex.length) {
                3 -> {
                    val r = hex[0].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                    val g = hex[1].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                    val b = hex[2].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                    argb(255, r, g, b)
                }
                6 -> {
                    val rgb = hex.toLongOrNull(16) ?: return null
                    (0xFF000000L or rgb).toInt()
                }
                8 -> {
                    val r = hex.substring(0, 2).toIntOrNull(16) ?: return null
                    val g = hex.substring(2, 4).toIntOrNull(16) ?: return null
                    val b = hex.substring(4, 6).toIntOrNull(16) ?: return null
                    val a = hex.substring(6, 8).toIntOrNull(16) ?: return null
                    if (a == 0) null else argb(255, r, g, b)
                }
                else -> null
            }
        }
        if (text.startsWith("rgb(") || text.startsWith("rgba(")) {
            val inner = text.substringAfter('(').substringBeforeLast(')')
            val parts = inner.split(',', '/', ' ').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size < 3) return null
            val r = parts[0].toFloatOrNull()?.toInt()?.coerceIn(0, 255) ?: return null
            val g = parts[1].toFloatOrNull()?.toInt()?.coerceIn(0, 255) ?: return null
            val b = parts[2].toFloatOrNull()?.toInt()?.coerceIn(0, 255) ?: return null
            if (parts.size >= 4) {
                val alpha = parts[3].toFloatOrNull() ?: 1f
                if (alpha <= 0.05f) return null
            }
            return argb(255, r, g, b)
        }
        return null
    }

    private fun argb(a: Int, r: Int, g: Int, b: Int): Int {
        return ((a and 0xFF) shl 24) or
            ((r and 0xFF) shl 16) or
            ((g and 0xFF) shl 8) or
            (b and 0xFF)
    }

    @androidx.annotation.Keep
    private class JsBridge(webView: WebView) {
        private val webViewRef = WeakReference(webView)

        @JavascriptInterface
        fun onThemeColor(cssColor: String?) {
            val parsed = parseCssColorToArgb(cssColor)
            val owner = webViewRef.get() ?: return
            mainHandler.post {
                if (activeWebViewRef?.get() === owner) {
                    listener?.invoke(parsed)
                }
            }
        }
    }
}
