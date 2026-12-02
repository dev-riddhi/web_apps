package com.webapp.riddhiramansarkar.com.adblock

import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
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

    fun installDocumentStartHook(webView: WebView) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, DOCUMENT_START_JS, ALL_ORIGINS)
            }
        }
    }

    fun injectFallbackIfNeeded(webView: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            webView.evaluateJavascript(DOCUMENT_START_JS, null)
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

    private val DOCUMENT_START_JS = """
        (function() {
          if (window.__webAppsPrivacyGuardInstalled) return;
          window.__webAppsPrivacyGuardInstalled = true;

          var TRACKING_PARAMS = [
            'fbclid', 'gclid', 'dclid', 'yclid', 'mc_cid', 'mc_eid',
            'igsh', 'igshid', 'utm_source', 'utm_medium', 'utm_campaign',
            'utm_term', 'utm_content', 'utm_id'
          ];

          function stripTrackingParams() {
            try {
              if (!window.location || !window.location.search || !window.history || !window.history.replaceState) return;
              var params = new URLSearchParams(window.location.search);
              var changed = false;
              for (var i = 0; i < TRACKING_PARAMS.length; i++) {
                if (params.has(TRACKING_PARAMS[i])) {
                  params.delete(TRACKING_PARAMS[i]);
                  changed = true;
                }
              }
              if (changed) {
                var qs = params.toString();
                var cleanUrl = window.location.pathname + (qs ? '?' + qs : '') + (window.location.hash || '');
                window.history.replaceState(window.history.state, '', cleanUrl);
              }
            } catch (_) {}
          }

          stripTrackingParams();

          var TRACKER_NEEDLES = [
            '/ajax/bz',
            '/logging/falco',
            '/logging_client_events',
            '/api/v1/logging/',
            '/qp/batch_fetch_web/',
            '/i/api/1.1/jot/',
            '/1.1/jot/',
            '/i/jot',
            '/youtubei/v1/log_event',
            '/api/stats/atr',
            'facebook.com/tr',
            'pixel.facebook.com',
            'an.facebook.com',
            'analytics.facebook.com',
            'connect.facebook.net/signals/',
            'fbevents.js',
            'analytics.twitter.com',
            'analytics.x.com',
            'ads-twitter.com',
            'ads-api.x.com',
            'doubleclick.net',
            'google-analytics.com',
            'googletagmanager.com',
            'scorecardresearch.com',
            'hotjar.com',
            'mixpanel.com',
            'segment.io',
            'amplitude.com',
            'clarity.ms'
          ];

          function isTrackerTarget(url) {
            if (!url) return false;
            var s = String(url).toLowerCase();
            for (var i = 0; i < TRACKER_NEEDLES.length; i++) {
              if (s.indexOf(TRACKER_NEEDLES[i]) !== -1) {
                return true;
              }
            }
            return false;
          }

          if (typeof Navigator !== 'undefined' && Navigator.prototype) {
            try {
              Object.defineProperty(Navigator.prototype, 'sendBeacon', {
                configurable: true,
                writable: true,
                value: function() { return true; }
              });
            } catch (_) {}
          }
          try {
            if (navigator) {
              navigator.sendBeacon = function() { return true; };
            }
          } catch (_) {}

          if (typeof window.fetch === 'function') {
            var origFetch = window.fetch;
            window.fetch = function(input, init) {
              try {
                var reqUrl = typeof input === 'string' ? input : (input && input.url ? input.url : '');
                if (isTrackerTarget(reqUrl)) {
                  if (typeof Response === 'function') {
                    return Promise.resolve(new Response('{}', {
                      status: 200,
                      headers: { 'Content-Type': 'application/json' }
                    }));
                  }
                  return Promise.resolve({
                    ok: true,
                    status: 200,
                    json: function() { return Promise.resolve({}); },
                    text: function() { return Promise.resolve('{}'); }
                  });
                }
              } catch (_) {}
              return origFetch.apply(this, arguments);
            };
          }

          if (typeof XMLHttpRequest !== 'undefined' && XMLHttpRequest.prototype) {
            var origOpen = XMLHttpRequest.prototype.open;
            var origSend = XMLHttpRequest.prototype.send;

            XMLHttpRequest.prototype.open = function(method, url) {
              this.__webAppsBlockedTracker = isTrackerTarget(url);
              return origOpen.apply(this, arguments);
            };

            XMLHttpRequest.prototype.send = function() {
              if (this.__webAppsBlockedTracker) {
                var self = this;
                try {
                  Object.defineProperty(self, 'readyState', { configurable: true, value: 4 });
                  Object.defineProperty(self, 'status', { configurable: true, value: 200 });
                  Object.defineProperty(self, 'responseText', { configurable: true, value: '{}' });
                  Object.defineProperty(self, 'response', { configurable: true, value: '{}' });
                } catch (_) {}
                Promise.resolve().then(function() {
                  try {
                    if (typeof self.onreadystatechange === 'function') self.onreadystatechange();
                    self.dispatchEvent(new Event('readystatechange'));
                    if (typeof self.onload === 'function') self.onload();
                    self.dispatchEvent(new Event('load'));
                    if (typeof self.onloadend === 'function') self.onloadend();
                    self.dispatchEvent(new Event('loadend'));
                  } catch (_) {}
                });
                return;
              }
              return origSend.apply(this, arguments);
            };
          }
        })();
    """.trimIndent()
}
