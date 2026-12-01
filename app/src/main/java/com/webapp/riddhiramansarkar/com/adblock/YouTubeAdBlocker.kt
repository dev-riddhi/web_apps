package com.webapp.riddhiramansarkar.com.adblock

import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

/**
 * Installs document-start YouTube player/feed ad pruning and injects adblock cosmetic CSS.
 */
object YouTubeAdBlocker {

    private val YOUTUBE_ORIGINS = setOf("https://*.youtube.com", "https://youtube.com")

    fun installDocumentStartHook(webView: WebView) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(
                    webView,
                    DOCUMENT_START_JS,
                    YOUTUBE_ORIGINS
                )
            }
        }
    }

    fun injectFallbackHookIfNeeded(webView: WebView, url: String?) {
        if (url.isNullOrBlank() || !url.contains("youtube.com", ignoreCase = true)) return
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            webView.evaluateJavascript(DOCUMENT_START_JS, null)
        }
    }

    fun injectCosmeticCss(webView: WebView, css: String) {
        if (css.isBlank()) return
        val quotedCss = JSONObject.quote(css)
        val js = """
            (function() {
              var styleId = '__adblock_cosmetic_style';
              var el = document.getElementById(styleId);
              if (!el) {
                el = document.createElement('style');
                el.id = styleId;
                (document.head || document.documentElement).appendChild(el);
              }
              el.textContent = $quotedCss;
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private val DOCUMENT_START_JS = """
        (function() {
          if (window.__ytAdBlockerInstalled) return;
          window.__ytAdBlockerInstalled = true;

          var AD_KEYS = [
            'adSlotRenderer',
            'promotedSparklesWebRenderer',
            'promotedSparklesTextSearchRenderer',
            'promotedVideoRenderer',
            'compactPromotedVideoRenderer',
            'displayAdRenderer',
            'bannerPromoRenderer',
            'feedAdRenderer',
            'brandVideoSingletonRenderer',
            'statementBannerRenderer',
            'mealbarPromoRenderer'
          ];

          function isAdItem(item) {
            if (!item || typeof item !== 'object') return false;
            for (var i = 0; i < AD_KEYS.length; i++) {
              if (AD_KEYS[i] in item) return true;
            }
            if (item.richItemRenderer && item.richItemRenderer.content && isAdItem(item.richItemRenderer.content)) {
              return true;
            }
            return false;
          }

          function pruneAds(root) {
            if (!root || typeof root !== 'object') return root;
            var seen = typeof WeakSet !== 'undefined' ? new WeakSet() : null;

            function walk(node, depth) {
              if (!node || typeof node !== 'object' || depth > 14) return;
              if (seen) {
                if (seen.has(node)) return;
                seen.add(node);
              }

              if (Array.isArray(node)) {
                for (var i = node.length - 1; i >= 0; i--) {
                  if (isAdItem(node[i])) {
                    node.splice(i, 1);
                  } else {
                    walk(node[i], depth + 1);
                  }
                }
                return;
              }

              if ('adPlacements' in node) delete node.adPlacements;
              if ('playerAds' in node) delete node.playerAds;
              if ('adSlots' in node) delete node.adSlots;
              if ('adBreakHeartbeatParams' in node) delete node.adBreakHeartbeatParams;
              if (node.auxiliaryUi && node.auxiliaryUi.messageRenderers &&
                  node.auxiliaryUi.messageRenderers.bkaEnforcementMessageViewModel) {
                delete node.auxiliaryUi.messageRenderers.bkaEnforcementMessageViewModel;
              }

              var keys = Object.keys(node);
              for (var k = 0; k < keys.length; k++) {
                var val = node[keys[k]];
                if (val && typeof val === 'object') {
                  walk(val, depth + 1);
                }
              }
            }

            walk(root, 0);
            return root;
          }

          function hookGlobal(prop) {
            var current = window[prop];
            if (current && typeof current === 'object') {
              pruneAds(current);
            }
            try {
              Object.defineProperty(window, prop, {
                configurable: true,
                get: function() { return current; },
                set: function(next) { current = pruneAds(next); }
              });
            } catch (_) {}
          }

          hookGlobal('ytInitialPlayerResponse');
          hookGlobal('ytInitialData');

          var origParse = JSON.parse;
          JSON.parse = function(text, reviver) {
            var parsed = origParse.call(this, text, reviver);
            if (parsed && typeof parsed === 'object') {
              if ('adPlacements' in parsed || 'playerAds' in parsed || 'adSlots' in parsed ||
                  'playerResponse' in parsed || 'responseContext' in parsed || 'contents' in parsed ||
                  'onResponseReceivedEndpoints' in parsed) {
                pruneAds(parsed);
              }
            }
            return parsed;
          };

          if (typeof Response !== 'undefined' && Response.prototype && Response.prototype.json) {
            var origJson = Response.prototype.json;
            Response.prototype.json = function() {
              return origJson.call(this).then(function(data) {
                return pruneAds(data);
              });
            };
          }

          var wasMutedBeforeAd = null;
          setInterval(function() {
            var skipBtn = document.querySelector(
              '.ytp-ad-skip-button, .ytp-skip-ad-button, .ytp-ad-skip-button-modern, .ytp-ad-skip-button-slot button'
            );
            if (skipBtn) {
              skipBtn.click();
            }

            var adPlayer = document.querySelector('.html5-video-player.ad-showing, .html5-video-player.ad-interrupting');
            var video = document.querySelector('.html5-video-player video');
            if (adPlayer && video) {
              if (wasMutedBeforeAd === null) {
                wasMutedBeforeAd = video.muted;
              }
              video.muted = true;
              if (isFinite(video.duration) && video.duration > 0 && video.currentTime < video.duration - 0.1) {
                video.currentTime = video.duration;
              }
            } else if (wasMutedBeforeAd !== null && video) {
              video.muted = wasMutedBeforeAd;
              wasMutedBeforeAd = null;
            }

            var adNodes = document.querySelectorAll(
              'ad-slot-renderer, ytm-promoted-sparkles-web-renderer, ytm-promoted-sparkles-text-search-renderer, ytm-companion-ad-renderer, ytd-ad-slot-renderer, ytd-in-feed-ad-layout-renderer'
            );
            for (var i = 0; i < adNodes.length; i++) {
              adNodes[i].style.setProperty('display', 'none', 'important');
            }
          }, 300);
        })();
    """.trimIndent()
}
