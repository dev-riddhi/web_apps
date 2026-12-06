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
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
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
    val isBackgroundKeepAlive: Boolean = false
)

object WebMediaBridge {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ALL_ORIGINS = setOf("*")
    private const val MAX_ARTWORK_BYTES = 2 * 1024 * 1024
    private const val MAX_ARTWORK_DIM_PX = 256

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var activeWebView: WebView? = null

    @Volatile
    private var currentSiteName: String = ""

    @Volatile
    private var currentSiteIcon: Bitmap? = null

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
        val isSameWebView = activeWebView === webView
        val preserveOtherBackgroundPlayback = !isSameWebView &&
            activeWebView != null &&
            backgroundKeepEnabled &&
            currentState.isPlaying &&
            !keepRunningInBackground

        appContext = context.applicationContext
        webView.addJavascriptInterface(JsBridge(webView), "AndroidMediaBridge")
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, MEDIA_MONITOR_JS, ALL_ORIGINS)
            }
        }
        syncBackgroundFlagToWebView(webView, keepRunningInBackground)

        if (preserveOtherBackgroundPlayback) {
            return
        }

        if (!isSameWebView) {
            artworkFetchJob?.cancel()
            currentArtworkUrl = ""
            cachedArtworkUrl = ""
            cachedArtworkBitmap = null
        }
        activeWebView = webView
        currentSiteName = siteName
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
        activeWebView?.let { syncBackgroundFlagToWebView(it, enabled) }
        if (enabled) {
            ensureBackgroundKeepAlive()
        } else if (!currentState.hasMedia) {
            stopService()
        }
    }

    fun injectFallbackIfNeeded(webView: WebView) {
        webView.evaluateJavascript(
            "window.__webAppsKeepBackground = $backgroundKeepEnabled;\n$MEDIA_MONITOR_JS",
            null
        )
    }

    private fun syncBackgroundFlagToWebView(webView: WebView, enabled: Boolean) {
        mainHandler.post {
            webView.evaluateJavascript("window.__webAppsKeepBackground = $enabled;", null)
        }
    }

    fun updateSiteIcon(bitmap: Bitmap) {
        currentSiteIcon = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        if (serviceStarted && cachedArtworkBitmap == null) {
            currentState = currentState.copy(icon = currentSiteIcon)
            pushStateToService()
        }
    }

    fun isActiveWebView(webView: WebView): Boolean = activeWebView === webView

    fun isActivelyPlaying(): Boolean = currentState.isPlaying

    fun detachWebView(webView: WebView, keepServiceAlive: Boolean) {
        if (activeWebView === webView) {
            if (!keepServiceAlive) {
                activeWebView = null
                permissionRequestCallback = null
                backgroundKeepEnabled = false
                stopService()
            }
        }
    }

    fun dispatchAction(action: String, value: Long = 0L) {
        mainHandler.post {
            val webView = activeWebView ?: return@post
            val safeAction = action.replace("'", "")
            webView.evaluateJavascript(
                "window.__webAppsMediaControl && window.__webAppsMediaControl('$safeAction', $value);",
                null
            )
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
        val ctx = appContext ?: return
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
        val ctx = appContext ?: return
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
        val ctx = appContext ?: return
        serviceStarted = false
        lastNotifiedSignature = ""
        artworkFetchJob?.cancel()
        currentArtworkUrl = ""
        cachedArtworkUrl = ""
        cachedArtworkBitmap = null
        currentState = WebMediaState()
        runCatching {
            ctx.stopService(Intent(ctx, WebMediaPlaybackService::class.java))
        }
    }

    private fun fetchArtworkIfNeeded(artworkUrl: String) {
        val normalized = artworkUrl.trim()
        if (normalized.isEmpty() || !normalized.startsWith("http", ignoreCase = true)) {
            currentArtworkUrl = ""
            cachedArtworkUrl = ""
            cachedArtworkBitmap = null
            return
        }
        if (normalized == currentArtworkUrl) return

        currentArtworkUrl = normalized
        if (normalized == cachedArtworkUrl && cachedArtworkBitmap != null) return

        artworkFetchJob?.cancel()
        artworkFetchJob = ioScope.launch {
            val bitmap = downloadArtworkBitmap(normalized) ?: return@launch
            if (currentArtworkUrl != normalized || !currentState.hasMedia) return@launch
            cachedArtworkUrl = normalized
            cachedArtworkBitmap = bitmap
            currentState = currentState.copy(icon = bitmap)
            lastNotifiedSignature = ""
            if (currentState.isPlaying || serviceStarted || backgroundKeepEnabled) {
                pushStateToService()
            }
        }
    }

    private fun downloadArtworkBitmap(artworkUrl: String): Bitmap? = runCatching {
        val connection = (URL(artworkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 3000
            readTimeout = 3000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0")
        }
        try {
            if (connection.responseCode !in 200..299) return null
            val bytes = connection.inputStream.use { input ->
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
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    @androidx.annotation.Keep
    private class JsBridge(
        private val ownerWebView: WebView
    ) {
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
            if (activeWebView !== ownerWebView) {
                if (!isPlaying && currentState.isPlaying && backgroundKeepEnabled) {
                    return
                }
                activeWebView = ownerWebView
            }
            val cleanedTitle = cleanMediaTitle(title, currentSiteName)
                ?: currentSiteName.ifBlank { "Playing media" }
            val resolvedArtist = artist?.trim().takeIf { !it.isNullOrEmpty() }
                ?: currentSiteName.ifBlank { "WebView" }
            val resolvedAlbum = album?.trim().takeIf { !it.isNullOrEmpty() }
                ?: currentSiteName

            val normalizedArt = artworkUrl?.trim().orEmpty()
            val artBitmap = if (normalizedArt.isNotEmpty() && normalizedArt == cachedArtworkUrl) {
                cachedArtworkBitmap
            } else {
                null
            } ?: currentSiteIcon

            currentState = WebMediaState(
                isPlaying = isPlaying,
                hasMedia = true,
                title = cleanedTitle,
                artist = resolvedArtist,
                album = resolvedAlbum,
                artworkUrl = normalizedArt,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                icon = artBitmap,
                isBackgroundKeepAlive = backgroundKeepEnabled
            )
            fetchArtworkIfNeeded(normalizedArt)
            val sig = "$isPlaying|$cleanedTitle|$resolvedArtist|$resolvedAlbum|$normalizedArt|${durationMs.coerceAtLeast(0L)}"
            if (serviceStarted && sig == lastNotifiedSignature && onDirectPlaybackPositionUpdate != null) {
                mainHandler.post { onDirectPlaybackPositionUpdate?.invoke(currentState) }
            } else if (isPlaying || serviceStarted || backgroundKeepEnabled) {
                lastNotifiedSignature = sig
                pushStateToService()
            }
        }
    }

    private val MEDIA_MONITOR_JS = """
        (function() {
          if (window.__webAppsMediaMonitorInstalled) return;
          window.__webAppsMediaMonitorInstalled = true;

          var activeMedia = null;
          var handlers = {};
          var lastReportTime = 0;
          var lastSignature = '';
          var polyfillMetadata = null;

          function shouldKeepVisible() {
            return !!window.__webAppsKeepBackground;
          }

          function patchVisibilityProperty(target, prop, value) {
            try {
              var desc = Object.getOwnPropertyDescriptor(target, prop);
              var origGet = desc && desc.get;
              Object.defineProperty(target, prop, {
                configurable: true,
                get: function() {
                  if (shouldKeepVisible()) return value;
                  return origGet ? origGet.call(this) : value;
                }
              });
            } catch (_) {}
          }

          if (typeof Document !== 'undefined' && Document.prototype) {
            patchVisibilityProperty(Document.prototype, 'hidden', false);
            patchVisibilityProperty(Document.prototype, 'visibilityState', 'visible');
            patchVisibilityProperty(Document.prototype, 'webkitHidden', false);
            patchVisibilityProperty(Document.prototype, 'webkitVisibilityState', 'visible');
          }

          var blockedEvents = ['visibilitychange', 'webkitvisibilitychange', 'pagehide', 'freeze'];
          for (var i = 0; i < blockedEvents.length; i++) {
            (function(evtName) {
              document.addEventListener(evtName, function(e) {
                if (shouldKeepVisible()) {
                  e.stopImmediatePropagation();
                }
              }, true);
              window.addEventListener(evtName, function(e) {
                if (shouldKeepVisible()) {
                  e.stopImmediatePropagation();
                }
              }, true);
            })(blockedEvents[i]);
          }

          // Polyfill or hook navigator.mediaSession & window.MediaMetadata because Android WebView
          // omits native MediaSession integration by default.
          if (typeof window.MediaMetadata === 'undefined') {
            window.MediaMetadata = function(init) {
              init = init || {};
              this.title = init.title || '';
              this.artist = init.artist || '';
              this.album = init.album || '';
              this.artwork = Array.isArray(init.artwork) ? init.artwork.slice() : [];
            };
          }

          if (!navigator.mediaSession) {
            var polyfillSession = {
              _metadata: null,
              playbackState: 'none',
              setActionHandler: function(action, handler) {
                if (handler) {
                  handlers[action] = handler;
                } else {
                  delete handlers[action];
                }
              },
              setPositionState: function() {}
            };
            Object.defineProperty(polyfillSession, 'metadata', {
              configurable: true,
              enumerable: true,
              get: function() { return this._metadata; },
              set: function(val) {
                this._metadata = val || null;
                polyfillMetadata = this._metadata;
                setTimeout(function() { report(true); }, 0);
              }
            });
            try {
              Object.defineProperty(navigator, 'mediaSession', {
                configurable: true,
                enumerable: true,
                get: function() { return polyfillSession; }
              });
            } catch (_) {
              try { navigator.mediaSession = polyfillSession; } catch (__) {}
            }
          } else {
            try {
              var msProto = Object.getPrototypeOf(navigator.mediaSession);
              var metaDesc = (msProto && Object.getOwnPropertyDescriptor(msProto, 'metadata')) ||
                             Object.getOwnPropertyDescriptor(navigator.mediaSession, 'metadata');
              if (metaDesc && metaDesc.set && metaDesc.get) {
                Object.defineProperty(navigator.mediaSession, 'metadata', {
                  configurable: true,
                  enumerable: true,
                  get: function() { return metaDesc.get.call(this); },
                  set: function(val) {
                    polyfillMetadata = val || null;
                    metaDesc.set.call(this, val);
                    setTimeout(function() { report(true); }, 0);
                  }
                });
              }
            } catch (_) {}
            if (navigator.mediaSession.setActionHandler) {
              var origSetHandler = navigator.mediaSession.setActionHandler.bind(navigator.mediaSession);
              navigator.mediaSession.setActionHandler = function(action, handler) {
                handlers[action] = handler;
                return origSetHandler(action, handler);
              };
            }
          }

          function firstText(selectors) {
            for (var i = 0; i < selectors.length; i++) {
              var node = document.querySelector(selectors[i]);
              if (node && node.textContent) {
                var txt = node.textContent.trim();
                if (txt) return txt;
              }
            }
            return '';
          }

          function metaContent(selectors) {
            for (var i = 0; i < selectors.length; i++) {
              var node = document.querySelector(selectors[i]);
              var content = node && node.getAttribute('content');
              if (content && content.trim()) return content.trim();
            }
            return '';
          }

          function resolveUrl(raw) {
            if (!raw) return '';
            try {
              return new URL(raw, location.href).href;
            } catch (_) {
              return '';
            }
          }

          function pickBestArtworkUrl(meta, el) {
            if (meta && meta.artwork && meta.artwork.length > 0) {
              var bestSrc = '';
              var bestScore = -1;
              for (var i = 0; i < meta.artwork.length; i++) {
                var art = meta.artwork[i];
                if (!art || !art.src) continue;
                var score = 0;
                if (art.sizes) {
                  var m = String(art.sizes).match(/(\d+)/);
                  if (m) score = parseInt(m[1], 10) || 0;
                }
                if (score >= bestScore) {
                  bestScore = score;
                  bestSrc = art.src;
                }
              }
              var resolved = resolveUrl(bestSrc);
              if (resolved) return resolved;
            }
            if (el && el.poster) {
              var posterUrl = resolveUrl(el.poster);
              if (posterUrl) return posterUrl;
            }
            if (location.hostname.indexOf('youtube.com') !== -1) {
              try {
                var ytThumb = document.querySelector(
                  'ytmusic-player-bar img.image, ytmusic-player-bar img, .ytmusic-player-bar img, ' +
                  'ytm-player-bar img, .player-bar img, img.yt-img-shadow'
                );
                if (ytThumb && ytThumb.src && ytThumb.src.indexOf('http') === 0) {
                  return ytThumb.src;
                }
                var params = new URLSearchParams(location.search);
                var vid = params.get('v');
                if (!vid && location.pathname.indexOf('/shorts/') === 0) {
                  vid = location.pathname.split('/shorts/')[1].split('/')[0];
                }
                if (vid) return 'https://i.ytimg.com/vi/' + vid + '/hqdefault.jpg';
              } catch (_) {}
            }
            return resolveUrl(metaContent(['meta[property="og:image"]', 'meta[name="twitter:image"]']));
          }

          function findActiveMedia() {
            if (activeMedia && document.contains(activeMedia)) {
              return activeMedia;
            }
            var list = document.querySelectorAll('video, audio');
            for (var i = 0; i < list.length; i++) {
              if (!list[i].paused && !list[i].ended) {
                activeMedia = list[i];
                return activeMedia;
              }
            }
            if (list.length > 0) {
              activeMedia = list[0];
              return activeMedia;
            }
            return null;
          }

          function report(force) {
            var now = Date.now();
            if (!force && now - lastReportTime < 1000) return;

            var el = findActiveMedia();
            if (!el) return;

            var meta = (navigator.mediaSession && navigator.mediaSession.metadata) || polyfillMetadata || null;
            var title = (meta && meta.title) ||
              firstText([
                'ytmusic-player-bar .title',
                'ytmusic-player-bar yt-formatted-string.title',
                'ytm-player-bar .title',
                '.player-bar .title',
                '.song-title',
                'ytmusic-player-page .title',
                'ytd-watch-metadata #title h1 yt-formatted-string',
                '.slim-video-information-title',
                'h2.slim-video-information-title',
                '.ytm-slim-video-information-title'
              ]) ||
              metaContent(['meta[property="og:title"]', 'meta[name="title"]']) ||
              document.title || '';

            var artist = (meta && meta.artist) ||
              firstText([
                'ytmusic-player-bar .byline',
                'ytmusic-player-bar .subtitle',
                'ytm-player-bar .byline',
                'ytm-player-bar .subtitle',
                '.player-bar .byline',
                '.player-bar .subtitle',
                'ytmusic-player-page .byline',
                'ytd-watch-metadata ytd-channel-name #text a',
                '.slim-owner-icon-and-title .ytm-owner-name',
                'ytm-slim-owner-renderer .ytm-owner-name',
                '.slim-owner-channel-name'
              ]) ||
              metaContent(['meta[name="author"]']) || '';

            var album = (meta && meta.album) ||
              metaContent(['meta[property="og:site_name"]']) || '';

            var artworkUrl = pickBestArtworkUrl(meta, el);
            var posMs = isFinite(el.currentTime) ? Math.floor(el.currentTime * 1000) : 0;
            var durMs = (isFinite(el.duration) && el.duration > 0) ? Math.floor(el.duration * 1000) : 0;
            var isPlaying = !el.paused && !el.ended;

            lastReportTime = now;
            var sig = [isPlaying, title, artist, album, artworkUrl, durMs].join('|');
            if (!force && sig === lastSignature && !isPlaying) return;
            lastSignature = sig;

            try {
              AndroidMediaBridge.onMediaUpdate(
                isPlaying,
                String(title),
                String(artist),
                String(album),
                String(artworkUrl),
                posMs,
                durMs
              );
            } catch (_) {}
          }

          document.addEventListener('play', function(e) {
            if (e && e.target && (e.target.tagName === 'VIDEO' || e.target.tagName === 'AUDIO')) {
              activeMedia = e.target;
              report(true);
            }
          }, true);

          document.addEventListener('playing', function(e) {
            if (e && e.target && (e.target.tagName === 'VIDEO' || e.target.tagName === 'AUDIO')) {
              activeMedia = e.target;
              report(true);
            }
          }, true);

          document.addEventListener('pause', function(e) {
            if (e && e.target && (e.target.tagName === 'VIDEO' || e.target.tagName === 'AUDIO')) {
              activeMedia = e.target;
              report(true);
            }
          }, true);

          document.addEventListener('loadedmetadata', function(e) {
            if (e && e.target && (e.target.tagName === 'VIDEO' || e.target.tagName === 'AUDIO')) {
              activeMedia = e.target;
              report(true);
            }
          }, true);

          document.addEventListener('durationchange', function(e) {
            if (e && e.target && e.target === activeMedia) {
              report(true);
            }
          }, true);

          document.addEventListener('timeupdate', function(e) {
            if (e && e.target && e.target === activeMedia && !e.target.paused) {
              report(false);
            }
          }, true);

          document.addEventListener('ended', function(e) {
            if (e && e.target === activeMedia) {
              report(true);
            }
          }, true);

          if (typeof MutationObserver !== 'undefined') {
            var observeTitle = function() {
              var titleEl = document.querySelector('title');
              if (!titleEl) return;
              new MutationObserver(function() {
                if (activeMedia) report(true);
              }).observe(titleEl, { childList: true, characterData: true, subtree: true });
            };
            if (document.readyState === 'loading') {
              document.addEventListener('DOMContentLoaded', observeTitle, { once: true });
            } else {
              observeTitle();
            }
          }

          window.__webAppsMediaControl = function(action, value) {
            var el = findActiveMedia();
            if (action === 'play') {
              if (handlers.play) {
                try { handlers.play({ action: 'play' }); } catch (_) {}
              } else if (el) {
                el.play().catch(function() {});
              }
            } else if (action === 'pause') {
              if (handlers.pause) {
                try { handlers.pause({ action: 'pause' }); } catch (_) {}
              } else if (el) {
                el.pause();
              }
            } else if (action === 'toggle') {
              if (el && !el.paused) {
                window.__webAppsMediaControl('pause', 0);
              } else {
                window.__webAppsMediaControl('play', 0);
              }
            } else if (action === 'next') {
              if (handlers.nexttrack) {
                try { handlers.nexttrack({ action: 'nexttrack' }); } catch (_) {}
              } else {
                var nextBtn = document.querySelector('.ytp-next-button, [aria-label*="Next" i], [data-testid="control-button-skip-forward"]');
                if (nextBtn) {
                  nextBtn.click();
                } else if (el && isFinite(el.currentTime)) {
                  el.currentTime = el.currentTime + 15;
                }
              }
            } else if (action === 'previous') {
              if (handlers.previoustrack) {
                try { handlers.previoustrack({ action: 'previoustrack' }); } catch (_) {}
              } else {
                var prevBtn = document.querySelector('.ytp-prev-button, [aria-label*="Previous" i], [data-testid="control-button-skip-back"]');
                if (prevBtn) {
                  prevBtn.click();
                } else if (el && isFinite(el.currentTime)) {
                  el.currentTime = Math.max(0, el.currentTime - 15);
                }
              }
            } else if (action === 'seek') {
              if (el && isFinite(value)) {
                el.currentTime = Math.max(0, value / 1000);
              }
            }
            setTimeout(function() { report(true); }, 150);
          };
        })();
    """.trimIndent()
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
