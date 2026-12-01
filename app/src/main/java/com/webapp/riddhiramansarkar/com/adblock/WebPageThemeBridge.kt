package com.webapp.riddhiramansarkar.com.adblock

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * Observes webpage `<meta name="theme-color">` and computed root/body background colors in WebView.
 */
object WebPageThemeBridge {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ALL_ORIGINS = setOf("*")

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

    fun isDarkColor(argb: Int): Boolean {
        return ColorUtils.calculateLuminance(argb) < 0.5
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
                    Color(r, g, b, 255).toArgb()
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
                    if (a == 0) null else Color(r, g, b, 255).toArgb()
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
            return Color(r, g, b, 255).toArgb()
        }
        return null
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

          function alphaOf(color) {
            if (!color) return 0;
            var c = color.trim().toLowerCase();
            if (!c || c === 'transparent' || c === 'none' || c === 'inherit') return 0;
            if (c.indexOf('rgba(') === 0 || c.indexOf('hsla(') === 0) {
              var inner = c.slice(c.indexOf('(') + 1, -1);
              var parts = inner.split(/[,\s/]+/).filter(Boolean);
              if (parts.length >= 4) {
                var a = parseFloat(parts[3]);
                return isNaN(a) ? 0 : a;
              }
            }
            return 1;
          }

          function sampleTopSurfaceColor() {
            if (!document.elementFromPoint || !window.innerWidth) return '';
            var xs = [
              Math.floor(window.innerWidth * 0.5),
              Math.min(24, Math.floor(window.innerWidth * 0.2)),
              Math.max(window.innerWidth - 24, Math.floor(window.innerWidth * 0.8))
            ];
            for (var i = 0; i < xs.length; i++) {
              var el = document.elementFromPoint(xs[i], 6);
              while (el && el !== document.documentElement) {
                if (el.getBoundingClientRect) {
                  var rect = el.getBoundingClientRect();
                  if (rect.width >= window.innerWidth * 0.65 && rect.top <= 24 && rect.height >= 24) {
                    var bg = window.getComputedStyle(el).backgroundColor;
                    if (alphaOf(bg) >= 0.75) {
                      return bg;
                    }
                  }
                }
                el = el.parentElement;
              }
            }
            return '';
          }

          function detectColor() {
            var topBg = sampleTopSurfaceColor();
            if (topBg) return topBg;

            if (document.body) {
              var bodyBg = window.getComputedStyle(document.body).backgroundColor;
              if (alphaOf(bodyBg) >= 0.75) return bodyBg;
            }
            if (document.documentElement) {
              var rootBg = window.getComputedStyle(document.documentElement).backgroundColor;
              if (alphaOf(rootBg) >= 0.75) return rootBg;
            }

            var metas = document.querySelectorAll('meta[name="theme-color"]');
            for (var i = 0; i < metas.length; i++) {
              var media = metas[i].getAttribute('media');
              if (media && window.matchMedia && !window.matchMedia(media).matches) {
                continue;
              }
              var content = metas[i].getAttribute('content');
              if (alphaOf(content) > 0.05) {
                return content.trim();
              }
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
            setTimeout(window.__webAppsReportThemeColor, 800);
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
              }, 120);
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
          window.addEventListener('yt-navigate-finish', scheduleDelayedChecks);
        })();
    """.trimIndent()
}
