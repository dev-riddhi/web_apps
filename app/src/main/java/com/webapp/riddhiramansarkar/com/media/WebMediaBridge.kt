package com.webapp.riddhiramansarkar.com.media

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.webapp.riddhiramansarkar.com.webview.JsAssetLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL

data class WebMediaState(
    val isPlaying: Boolean = false,
    val hasMedia: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val artworkUrl: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val icon: Bitmap? = null,
    val artwork: Bitmap? = null,
    val isBackgroundKeepAlive: Boolean = false
)

object WebMediaBridge {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ALL_ORIGINS = setOf("*")
    private const val ASSET_PATH = "js/web_media_monitor.js"
    private const val ASSET_SET_BACKGROUND = "js/web_media_set_background.js"
    private const val ASSET_MEDIA_CONTROL = "js/web_media_control.js"
    private const val MAX_ARTWORK_BYTES = 2 * 1024 * 1024
    private const val MAX_ARTWORK_DIM_PX = 256

    @Volatile
    private var appContextRef: WeakReference<Context>? = null

    @Volatile
    private var activeWebViewRef: WeakReference<WebView>? = null

    private fun getAppContext(): Context? = appContextRef?.get()

    private fun getActiveWebView(): WebView? = activeWebViewRef?.get()

    @Volatile
    private var currentSiteName: String = ""

    @Volatile
    private var currentUserAgent: String = "Mozilla/5.0"

    @Volatile
    private var currentPageUrl: String = ""

    @Volatile
    private var currentSiteIcon: Bitmap? = null

    @Volatile
    private var currentTrackKey: String = ""

    @Volatile
    private var currentArtworkUrl: String = ""

    @Volatile
    private var cachedArtworkUrl: String = ""

    @Volatile
    private var cachedArtworkBitmap: Bitmap? = null

    @Volatile
    private var artworkFetchJob: Job? = null

    @Volatile
    private var permissionRequestCallback: (() -> Unit)? = null

    @Volatile
    private var serviceStarted: Boolean = false

    @Volatile
    private var backgroundKeepEnabled: Boolean = false

    @Volatile
    private var lastNotifiedSignature: String = ""

    @Volatile
    var onDirectPlaybackPositionUpdate: ((WebMediaState) -> Unit)? = null

    @Volatile
    var currentState: WebMediaState = WebMediaState()
        private set

    @SuppressLint("JavascriptInterface")
    fun attachWebView(
        context: Context,
        webView: WebView,
        siteName: String,
        initialIconBytes: ByteArray?,
        keepRunningInBackground: Boolean,
        onNeedNotificationPermission: () -> Unit
    ) {
        val currentActive = getActiveWebView()
        val isSameWebView = currentActive === webView
        val preserveOtherBackgroundPlayback = !isSameWebView &&
            currentActive != null &&
            backgroundKeepEnabled &&
            currentState.isPlaying &&
            !keepRunningInBackground

        appContextRef = WeakReference(context.applicationContext)
        webView.addJavascriptInterface(JsBridge(webView), "AndroidMediaBridge")
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val script = JsAssetLoader.load(context, ASSET_PATH)
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, script, ALL_ORIGINS)
            }
        }
        syncBackgroundFlagToWebView(webView, keepRunningInBackground)

        if (preserveOtherBackgroundPlayback) {
            return
        }

        if (!isSameWebView) {
            artworkFetchJob?.cancel()
            currentTrackKey = ""
            currentArtworkUrl = ""
            cachedArtworkUrl = ""
            cachedArtworkBitmap = null
        }
        activeWebViewRef = WeakReference(webView)
        currentSiteName = siteName
        currentUserAgent = webView.settings.userAgentString?.takeIf { it.isNotBlank() } ?: "Mozilla/5.0"
        currentPageUrl = webView.url.orEmpty()
        if (!isSameWebView || currentSiteIcon == null) {
            currentSiteIcon = initialIconBytes?.let {
                BitmapFactory.decodeByteArray(it, 0, it.size)
            }
        }
        backgroundKeepEnabled = keepRunningInBackground
        permissionRequestCallback = onNeedNotificationPermission

        if (keepRunningInBackground) {
            ensureBackgroundKeepAlive()
        }
    }

    fun updateBackgroundKeepSetting(enabled: Boolean, siteName: String, iconBytes: ByteArray?) {
        backgroundKeepEnabled = enabled
        currentSiteName = siteName
        if (currentSiteIcon == null && iconBytes != null) {
            currentSiteIcon = BitmapFactory.decodeByteArray(iconBytes, 0, iconBytes.size)
        }
        getActiveWebView()?.let { syncBackgroundFlagToWebView(it, enabled) }
        if (enabled) {
            ensureBackgroundKeepAlive()
        } else if (!currentState.hasMedia) {
            stopService()
        }
    }

    fun injectFallbackIfNeeded(webView: WebView) {
        val bgScript = JsAssetLoader.loadWithArgs(
            webView.context,
            ASSET_SET_BACKGROUND,
            mapOf("__WEBAPPS_KEEP_BG__" to backgroundKeepEnabled.toString())
        )
        val script = JsAssetLoader.load(webView.context, ASSET_PATH)
        webView.evaluateJavascript("$bgScript\n$script", null)
    }

    private fun syncBackgroundFlagToWebView(webView: WebView, enabled: Boolean) {
        val script = JsAssetLoader.loadWithArgs(
            webView.context,
            ASSET_SET_BACKGROUND,
            mapOf("__WEBAPPS_KEEP_BG__" to enabled.toString())
        )
        mainHandler.post {
            webView.evaluateJavascript(script, null)
        }
    }

    fun updateSiteIcon(bitmap: Bitmap) {
        currentSiteIcon = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        if (serviceStarted && cachedArtworkBitmap == null) {
            currentState = currentState.copy(icon = currentSiteIcon)
            pushStateToService()
        }
    }

    fun isActiveWebView(webView: WebView): Boolean = getActiveWebView() === webView

    fun isActivelyPlaying(): Boolean = currentState.isPlaying

    fun detachWebView(webView: WebView, keepServiceAlive: Boolean) {
        if (getActiveWebView() === webView) {
            if (!keepServiceAlive) {
                activeWebViewRef = null
                permissionRequestCallback = null
                currentSiteIcon = null
                backgroundKeepEnabled = false
                stopService()
            }
        }
    }

    fun dispatchAction(action: String, value: Long = 0L) {
        mainHandler.post {
            val webView = getActiveWebView() ?: return@post
            val safeAction = JSONObject.quote(action.replace("'", ""))
            val script = JsAssetLoader.loadWithArgs(
                webView.context,
                ASSET_MEDIA_CONTROL,
                mapOf(
                    "__WEBAPPS_ACTION__" to safeAction,
                    "__WEBAPPS_VALUE__" to value.toString()
                )
            )
            webView.evaluateJavascript(script, null)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        if (granted && (currentState.isPlaying || backgroundKeepEnabled)) {
            if (currentState.hasMedia) {
                pushStateToService()
            } else if (backgroundKeepEnabled) {
                ensureBackgroundKeepAlive()
            }
        }
    }

    private fun ensureBackgroundKeepAlive() {
        val ctx = getAppContext() ?: return
        if (!hasNotificationPermission(ctx)) {
            mainHandler.post { permissionRequestCallback?.invoke() }
            return
        }
        if (!currentState.hasMedia) {
            currentState = WebMediaState(
                isPlaying = false,
                hasMedia = false,
                title = currentSiteName.ifBlank { "Web App" },
                artist = "Running in background",
                album = currentSiteName,
                icon = currentSiteIcon,
                isBackgroundKeepAlive = true
            )
        }
        pushStateToService()
    }

    private fun pushStateToService() {
        val ctx = getAppContext() ?: return
        if (!hasNotificationPermission(ctx)) {
            mainHandler.post { permissionRequestCallback?.invoke() }
            return
        }
        serviceStarted = true
        val intent = Intent(ctx, WebMediaPlaybackService::class.java).apply {
            action = WebMediaPlaybackService.ACTION_UPDATE
        }
        runCatching {
            ContextCompat.startForegroundService(ctx, intent)
        }.onFailure {
            serviceStarted = false
        }
    }

    fun stopService() {
        val ctx = getAppContext() ?: return
        serviceStarted = false
        lastNotifiedSignature = ""
        artworkFetchJob?.cancel()
        currentTrackKey = ""
        currentArtworkUrl = ""
        cachedArtworkUrl = ""
        cachedArtworkBitmap = null
        currentState = WebMediaState()
        runCatching {
            ctx.stopService(Intent(ctx, WebMediaPlaybackService::class.java))
        }
    }

    private fun handleVerifiedArtworkFromJs(trackKey: String, artworkDataOrUrl: String) {
        val normalized = artworkDataOrUrl.trim()
        if (normalized.isEmpty()) return
        if (trackKey.isNotEmpty() && currentTrackKey.isNotEmpty() && trackKey != currentTrackKey) {
            return
        }

        val candidates = normalized.split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (candidates.isEmpty()) return

        val cacheKey = "$trackKey|$normalized"
        if (cacheKey == cachedArtworkUrl && cachedArtworkBitmap != null) {
            if (currentState.artwork !== cachedArtworkBitmap) {
                currentState = currentState.copy(
                    icon = cachedArtworkBitmap,
                    artwork = cachedArtworkBitmap,
                    artworkUrl = candidates.first()
                )
                lastNotifiedSignature = ""
                if (currentState.isPlaying || serviceStarted || backgroundKeepEnabled) {
                    pushStateToService()
                }
            }
            return
        }
        if (cacheKey == currentArtworkUrl) return

        currentArtworkUrl = cacheKey
        artworkFetchJob?.cancel()
        val referer = currentPageUrl
        val origin = runCatching {
            val u = URL(referer)
            "${u.protocol}://${u.authority}"
        }.getOrNull().orEmpty()
        val userAgent = currentUserAgent
        artworkFetchJob = ioScope.launch {
            var bitmap: Bitmap? = null
            var winningUrl = candidates.first()
            for (candidate in candidates) {
                val decoded = downloadArtworkBitmap(candidate, referer, origin, userAgent)
                if (decoded != null) {
                    bitmap = decoded
                    winningUrl = candidate
                    break
                }
            }
            if (bitmap == null) {
                Log.w("WebMediaBridge", "Failed to decode verified JS artwork: ${normalized.take(120)}")
                if (currentArtworkUrl == cacheKey) {
                    currentArtworkUrl = ""
                }
                if (currentState.isPlaying || serviceStarted || backgroundKeepEnabled) {
                    pushStateToService()
                }
                return@launch
            }
            if (currentArtworkUrl != cacheKey || !currentState.hasMedia) {
                return@launch
            }
            cachedArtworkUrl = cacheKey
            cachedArtworkBitmap = bitmap
            currentState = currentState.copy(
                icon = bitmap,
                artwork = bitmap,
                artworkUrl = winningUrl
            )
            lastNotifiedSignature = ""
            if (currentState.isPlaying || serviceStarted || backgroundKeepEnabled) {
                pushStateToService()
            }
        }
    }

    private fun downloadArtworkBitmap(
        artworkUrl: String,
        referer: String = "",
        origin: String = "",
        userAgent: String = "Mozilla/5.0"
    ): Bitmap? = runCatching {
        val bytes: ByteArray = if (artworkUrl.startsWith("data:image/", ignoreCase = true)) {
            val commaIdx = artworkUrl.indexOf(',')
            if (commaIdx <= 0) return null
            val header = artworkUrl.substring(0, commaIdx)
            val payload = artworkUrl.substring(commaIdx + 1)
            if (header.contains(";base64", ignoreCase = true)) {
                Base64.decode(payload, Base64.DEFAULT)
            } else {
                return null
            }
        } else {
            val connection = (URL(artworkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", userAgent.ifBlank { "Mozilla/5.0" })
                setRequestProperty("Accept", "image/webp,image/png,image/jpeg,*/*")
                if (referer.isNotBlank()) {
                    setRequestProperty("Referer", referer)
                }
                if (origin.isNotBlank()) {
                    setRequestProperty("Origin", origin)
                }
                runCatching { CookieManager.getInstance().getCookie(artworkUrl) }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { setRequestProperty("Cookie", it) }
            }
            try {
                if (connection.responseCode !in 200..299) {
                    Log.w("WebMediaBridge", "Artwork HTTP ${connection.responseCode} for $artworkUrl")
                    return null
                }
                connection.inputStream.use { input ->
                    val buffer = ByteArray(8192)
                    val out = ByteArrayOutputStream()
                    var total = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_ARTWORK_BYTES) return null
                        out.write(buffer, 0, read)
                    }
                    out.toByteArray()
                }
            } finally {
                connection.disconnect()
            }
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val maxSide = maxOf(decoded.width, decoded.height)
        if (maxSide <= MAX_ARTWORK_DIM_PX) {
            decoded
        } else {
            val ratio = MAX_ARTWORK_DIM_PX.toFloat() / maxSide.toFloat()
            val scaled = decoded.scale(
                (decoded.width * ratio).toInt().coerceAtLeast(1),
                (decoded.height * ratio).toInt().coerceAtLeast(1)
            )
            if (scaled !== decoded) decoded.recycle()
            scaled
        }
    }.getOrNull()

    @androidx.annotation.Keep
    private class JsBridge(
        ownerWebView: WebView
    ) {
        private val ownerWebViewRef = WeakReference(ownerWebView)

        @JavascriptInterface
        fun onMediaUpdate(
            isPlaying: Boolean,
            title: String?,
            artist: String?,
            album: String?,
            artworkUrl: String?,
            positionMs: Long,
            durationMs: Long
        ) {
            val ownerWebView = ownerWebViewRef.get() ?: return
            val currentActive = getActiveWebView()
            if (currentActive !== ownerWebView) {
                if (!isPlaying && currentState.isPlaying && backgroundKeepEnabled) {
                    return
                }
                activeWebViewRef = WeakReference(ownerWebView)
            }
            val cleanedTitle = cleanMediaTitle(title, currentSiteName)
                ?: currentSiteName.ifBlank { "Playing media" }
            val resolvedArtist = artist?.trim().takeIf { !it.isNullOrEmpty() }
                ?: currentSiteName.ifBlank { "WebView" }
            val resolvedAlbum = album?.trim().takeIf { !it.isNullOrEmpty() }
                ?: currentSiteName

            val nextTrackKey = "$cleanedTitle|$resolvedArtist"
            if (nextTrackKey != currentTrackKey) {
                currentTrackKey = nextTrackKey
                currentArtworkUrl = ""
                cachedArtworkUrl = ""
                cachedArtworkBitmap = null
                artworkFetchJob?.cancel()
            }

            val verifiedArt = artworkUrl?.trim().orEmpty()
            val cacheKey = if (verifiedArt.isNotEmpty()) "$nextTrackKey|$verifiedArt" else ""
            var resolvedArtwork = when {
                cacheKey.isNotEmpty() && cacheKey == cachedArtworkUrl -> cachedArtworkBitmap
                verifiedArt.isEmpty() && cachedArtworkUrl.startsWith("$nextTrackKey|") -> cachedArtworkBitmap
                else -> null
            }
            if (resolvedArtwork == null &&
                verifiedArt.startsWith("data:image/", ignoreCase = true)
            ) {
                val decoded = downloadArtworkBitmap(verifiedArt)
                if (decoded != null) {
                    currentArtworkUrl = cacheKey
                    cachedArtworkUrl = cacheKey
                    cachedArtworkBitmap = decoded
                    resolvedArtwork = decoded
                }
            }
            val displayIcon = resolvedArtwork ?: currentSiteIcon

            currentState = WebMediaState(
                isPlaying = isPlaying,
                hasMedia = true,
                title = cleanedTitle,
                artist = resolvedArtist,
                album = resolvedAlbum,
                artworkUrl = verifiedArt.ifEmpty {
                    if (resolvedArtwork != null) currentState.artworkUrl else ""
                },
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                icon = displayIcon,
                artwork = resolvedArtwork,
                isBackgroundKeepAlive = backgroundKeepEnabled
            )
            if (verifiedArt.isNotEmpty() && resolvedArtwork == null) {
                handleVerifiedArtworkFromJs(nextTrackKey, verifiedArt)
                return
            }
            val sig = "$isPlaying|$cleanedTitle|$resolvedArtist|$resolvedAlbum|$verifiedArt|${durationMs.coerceAtLeast(0L)}"
            if (serviceStarted && sig == lastNotifiedSignature && onDirectPlaybackPositionUpdate != null) {
                mainHandler.post { onDirectPlaybackPositionUpdate?.invoke(currentState) }
            } else if (isPlaying || serviceStarted || backgroundKeepEnabled) {
                lastNotifiedSignature = sig
                pushStateToService()
            }
        }

        @JavascriptInterface
        fun onArtworkReady(title: String?, artist: String?, artworkDataOrUrl: String?) {
            val ownerWebView = ownerWebViewRef.get() ?: return
            if (getActiveWebView() !== ownerWebView) return
            val cleanedTitle = cleanMediaTitle(title, currentSiteName)
                ?: currentSiteName.ifBlank { "Playing media" }
            val resolvedArtist = artist?.trim().takeIf { !it.isNullOrEmpty() }
                ?: currentSiteName.ifBlank { "WebView" }
            val trackKey = "$cleanedTitle|$resolvedArtist"
            handleVerifiedArtworkFromJs(trackKey, artworkDataOrUrl.orEmpty())
        }
    }
}

internal fun cleanMediaTitle(rawTitle: String?, siteName: String): String? {
    var cleaned = rawTitle?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val suffixes = buildList {
        if (siteName.isNotBlank()) {
            add(" - $siteName")
            add(" | $siteName")
        }
        add(" - YouTube")
        add(" - YouTube Music")
    }
    for (suffix in suffixes) {
        if (cleaned.length > suffix.length && cleaned.endsWith(suffix, ignoreCase = true)) {
            cleaned = cleaned.dropLast(suffix.length).trim()
            break
        }
    }
    return cleaned.takeIf { it.isNotEmpty() }
}
