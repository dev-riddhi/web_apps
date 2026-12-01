package com.webapp.riddhiramansarkar.com.ui.view

import android.content.Context
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

/**
 * Masks WebView HTTP headers (`User-Agent`, `Sec-CH-UA-*`) and JS `navigator` metadata
 * as Linux (Ubuntu Touch) on an ARMv7 (`armv7l`) CPU while requesting mobile site layouts.
 */
object WebDeviceMask {
    private val ALL_ORIGINS = setOf("*")
    private val CHROME_VERSION_REGEX = Regex("""Chrome/(\d+\.\d+\.\d+\.\d+)""")

    @Volatile
    private var cachedFullVersion: String? = null

    @Volatile
    private var cachedMaskedUa: String? = null

    @Volatile
    private var cachedMaskScript: String? = null

    private fun ensureMaskValues(context: Context): Triple<String, String, String> {
        val full = cachedFullVersion
        val ua = cachedMaskedUa
        val script = cachedMaskScript
        if (full != null && ua != null && script != null) {
            return Triple(full, ua, script)
        }
        val defaultUa = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrDefault("")
        val computedFull = extractChromeFullVersion(defaultUa)
        val computedUa = buildLinuxArmv7MobileUserAgent(defaultUa)
        val computedScript = buildMaskScript(computedUa, computedFull)
        cachedFullVersion = computedFull
        cachedMaskedUa = computedUa
        cachedMaskScript = computedScript
        return Triple(computedFull, computedUa, computedScript)
    }

    fun applyToWebView(context: Context, webView: WebView) {
        val (fullVersion, maskedUa, maskScript) = ensureMaskValues(context)

        webView.settings.apply {
            userAgentString = maskedUa
            useWideViewPort = true
            loadWithOverviewMode = false
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            runCatching {
                val existing = WebSettingsCompat.getUserAgentMetadata(webView.settings)
                val builder = UserAgentMetadata.Builder(existing)
                    .setPlatform("Linux")
                    .setPlatformVersion("")
                    .setArchitecture("arm")
                    .setBitness(32)
                    .setMobile(true)
                    .setModel("")
                    .setWow64(false)
                    .setFullVersion(fullVersion)

                if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA_FORM_FACTORS)) {
                    builder.setFormFactors(listOf(UserAgentMetadata.FORM_FACTOR_MOBILE))
                }
                WebSettingsCompat.setUserAgentMetadata(webView.settings, builder.build())
            }
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, maskScript, ALL_ORIGINS)
            }
        }
    }

    fun injectFallbackIfNeeded(context: Context, webView: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val (_, _, maskScript) = ensureMaskValues(context)
            webView.evaluateJavascript(maskScript, null)
        }
    }

    internal fun extractChromeFullVersion(defaultUa: String): String {
        return CHROME_VERSION_REGEX.find(defaultUa)?.groupValues?.getOrNull(1) ?: "134.0.0.0"
    }

    internal fun buildLinuxArmv7MobileUserAgent(defaultUa: String): String {
        val fullVersion = extractChromeFullVersion(defaultUa)
        val majorVersion = fullVersion.substringBefore('.')
        return "Mozilla/5.0 (X11; Ubuntu; Linux armv7l) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/$majorVersion.0.0.0 Mobile Safari/537.36"
    }

    private fun buildMaskScript(maskedUa: String, fullVersion: String): String {
        val majorVersion = fullVersion.substringBefore('.')
        val appVersion = maskedUa.removePrefix("Mozilla/")
        val quotedUa = JSONObject.quote(maskedUa)
        val quotedAppVersion = JSONObject.quote(appVersion)
        val quotedMajor = JSONObject.quote(majorVersion)
        val quotedFull = JSONObject.quote(fullVersion)

        return """
            (function() {
              if (window.__webAppsDeviceMaskInstalled) return;
              window.__webAppsDeviceMaskInstalled = true;

              function defineNavProp(prop, value) {
                try {
                  Object.defineProperty(Navigator.prototype, prop, {
                    configurable: true,
                    enumerable: true,
                    get: function() { return value; }
                  });
                } catch (_) {
                  try {
                    Object.defineProperty(navigator, prop, {
                      configurable: true,
                      enumerable: true,
                      get: function() { return value; }
                    });
                  } catch (__) {}
                }
              }

              defineNavProp('userAgent', $quotedUa);
              defineNavProp('appVersion', $quotedAppVersion);
              defineNavProp('platform', 'Linux armv7l');
              defineNavProp('oscpu', 'Linux armv7l');

              var brands = [
                { brand: 'Chromium', version: $quotedMajor },
                { brand: 'Google Chrome', version: $quotedMajor },
                { brand: 'Not:A-Brand', version: '24' }
              ];
              var fullVersionList = [
                { brand: 'Chromium', version: $quotedFull },
                { brand: 'Google Chrome', version: $quotedFull },
                { brand: 'Not:A-Brand', version: '24.0.0.0' }
              ];
              var highEntropy = {
                architecture: 'arm',
                bitness: '32',
                brands: brands,
                formFactors: ['Mobile'],
                fullVersionList: fullVersionList,
                mobile: true,
                model: '',
                platform: 'Linux',
                platformVersion: '',
                uaFullVersion: $quotedFull,
                wow64: false
              };

              var maskedUaData = {
                brands: brands,
                mobile: true,
                platform: 'Linux',
                getHighEntropyValues: function(hints) {
                  var out = {
                    brands: brands,
                    mobile: true,
                    platform: 'Linux'
                  };
                  if (Array.isArray(hints)) {
                    for (var i = 0; i < hints.length; i++) {
                      var key = hints[i];
                      if (Object.prototype.hasOwnProperty.call(highEntropy, key)) {
                        out[key] = highEntropy[key];
                      }
                    }
                  }
                  return Promise.resolve(out);
                },
                toJSON: function() {
                  return {
                    brands: brands,
                    mobile: true,
                    platform: 'Linux'
                  };
                }
              };

              defineNavProp('userAgentData', maskedUaData);
            })();
        """.trimIndent()
    }
}
