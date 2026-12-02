package com.webapp.riddhiramansarkar.com.adblock

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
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
    private var activeWebView: WebView? = null

    @Volatile
    private var listener: ((Int?) -> Unit)? = null

    @SuppressLint("JavascriptInterface")
    fun attachWebView(
        webView: WebView,
        onThemeColorChanged: (Int?) -> Unit
    ) {
        activeWebView = webView
        listener = onThemeColorChanged
        webView.addJavascriptInterface(JsBridge(webView), "AndroidThemeBridge")
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, THEME_OBSERVER_JS, ALL_ORIGINS)
            }
        }
    }

    fun refreshThemeColor(webView: WebView) {
        webView.evaluateJavascript(
            "$THEME_OBSERVER_JS; window.__webAppsReportThemeColor && window.__webAppsReportThemeColor();",
            null
        )
    }

    fun detachWebView(webView: WebView) {
        if (activeWebView === webView) {
            activeWebView = null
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
    private class JsBridge(private val webView: WebView) {
        @JavascriptInterface
        fun onThemeColor(cssColor: String?) {
            val parsed = parseCssColorToArgb(cssColor)
            mainHandler.post {
                if (activeWebView === webView) {
                    listener?.invoke(parsed)
                }
            }
        }
    }

    private val THEME_OBSERVER_JS = """
        (function() {
          if (window.__webAppsThemeObserverInstalled) return;
          window.__webAppsThemeObserverInstalled = true;

          var lastSent = null;

          function parseRgb(color) {
            if (!color) return null;
            var c = color.trim().toLowerCase();
            if (!c || c === 'transparent' || c === 'none' || c === 'inherit') return null;
            if (c.indexOf('rgb') === 0) {
              var inner = c.slice(c.indexOf('(') + 1, c.lastIndexOf(')'));
              var parts = inner.split(/[,\s/]+/).filter(Boolean);
              if (parts.length < 3) return null;
              var r = parseFloat(parts[0]);
              var g = parseFloat(parts[1]);
              var b = parseFloat(parts[2]);
              var a = parts.length >= 4 ? parseFloat(parts[3]) : 1;
              if (isNaN(r) || isNaN(g) || isNaN(b) || isNaN(a) || a <= 0.05) return null;
              return { r: r, g: g, b: b, a: Math.min(1, Math.max(0, a)) };
            }
            return null;
          }

          function blendOverBase(fgColor, baseRgb) {
            var fg = parseRgb(fgColor);
            if (!fg) return null;
            if (fg.a >= 0.96 || !baseRgb) {
              return 'rgb(' + Math.round(fg.r) + ',' + Math.round(fg.g) + ',' + Math.round(fg.b) + ')';
            }
            var r = Math.round(fg.r * fg.a + baseRgb.r * (1 - fg.a));
            var g = Math.round(fg.g * fg.a + baseRgb.g * (1 - fg.a));
            var b = Math.round(fg.b * fg.a + baseRgb.b * (1 - fg.a));
            return 'rgb(' + r + ',' + g + ',' + b + ')';
          }

          function resolveBaseRgb() {
            var candidates = [document.body, document.documentElement];
            for (var i = 0; i < candidates.length; i++) {
              if (!candidates[i]) continue;
              var rgb = parseRgb(window.getComputedStyle(candidates[i]).backgroundColor);
              if (rgb && rgb.a >= 0.5) {
                return rgb;
              }
            }
            return null;
          }

          function matchesHeaderShape(el) {
            if (!el || !el.getBoundingClientRect || !window.innerWidth) return false;
            var rect = el.getBoundingClientRect();
            return rect.width >= window.innerWidth * 0.6 &&
              rect.top <= 28 &&
              rect.bottom >= 8 &&
              rect.height >= 24 &&
              rect.height <= 240;
          }

          function sampleTopSurfaceColor(baseRgb) {
            if (!document.elementFromPoint || !window.innerWidth) return '';
            var xs = [
              Math.floor(window.innerWidth * 0.5),
              Math.min(24, Math.floor(window.innerWidth * 0.2)),
              Math.max(window.innerWidth - 24, Math.floor(window.innerWidth * 0.8))
            ];
            var ys = [6, 18];
            for (var yi = 0; yi < ys.length; yi++) {
              for (var xi = 0; xi < xs.length; xi++) {
                var el = document.elementFromPoint(xs[xi], ys[yi]);
                while (el && el !== document.documentElement) {
                  if (matchesHeaderShape(el)) {
                    var bg = window.getComputedStyle(el).backgroundColor;
                    var rgb = parseRgb(bg);
                    if (rgb && rgb.a >= 0.45) {
                      return blendOverBase(bg, baseRgb) || bg;
                    }
                  }
                  el = el.parentElement;
                }
              }
            }

            var headerNodes = document.querySelectorAll('header, [role="banner"], nav');
            for (var h = 0; h < headerNodes.length && h < 8; h++) {
              var node = headerNodes[h];
              if (!matchesHeaderShape(node)) continue;
              var headerBg = window.getComputedStyle(node).backgroundColor;
              var headerRgb = parseRgb(headerBg);
              if (headerRgb && headerRgb.a >= 0.45) {
                return blendOverBase(headerBg, baseRgb) || headerBg;
              }
            }
            return '';
          }

          function readMetaThemeColor() {
            var metas = document.querySelectorAll('meta[name="theme-color"], meta[name="msapplication-TileColor"]');
            for (var i = 0; i < metas.length; i++) {
              var media = metas[i].getAttribute('media');
              if (media && window.matchMedia && !window.matchMedia(media).matches) {
                continue;
              }
              var content = metas[i].getAttribute('content');
              if (content && content.trim() && content.trim().toLowerCase() !== 'transparent') {
                return content.trim();
              }
            }
            return '';
          }

          function detectColor() {
            var baseRgb = resolveBaseRgb();
            var topBg = sampleTopSurfaceColor(baseRgb);
            if (topBg) return topBg;

            var metaColor = readMetaThemeColor();
            if (metaColor) return metaColor;

            if (document.body) {
              var bodyBg = window.getComputedStyle(document.body).backgroundColor;
              var bodyParsed = parseRgb(bodyBg);
              if (bodyParsed && bodyParsed.a >= 0.45) return bodyBg;
            }
            if (document.documentElement) {
              var rootBg = window.getComputedStyle(document.documentElement).backgroundColor;
              var rootParsed = parseRgb(rootBg);
              if (rootParsed && rootParsed.a >= 0.45) return rootBg;
            }
            return '';
          }

          window.__webAppsReportThemeColor = function() {
            if (document.hidden) return;
            var color = detectColor();
            if (color !== lastSent) {
              lastSent = color;
              try {
                AndroidThemeBridge.onThemeColor(color);
              } catch (_) {}
            }
          };

          function scheduleDelayedChecks() {
            window.__webAppsReportThemeColor();
            setTimeout(window.__webAppsReportThemeColor, 250);
            setTimeout(window.__webAppsReportThemeColor, 850);
          }

          function attachObservers() {
            scheduleDelayedChecks();
            if (typeof MutationObserver === 'undefined') return;
            var scheduled = false;
            var schedule = function() {
              if (scheduled || document.hidden) return;
              scheduled = true;
              setTimeout(function() {
                scheduled = false;
                window.__webAppsReportThemeColor();
              }, 140);
            };
            if (document.head) {
              new MutationObserver(schedule).observe(document.head, {
                childList: true,
                subtree: true,
                attributes: true,
                attributeFilter: ['content', 'media']
              });
            }
            if (document.documentElement) {
              new MutationObserver(schedule).observe(document.documentElement, {
                attributes: true,
                attributeFilter: ['style', 'class', 'dark', 'theme', 'data-theme', 'data-color-mode']
              });
            }
            if (document.body) {
              new MutationObserver(schedule).observe(document.body, {
                attributes: true,
                attributeFilter: ['style', 'class', 'dark', 'theme', 'data-theme']
              });
            }
          }

          if (document.readyState === 'loading') {
            document.addEventListener('DOMContentLoaded', attachObservers, { once: true });
          } else {
            attachObservers();
          }
          window.addEventListener('load', scheduleDelayedChecks);
          window.addEventListener('pageshow', scheduleDelayedChecks);
          window.addEventListener('popstate', scheduleDelayedChecks);
          window.addEventListener('hashchange', scheduleDelayedChecks);
          window.addEventListener('yt-navigate-finish', scheduleDelayedChecks);
        })();
    """.trimIndent()
}
