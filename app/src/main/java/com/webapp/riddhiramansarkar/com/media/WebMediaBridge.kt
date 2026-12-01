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
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

data class WebMediaState(
    val isPlaying: Boolean = false,
    val hasMedia: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val icon: Bitmap? = null,
    val isBackgroundKeepAlive: Boolean = false
)

object WebMediaBridge {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ALL_ORIGINS = setOf("*")

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var activeWebView: WebView? = null

    @Volatile
    private var currentSiteName: String = ""

    @Volatile
    private var currentSiteIcon: Bitmap? = null

    @Volatile
    private var permissionRequestCallback: (() -> Unit)? = null

    @Volatile
    private var serviceStarted: Boolean = false

    @Volatile
    private var backgroundKeepEnabled: Boolean = false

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
        appContext = context.applicationContext
        activeWebView = webView
        currentSiteName = siteName
        currentSiteIcon = initialIconBytes?.let {
            BitmapFactory.decodeByteArray(it, 0, it.size)
        }
        backgroundKeepEnabled = keepRunningInBackground
        permissionRequestCallback = onNeedNotificationPermission

        webView.addJavascriptInterface(JsBridge(), "AndroidMediaBridge")
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, MEDIA_MONITOR_JS, ALL_ORIGINS)
            }
        }
        syncBackgroundFlagToWebView(webView, keepRunningInBackground)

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
        if (serviceStarted) {
            currentState = currentState.copy(icon = currentSiteIcon)
            pushStateToService()
        }
    }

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
        ContextCompat.startForegroundService(ctx, intent)
    }

    fun stopService() {
        val ctx = appContext ?: return
        serviceStarted = false
        currentState = WebMediaState()
        ctx.stopService(Intent(ctx, WebMediaPlaybackService::class.java))
    }

    private class JsBridge {
        @JavascriptInterface
        fun onMediaUpdate(
            isPlaying: Boolean,
            title: String?,
            artist: String?,
            positionMs: Long,
            durationMs: Long
        ) {
            val resolvedTitle = title?.trim().takeIf { !it.isNullOrEmpty() }
                ?: currentSiteName.ifBlank { "Playing media" }
            val resolvedArtist = artist?.trim().takeIf { !it.isNullOrEmpty() }
                ?: currentSiteName
            currentState = WebMediaState(
                isPlaying = isPlaying,
                hasMedia = true,
                title = resolvedTitle,
                artist = resolvedArtist,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                icon = currentSiteIcon,
                isBackgroundKeepAlive = backgroundKeepEnabled
            )
            if (isPlaying || serviceStarted || backgroundKeepEnabled) {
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

          if (navigator.mediaSession && navigator.mediaSession.setActionHandler) {
            var origSetHandler = navigator.mediaSession.setActionHandler.bind(navigator.mediaSession);
            navigator.mediaSession.setActionHandler = function(action, handler) {
              handlers[action] = handler;
              return origSetHandler(action, handler);
            };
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
            if (!force && now - lastReportTime < 900) return;
            lastReportTime = now;

            var el = findActiveMedia();
            if (!el) return;

            var meta = (navigator.mediaSession && navigator.mediaSession.metadata) || null;
            var title = (meta && meta.title) || document.title || '';
            var artist = (meta && meta.artist) || location.hostname || '';
            var posMs = isFinite(el.currentTime) ? Math.floor(el.currentTime * 1000) : 0;
            var durMs = (isFinite(el.duration) && el.duration > 0) ? Math.floor(el.duration * 1000) : 0;
            var isPlaying = !el.paused && !el.ended;

            try {
              AndroidMediaBridge.onMediaUpdate(isPlaying, String(title), String(artist), posMs, durMs);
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
