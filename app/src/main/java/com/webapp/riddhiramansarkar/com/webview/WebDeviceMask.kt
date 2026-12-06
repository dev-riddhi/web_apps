package com.webapp.riddhiramansarkar.com.webview

import android.content.Context
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.webapp.riddhiramansarkar.com.model.DeviceCpuArch
import com.webapp.riddhiramansarkar.com.model.DeviceMaskProfile
import org.json.JSONObject
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

internal data class ResolvedDeviceMask(
    val userAgent: String,
    val navigatorPlatform: String,
    val navigatorOscpu: String,
    val chPlatform: String,
    val chPlatformVersion: String,
    val chArchitecture: String,
    val chBitness: Int,
    val chModel: String,
    val chMobile: Boolean,
    val formFactor: String,
    val isMobileViewport: Boolean
)

/**
 * Masks WebView HTTP headers (`User-Agent`, `Sec-CH-UA-*`), JS `navigator` metadata,
 * and viewport sizing per-site using the configured [DeviceMaskProfile] and [DeviceCpuArch].
 */
object WebDeviceMask {
    private val ALL_ORIGINS = setOf("*")
    private val CHROME_VERSION_REGEX = Regex("""Chrome/(\d+\.\d+\.\d+\.\d+)""")

    @Volatile
    private var cachedFullVersion: String? = null

    private val cachedMasks =
        ConcurrentHashMap<Pair<DeviceMaskProfile, DeviceCpuArch>, Pair<ResolvedDeviceMask, String>>()
    private val scriptHandlers = WeakHashMap<WebView, ScriptHandler>()

    private fun resolveCachedMask(
        context: Context,
        profile: DeviceMaskProfile,
        cpuArch: DeviceCpuArch
    ): Triple<String, ResolvedDeviceMask, String> {
        val fullVersion = cachedFullVersion ?: run {
            val defaultUa = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrDefault("")
            extractChromeFullVersion(defaultUa).also { cachedFullVersion = it }
        }
        val key = profile to cpuArch
        val (resolved, script) = cachedMasks.getOrPut(key) {
            val computed = buildResolvedMask(profile, cpuArch, fullVersion)
            computed to buildMaskScript(computed, fullVersion)
        }
        return Triple(fullVersion, resolved, script)
    }

    fun applyToWebView(
        context: Context,
        webView: WebView,
        profile: DeviceMaskProfile = DeviceMaskProfile.DEFAULT,
        cpuArch: DeviceCpuArch = DeviceCpuArch.DEFAULT
    ) {
        val (fullVersion, resolved, maskScript) = resolveCachedMask(context, profile, cpuArch)

        webView.settings.apply {
            userAgentString = resolved.userAgent
            useWideViewPort = true
            loadWithOverviewMode = !resolved.isMobileViewport
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            runCatching {
                val existing = WebSettingsCompat.getUserAgentMetadata(webView.settings)
                val builder = UserAgentMetadata.Builder(existing)
                    .setPlatform(resolved.chPlatform)
                    .setPlatformVersion(resolved.chPlatformVersion)
                    .setArchitecture(resolved.chArchitecture)
                    .setBitness(resolved.chBitness)
                    .setMobile(resolved.chMobile)
                    .setModel(resolved.chModel)
                    .setWow64(false)
                    .setFullVersion(fullVersion)

                if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA_FORM_FACTORS)) {
                    val webKitFormFactor = when (resolved.formFactor) {
                        "Tablet" -> UserAgentMetadata.FORM_FACTOR_TABLET
                        "Desktop" -> UserAgentMetadata.FORM_FACTOR_DESKTOP
                        else -> UserAgentMetadata.FORM_FACTOR_MOBILE
                    }
                    builder.setFormFactors(listOf(webKitFormFactor))
                }
                WebSettingsCompat.setUserAgentMetadata(webView.settings, builder.build())
            }
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching {
                synchronized(scriptHandlers) {
                    scriptHandlers.remove(webView)?.remove()
                    scriptHandlers[webView] = WebViewCompat.addDocumentStartJavaScript(
                        webView,
                        maskScript,
                        ALL_ORIGINS
                    )
                }
            }
        }
    }

    fun injectFallbackIfNeeded(
        context: Context,
        webView: WebView,
        profile: DeviceMaskProfile = DeviceMaskProfile.DEFAULT,
        cpuArch: DeviceCpuArch = DeviceCpuArch.DEFAULT
    ) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val (_, _, maskScript) = resolveCachedMask(context, profile, cpuArch)
            webView.evaluateJavascript(maskScript, null)
        }
    }

    internal fun extractChromeFullVersion(defaultUa: String): String {
        return CHROME_VERSION_REGEX.find(defaultUa)?.groupValues?.getOrNull(1) ?: "134.0.0.0"
    }

    internal fun buildLinuxArmv7MobileUserAgent(defaultUa: String): String {
        val fullVersion = extractChromeFullVersion(defaultUa)
        return buildResolvedMask(
            profile = DeviceMaskProfile.LINUX_MOBILE,
            cpuArch = DeviceCpuArch.ARMV7,
            fullVersion = fullVersion
        ).userAgent
    }

    internal fun buildResolvedMask(
        profile: DeviceMaskProfile,
        cpuArch: DeviceCpuArch,
        fullVersion: String
    ): ResolvedDeviceMask {
        val majorVersion = fullVersion.substringBefore('.')
        val linuxPlatform = when (cpuArch) {
            DeviceCpuArch.ARM32,
            DeviceCpuArch.ARMV7 -> "Linux armv7l"
            DeviceCpuArch.ARMV8 -> "Linux armv8l"
            DeviceCpuArch.ARM64 -> "Linux aarch64"
            DeviceCpuArch.X86_64 -> "Linux x86_64"
            DeviceCpuArch.X86 -> "Linux i686"
        }
        val windowsOsToken = when (cpuArch) {
            DeviceCpuArch.ARMV8,
            DeviceCpuArch.ARM64 -> "Windows NT 10.0; Win64; arm64"
            DeviceCpuArch.X86_64 -> "Windows NT 10.0; Win64; x64"
            DeviceCpuArch.X86 -> "Windows NT 10.0; Win32; x86"
            DeviceCpuArch.ARM32,
            DeviceCpuArch.ARMV7 -> "Windows NT 10.0; ARM"
        }

        return when (profile) {
            DeviceMaskProfile.LINUX_MOBILE -> ResolvedDeviceMask(
                userAgent = "Mozilla/5.0 (X11; Ubuntu; $linuxPlatform) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/$majorVersion.0.0.0 Mobile Safari/537.36",
                navigatorPlatform = linuxPlatform,
                navigatorOscpu = linuxPlatform,
                chPlatform = "Linux",
                chPlatformVersion = "",
                chArchitecture = cpuArch.chArchitecture,
                chBitness = cpuArch.bitness,
                chModel = "",
                chMobile = true,
                formFactor = "Mobile",
                isMobileViewport = true
            )

            DeviceMaskProfile.LINUX_DESKTOP -> ResolvedDeviceMask(
                userAgent = "Mozilla/5.0 (X11; Ubuntu; $linuxPlatform) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/$majorVersion.0.0.0 Safari/537.36",
                navigatorPlatform = linuxPlatform,
                navigatorOscpu = linuxPlatform,
                chPlatform = "Linux",
                chPlatformVersion = "",
                chArchitecture = cpuArch.chArchitecture,
                chBitness = cpuArch.bitness,
                chModel = "",
                chMobile = false,
                formFactor = "Desktop",
                isMobileViewport = false
            )

            DeviceMaskProfile.ANDROID_PHONE -> ResolvedDeviceMask(
                userAgent = "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/$majorVersion.0.0.0 Mobile Safari/537.36",
                navigatorPlatform = linuxPlatform,
                navigatorOscpu = linuxPlatform,
                chPlatform = "Android",
                chPlatformVersion = "15.0.0",
                chArchitecture = cpuArch.chArchitecture,
                chBitness = cpuArch.bitness,
                chModel = "Pixel 8",
                chMobile = true,
                formFactor = "Mobile",
                isMobileViewport = true
            )

            DeviceMaskProfile.ANDROID_TABLET -> ResolvedDeviceMask(
                userAgent = "Mozilla/5.0 (Linux; Android 15; Pixel Tablet) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/$majorVersion.0.0.0 Safari/537.36",
                navigatorPlatform = linuxPlatform,
                navigatorOscpu = linuxPlatform,
                chPlatform = "Android",
                chPlatformVersion = "15.0.0",
                chArchitecture = cpuArch.chArchitecture,
                chBitness = cpuArch.bitness,
                chModel = "Pixel Tablet",
                chMobile = false,
                formFactor = "Tablet",
                isMobileViewport = false
            )

            DeviceMaskProfile.IPHONE -> ResolvedDeviceMask(
                userAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_3 like Mac OS X) " +
                    "AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/$majorVersion.0.0.0 " +
                    "Mobile/15E148 Safari/604.1",
                navigatorPlatform = "iPhone",
                navigatorOscpu = "iPhone",
                chPlatform = "iOS",
                chPlatformVersion = "18.3.0",
                chArchitecture = cpuArch.chArchitecture,
                chBitness = cpuArch.bitness,
                chModel = "iPhone",
                chMobile = true,
                formFactor = "Mobile",
                isMobileViewport = true
            )

            DeviceMaskProfile.WINDOWS_MOBILE_PREVIEW -> ResolvedDeviceMask(
                userAgent = "Mozilla/5.0 ($windowsOsToken) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/$majorVersion.0.0.0 Mobile Safari/537.36",
                navigatorPlatform = "Win32",
                navigatorOscpu = windowsOsToken,
                chPlatform = "Windows",
                chPlatformVersion = "15.0.0",
                chArchitecture = cpuArch.chArchitecture,
                chBitness = cpuArch.bitness,
                chModel = "",
                chMobile = true,
                formFactor = "Mobile",
                isMobileViewport = true
            )

            DeviceMaskProfile.WINDOWS_DESKTOP -> ResolvedDeviceMask(
                userAgent = "Mozilla/5.0 ($windowsOsToken) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/$majorVersion.0.0.0 Safari/537.36",
                navigatorPlatform = "Win32",
                navigatorOscpu = windowsOsToken,
                chPlatform = "Windows",
                chPlatformVersion = "15.0.0",
                chArchitecture = cpuArch.chArchitecture,
                chBitness = cpuArch.bitness,
                chModel = "",
                chMobile = false,
                formFactor = "Desktop",
                isMobileViewport = false
            )

            DeviceMaskProfile.MACOS_DESKTOP -> ResolvedDeviceMask(
                userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/$majorVersion.0.0.0 Safari/537.36",
                navigatorPlatform = "MacIntel",
                navigatorOscpu = "Intel Mac OS X 10_15_7",
                chPlatform = "macOS",
                chPlatformVersion = "14.7.0",
                chArchitecture = cpuArch.chArchitecture,
                chBitness = cpuArch.bitness,
                chModel = "",
                chMobile = false,
                formFactor = "Desktop",
                isMobileViewport = false
            )
        }
    }

    private fun buildMaskScript(resolved: ResolvedDeviceMask, fullVersion: String): String {
        val majorVersion = fullVersion.substringBefore('.')
        val appVersion = resolved.userAgent.removePrefix("Mozilla/")
        val quotedUa = JSONObject.quote(resolved.userAgent)
        val quotedAppVersion = JSONObject.quote(appVersion)
        val quotedPlatform = JSONObject.quote(resolved.navigatorPlatform)
        val quotedOscpu = JSONObject.quote(resolved.navigatorOscpu)
        val quotedChPlatform = JSONObject.quote(resolved.chPlatform)
        val quotedChPlatformVersion = JSONObject.quote(resolved.chPlatformVersion)
        val quotedChArch = JSONObject.quote(resolved.chArchitecture)
        val quotedChBitness = JSONObject.quote(resolved.chBitness.toString())
        val quotedChModel = JSONObject.quote(resolved.chModel)
        val quotedFormFactor = JSONObject.quote(resolved.formFactor)
        val quotedMajor = JSONObject.quote(majorVersion)
        val quotedFull = JSONObject.quote(fullVersion)
        val mobileLiteral = if (resolved.chMobile) "true" else "false"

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
              defineNavProp('platform', $quotedPlatform);
              defineNavProp('oscpu', $quotedOscpu);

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
                architecture: $quotedChArch,
                bitness: $quotedChBitness,
                brands: brands,
                formFactors: [$quotedFormFactor],
                fullVersionList: fullVersionList,
                mobile: $mobileLiteral,
                model: $quotedChModel,
                platform: $quotedChPlatform,
                platformVersion: $quotedChPlatformVersion,
                uaFullVersion: $quotedFull,
                wow64: false
              };

              var maskedUaData = {
                brands: brands,
                mobile: $mobileLiteral,
                platform: $quotedChPlatform,
                getHighEntropyValues: function(hints) {
                  var out = {
                    brands: brands,
                    mobile: $mobileLiteral,
                    platform: $quotedChPlatform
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
                    mobile: $mobileLiteral,
                    platform: $quotedChPlatform
                  };
                }
              };

              defineNavProp('userAgentData', maskedUaData);
            })();
        """.trimIndent()
    }
}
