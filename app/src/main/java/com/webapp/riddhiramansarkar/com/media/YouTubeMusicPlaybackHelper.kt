package com.webapp.riddhiramansarkar.com.media

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

data class YouTubeQualityOption(
    val value: String,
    val label: String
)

/**
 * Installs document-start and runtime playback optimizations for YouTube and YouTube Music
 * (`youtube.com`, `music.youtube.com`, `m.youtube.com`):
 * 1. Reads available quality levels from `#movie_player` payload.
 * 2. Force quality cap (default `"off"`, or any available level, falling back to lowest if unavailable).
 * 3. Hide `<video>` compositing while the app is locked or in the background.
 * 4. Force hide `<video>` compositing at all times.
 */
object YouTubeMusicPlaybackHelper {

    private val YT_ORIGINS = setOf("https://*.youtube.com", "https://youtube.com")

    private val _qualitiesBySiteId = MutableStateFlow<Map<String, List<YouTubeQualityOption>>>(emptyMap())
    val qualitiesBySiteId: StateFlow<Map<String, List<YouTubeQualityOption>>> = _qualitiesBySiteId.asStateFlow()

    fun isYouTubeUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: return false
        return host == "youtube.com" || host.endsWith(".youtube.com")
    }

    fun isYouTubeMusicUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: return false
        return host == "music.youtube.com" || host.endsWith(".music.youtube.com")
    }

    @SuppressLint("JavascriptInterface")
    fun attachWebView(webView: WebView, siteId: String) {
        webView.addJavascriptInterface(YtJsBridge(siteId), "AndroidYtPlaybackBridge")
    }

    fun clearSiteQualities(siteId: String) {
        _qualitiesBySiteId.update { it - siteId }
    }

    fun installDocumentStartHook(webView: WebView, settingsStore: AppSettingsStore) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val script = buildFlagsJs(
                forceQuality = settingsStore.getYtForceQuality(),
                hideVideoInBg = settingsStore.getYtMusicHideVideoInBackground(),
                forceHideVideo = settingsStore.getYtForceHideVideo()
            ) + "\n" + DOCUMENT_START_JS
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(
                    webView,
                    script,
                    YT_ORIGINS
                )
            }
        }
    }

    fun injectFallbackIfNeeded(
        webView: WebView,
        url: String?,
        settingsStore: AppSettingsStore
    ) {
        if (!isYouTubeUrl(url)) return
        val flagsJs = buildFlagsJs(
            forceQuality = settingsStore.getYtForceQuality(),
            hideVideoInBg = settingsStore.getYtMusicHideVideoInBackground(),
            forceHideVideo = settingsStore.getYtForceHideVideo()
        )
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            webView.evaluateJavascript("$flagsJs\n$DOCUMENT_START_JS", null)
        } else {
            webView.evaluateJavascript(flagsJs, null)
        }
    }

    fun syncFlags(
        webView: WebView,
        forceQuality: String,
        hideVideoInBg: Boolean,
        forceHideVideo: Boolean
    ) {
        val js = buildFlagsJs(forceQuality, hideVideoInBg, forceHideVideo) +
            "\nwindow.__webAppsApplyYtOptions && window.__webAppsApplyYtOptions();"
        webView.evaluateJavascript(js, null)
    }

    fun refreshAvailableQualities(webView: WebView) {
        webView.evaluateJavascript(
            "window.__webAppsReportYtQualities && window.__webAppsReportYtQualities();",
            null
        )
    }

    fun setAppBackgrounded(webView: WebView, isBackgrounded: Boolean) {
        webView.evaluateJavascript(
            "window.__webAppsSetYtBackgrounded && window.__webAppsSetYtBackgrounded($isBackgrounded);",
            null
        )
    }

    private fun buildFlagsJs(
        forceQuality: String,
        hideVideoInBg: Boolean,
        forceHideVideo: Boolean
    ): String {
        val quotedQuality = JSONObject.quote(forceQuality)
        return """
            window.__webAppsYtForceQuality = $quotedQuality;
            window.__webAppsYtHideVideoInBg = $hideVideoInBg;
            window.__webAppsYtForceHideVideo = $forceHideVideo;
        """.trimIndent()
    }

    @androidx.annotation.Keep
    private class YtJsBridge(
        private val siteId: String
    ) {
        @JavascriptInterface
        fun onAvailableQualities(json: String?) {
            val parsed = parseQualityOptions(json)
            _qualitiesBySiteId.update { current ->
                if (current[siteId] == parsed) current else current + (siteId to parsed)
            }
        }
    }

    internal fun parseQualityOptions(json: String?): List<YouTubeQualityOption> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            val result = ArrayList<YouTubeQualityOption>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val value = obj.optString("value").trim()
                val label = obj.optString("label").trim()
                if (value.isNotEmpty() && !value.equals("auto", ignoreCase = true)) {
                    result.add(YouTubeQualityOption(value = value, label = label.ifEmpty { value }))
                }
            }
            result
        }.getOrDefault(emptyList())
    }

    private val DOCUMENT_START_JS = """
        (function() {
          if (!/(^|\.)youtube\.com$/i.test(location.hostname)) return;
          if (window.__webAppsYtOptInstalled) return;
          window.__webAppsYtOptInstalled = true;

          window.__webAppsYtIsBackgrounded = false;
          var lastQualitiesJson = '';

          var QUALITY_ORDER = {
            tiny: 1,
            small: 2,
            medium: 3,
            large: 4,
            hd720: 5,
            hd1080: 6,
            hd1440: 7,
            hd2160: 8,
            highres: 9
          };

          var QUALITY_LABELS = {
            tiny: '144p',
            small: '240p',
            medium: '360p',
            large: '480p',
            hd720: '720p',
            hd1080: '1080p',
            hd1440: '1440p',
            hd2160: '2160p',
            highres: '4K+'
          };

          function readAvailableQualities(player) {
            if (!player) return [];
            var map = {};
            try {
              if (typeof player.getAvailableQualityData === 'function') {
                var data = player.getAvailableQualityData() || [];
                for (var i = 0; i < data.length; i++) {
                  var item = data[i];
                  if (!item || !item.quality || item.quality === 'auto') continue;
                  var lbl = item.qualityLabel || QUALITY_LABELS[item.quality] || item.quality;
                  map[item.quality] = { value: item.quality, label: String(lbl) };
                }
              }
            } catch (_) {}

            if (Object.keys(map).length === 0) {
              try {
                if (typeof player.getAvailableQualityLevels === 'function') {
                  var levels = player.getAvailableQualityLevels() || [];
                  for (var j = 0; j < levels.length; j++) {
                    var q = levels[j];
                    if (!q || q === 'auto') continue;
                    map[q] = { value: q, label: QUALITY_LABELS[q] || q };
                  }
                }
              } catch (_) {}
            }

            var list = Object.keys(map).map(function(k) { return map[k]; });
            list.sort(function(a, b) {
              var oa = QUALITY_ORDER[a.value] || 99;
              var ob = QUALITY_ORDER[b.value] || 99;
              return oa - ob;
            });
            return list;
          }

          function reportAvailableQualities() {
            var player = document.querySelector('#movie_player, .html5-video-player');
            var list = readAvailableQualities(player);
            var json = JSON.stringify(list);
            if (json !== lastQualitiesJson) {
              lastQualitiesJson = json;
              try {
                if (window.AndroidYtPlaybackBridge && window.AndroidYtPlaybackBridge.onAvailableQualities) {
                  window.AndroidYtPlaybackBridge.onAvailableQualities(json);
                }
              } catch (_) {}
            }
            return { player: player, list: list };
          }

          function applyQualityCap() {
            var info = reportAvailableQualities();
            var player = info.player;
            var list = info.list;
            var q = window.__webAppsYtForceQuality;
            if (!q || q === 'off' || !player) return;

            if (list.length > 0) {
              var found = false;
              for (var i = 0; i < list.length; i++) {
                if (list[i].value === q) {
                  found = true;
                  break;
                }
              }
              if (!found) {
                q = list[0].value;
              }
            }

            try {
              if (typeof player.setPlaybackQualityRange === 'function') {
                player.setPlaybackQualityRange(q, q);
              }
              if (typeof player.setPlaybackQuality === 'function') {
                player.setPlaybackQuality(q);
              }
            } catch (_) {}
          }

          function applyVideoVisibility() {
            var shouldHide = !!window.__webAppsYtForceHideVideo ||
              (!!window.__webAppsYtIsBackgrounded && !!window.__webAppsYtHideVideoInBg);
            var videos = document.querySelectorAll('video');
            for (var i = 0; i < videos.length; i++) {
              if (shouldHide) {
                videos[i].style.setProperty('visibility', 'hidden', 'important');
              } else {
                videos[i].style.removeProperty('visibility');
              }
            }
          }

          window.__webAppsSetYtBackgrounded = function(isBackgrounded) {
            window.__webAppsYtIsBackgrounded = !!isBackgrounded;
            applyVideoVisibility();
          };

          window.__webAppsReportYtQualities = function() {
            lastQualitiesJson = '';
            reportAvailableQualities();
          };

          window.__webAppsApplyYtOptions = function() {
            applyQualityCap();
            applyVideoVisibility();
          };

          document.addEventListener('play', function(e) {
            if (e && e.target && e.target.tagName === 'VIDEO') {
              applyQualityCap();
              applyVideoVisibility();
            }
          }, true);

          document.addEventListener('loadedmetadata', function(e) {
            if (e && e.target && e.target.tagName === 'VIDEO') {
              applyQualityCap();
              applyVideoVisibility();
            }
          }, true);

          document.addEventListener('playing', function(e) {
            if (e && e.target && e.target.tagName === 'VIDEO') {
              applyQualityCap();
              applyVideoVisibility();
            }
          }, true);
        })();
    """.trimIndent()
}
