package com.webapp.riddhiramansarkar.com.media

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import com.webapp.riddhiramansarkar.com.webview.JsAssetLoader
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
 * (`youtube.com`, `music.youtube.com`, `m.youtube.com`).
 */
object YouTubeMusicPlaybackHelper {

    private val YT_ORIGINS = setOf("https://*.youtube.com", "https://youtube.com")
    private const val ASSET_PATH = "js/youtube_playback_helper.js"
    private const val ASSET_FLAGS = "js/youtube_playback_flags.js"
    private const val ASSET_APPLY = "js/youtube_playback_apply.js"
    private const val ASSET_REPORT_QUALITIES = "js/youtube_playback_report_qualities.js"
    private const val ASSET_SET_BACKGROUNDED = "js/youtube_playback_set_backgrounded.js"

    private val _qualitiesBySiteId = MutableStateFlow<Map<String, List<YouTubeQualityOption>>>(emptyMap())
    val qualitiesBySiteId: StateFlow<Map<String, List<YouTubeQualityOption>>> = _qualitiesBySiteId.asStateFlow()

    private val _audioStreamInfoBySiteId = MutableStateFlow<Map<String, String>>(emptyMap())
    val audioStreamInfoBySiteId: StateFlow<Map<String, String>> = _audioStreamInfoBySiteId.asStateFlow()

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
        _audioStreamInfoBySiteId.update { it - siteId }
    }

    fun installDocumentStartHook(
        webView: WebView,
        settingsStore: AppSettingsStore,
        initialUrl: String? = null
    ) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val isYtMusic = isYouTubeMusicUrl(initialUrl)
            val script = buildFlagsJs(
                context = webView.context,
                forceQuality = settingsStore.getYtForceQuality(isYtMusic),
                hideVideoInBg = settingsStore.getYtMusicHideVideoInBackground(isYtMusic),
                forceHideVideo = settingsStore.getYtForceHideVideo(isYtMusic)
            ) + "\n" + JsAssetLoader.load(webView.context, ASSET_PATH)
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
        val isYtMusic = isYouTubeMusicUrl(url)
        val flagsJs = buildFlagsJs(
            context = webView.context,
            forceQuality = settingsStore.getYtForceQuality(isYtMusic),
            hideVideoInBg = settingsStore.getYtMusicHideVideoInBackground(isYtMusic),
            forceHideVideo = settingsStore.getYtForceHideVideo(isYtMusic)
        )
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val script = JsAssetLoader.load(webView.context, ASSET_PATH)
            webView.evaluateJavascript("$flagsJs\n$script", null)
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
        val flagsJs = buildFlagsJs(webView.context, forceQuality, hideVideoInBg, forceHideVideo)
        val applyJs = JsAssetLoader.load(webView.context, ASSET_APPLY)
        webView.evaluateJavascript("$flagsJs\n$applyJs", null)
    }

    fun refreshAvailableQualities(webView: WebView) {
        val script = JsAssetLoader.load(webView.context, ASSET_REPORT_QUALITIES)
        webView.evaluateJavascript(script, null)
    }

    fun setAppBackgrounded(webView: WebView, isBackgrounded: Boolean) {
        val script = JsAssetLoader.loadWithArgs(
            webView.context,
            ASSET_SET_BACKGROUNDED,
            mapOf("__WEBAPPS_IS_BACKGROUNDED__" to isBackgrounded.toString())
        )
        webView.evaluateJavascript(script, null)
    }

    private fun buildFlagsJs(
        context: android.content.Context,
        forceQuality: String,
        hideVideoInBg: Boolean,
        forceHideVideo: Boolean
    ): String {
        val quotedQuality = JSONObject.quote(forceQuality)
        return JsAssetLoader.loadWithArgs(
            context,
            ASSET_FLAGS,
            mapOf(
                "__WEBAPPS_YT_FORCE_QUALITY__" to quotedQuality,
                "__WEBAPPS_YT_HIDE_VIDEO_IN_BG__" to hideVideoInBg.toString(),
                "__WEBAPPS_YT_FORCE_HIDE_VIDEO__" to forceHideVideo.toString()
            )
        )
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

        @JavascriptInterface
        fun onAudioStreamInfo(summary: String?) {
            val cleaned = summary?.trim().orEmpty()
            _audioStreamInfoBySiteId.update { current ->
                if (current[siteId] == cleaned) current else current + (siteId to cleaned)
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
}
