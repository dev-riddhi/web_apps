package com.webapp.riddhiramansarkar.com

import com.webapp.riddhiramansarkar.com.adblock.PrivacyTrackerGuard
import com.webapp.riddhiramansarkar.com.adblock.WebPageThemeBridge
import com.webapp.riddhiramansarkar.com.media.cleanMediaTitle
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.CookieExportEntry
import com.webapp.riddhiramansarkar.com.model.DeviceCpuArch
import com.webapp.riddhiramansarkar.com.model.DeviceMaskProfile
import com.webapp.riddhiramansarkar.com.model.ImportedCookieEntry
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.SiteCookieExporter
import com.webapp.riddhiramansarkar.com.model.SiteKeepRunningMode
import com.webapp.riddhiramansarkar.com.model.buildDefaultSites
import com.webapp.riddhiramansarkar.com.model.computeMissingDefaultSites
import com.webapp.riddhiramansarkar.com.model.findTargetGridPosition
import com.webapp.riddhiramansarkar.com.ui.components.computeFloatingMenuFractions
import com.webapp.riddhiramansarkar.com.ui.components.mapWindowTapToViewLocal
import com.webapp.riddhiramansarkar.com.ui.components.resolveFloatingMenuExpandDirection
import com.webapp.riddhiramansarkar.com.ui.components.resolveFloatingMenuOffsetPx
import com.webapp.riddhiramansarkar.com.ui.view.buildSlotSiteMap
import com.webapp.riddhiramansarkar.com.webview.WebDeviceMask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GridAndSettingsUnitTest {

    @Test
    fun appThemeMode_parsesKnownAndFallbackValues() {
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromStorage("system"))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromStorage("light"))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromStorage("dark"))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromStorage(null))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromStorage("unknown"))
    }

    @Test
    fun findTargetGridPosition_honorsFreeRequestedSlotAndFindsFirstGap() {
        assertEquals(7, findTargetGridPosition(listOf(0, 1), requestedPosition = 7))
        assertEquals(2, findTargetGridPosition(listOf(0, 1, 5), requestedPosition = null))
        assertEquals(1, findTargetGridPosition(listOf(0, 4), requestedPosition = 0))
    }

    @Test
    fun buildSlotSiteMap_preservesSparseSlotsAndResolvesCollisions() {
        val youtube = SavedSiteEntity("youtube", "YouTube", "https://m.youtube.com", 0, "YT", 0xFFE53935)
        val ytm = SavedSiteEntity("youtube_music", "YouTube Music", "https://music.youtube.com", 5, "YTM", 0xFFFF0033)
        val duplicate = SavedSiteEntity("extra", "Extra", "https://example.com", 0, "EX", 0xFF1E88E5)

        val map = buildSlotSiteMap(listOf(youtube, ytm, duplicate))

        assertEquals("youtube", map[0]?.id)
        assertEquals("youtube_music", map[5]?.id)
        assertEquals("extra", map[1]?.id)
    }

    @Test
    fun cleanMediaTitle_stripsSiteSuffixWhilePreservingExactSiteHomeTitle() {
        assertEquals("Lo-Fi Beats", cleanMediaTitle("Lo-Fi Beats - YouTube", "YouTube"))
        assertEquals("Midnight City", cleanMediaTitle("Midnight City - YouTube Music", "YouTube Music"))
        assertEquals("YouTube", cleanMediaTitle("YouTube", "YouTube"))
    }

    @Test
    fun webDeviceMask_buildsLinuxArmv7MobileUserAgentFromWebViewVersion() {
        val sampleAndroidUa =
            "Mozilla/5.0 (Linux; Android 15; Pixel 8 Build/AP3A) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/135.0.7049.38 Mobile Safari/537.36"
        val masked = WebDeviceMask.buildLinuxArmv7MobileUserAgent(sampleAndroidUa)

        assertEquals(
            "Mozilla/5.0 (X11; Ubuntu; Linux armv7l) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Mobile Safari/537.36",
            masked
        )
        assertEquals("135.0.7049.38", WebDeviceMask.extractChromeFullVersion(sampleAndroidUa))
    }

    @Test
    fun mapWindowTapToViewLocal_translatesWindowOffsetIntoWebViewCoordinates() {
        val (x, y) = mapWindowTapToViewLocal(
            tapInWindowX = 950f,
            tapInWindowY = 2180f,
            viewLeftInWindow = 0,
            viewTopInWindow = 96
        )
        assertEquals(950f, x, 0.001f)
        assertEquals(2084f, y, 0.001f)
    }

    @Test
    fun deviceMaskProfileAndCpuArch_parseKnownAndFallbackDefaults() {
        assertEquals(DeviceMaskProfile.LINUX_MOBILE, DeviceMaskProfile.fromStorage(null))
        assertEquals(DeviceMaskProfile.LINUX_MOBILE, DeviceMaskProfile.fromStorage("bad"))
        assertEquals(DeviceMaskProfile.WINDOWS_DESKTOP, DeviceMaskProfile.fromStorage("windows_desktop"))
        assertEquals(DeviceMaskProfile.IPHONE, DeviceMaskProfile.fromStorage("iphone"))

        assertEquals(DeviceCpuArch.ARMV7, DeviceCpuArch.fromStorage(null))
        assertEquals(DeviceCpuArch.ARMV7, DeviceCpuArch.fromStorage("bad"))
        assertEquals(DeviceCpuArch.ARM32, DeviceCpuArch.fromStorage("arm32"))
        assertEquals(DeviceCpuArch.ARMV7, DeviceCpuArch.fromStorage("armv7"))
        assertEquals(DeviceCpuArch.ARMV8, DeviceCpuArch.fromStorage("armv8"))
        assertEquals(DeviceCpuArch.X86_64, DeviceCpuArch.fromStorage("x86_64"))
    }

    @Test
    fun webDeviceMask_resolvesMultipleDeviceProfilesAndCpuArchitectures() {
        val winMobileArm64 = WebDeviceMask.buildResolvedMask(
            profile = DeviceMaskProfile.WINDOWS_MOBILE_PREVIEW,
            cpuArch = DeviceCpuArch.ARM64,
            fullVersion = "135.0.7049.38"
        )
        assertEquals(
            "Mozilla/5.0 (Windows NT 10.0; Win64; arm64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Mobile Safari/537.36",
            winMobileArm64.userAgent
        )
        assertEquals("Windows", winMobileArm64.chPlatform)
        assertEquals("arm", winMobileArm64.chArchitecture)
        assertEquals(64, winMobileArm64.chBitness)
        assertEquals(true, winMobileArm64.chMobile)
        assertEquals(true, winMobileArm64.isMobileViewport)

        val winDesktopX64 = WebDeviceMask.buildResolvedMask(
            profile = DeviceMaskProfile.WINDOWS_DESKTOP,
            cpuArch = DeviceCpuArch.X86_64,
            fullVersion = "135.0.7049.38"
        )
        assertEquals(
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Safari/537.36",
            winDesktopX64.userAgent
        )
        assertEquals("x86", winDesktopX64.chArchitecture)
        assertEquals(64, winDesktopX64.chBitness)
        assertEquals(false, winDesktopX64.chMobile)
        assertEquals("Desktop", winDesktopX64.formFactor)
        assertEquals(false, winDesktopX64.isMobileViewport)

        val macArm64 = WebDeviceMask.buildResolvedMask(
            profile = DeviceMaskProfile.MACOS_DESKTOP,
            cpuArch = DeviceCpuArch.ARM64,
            fullVersion = "135.0.7049.38"
        )
        assertEquals("MacIntel", macArm64.navigatorPlatform)
        assertEquals("macOS", macArm64.chPlatform)
        assertEquals("arm", macArm64.chArchitecture)
        assertEquals(false, macArm64.chMobile)

        val iphoneArm64 = WebDeviceMask.buildResolvedMask(
            profile = DeviceMaskProfile.IPHONE,
            cpuArch = DeviceCpuArch.ARM64,
            fullVersion = "135.0.7049.38"
        )
        assertEquals("iPhone", iphoneArm64.navigatorPlatform)
        assertEquals("iOS", iphoneArm64.chPlatform)
        assertEquals(true, iphoneArm64.chMobile)

        val androidArmv8 = WebDeviceMask.buildResolvedMask(
            profile = DeviceMaskProfile.ANDROID_PHONE,
            cpuArch = DeviceCpuArch.ARMV8,
            fullVersion = "135.0.7049.38"
        )
        assertEquals("Linux armv8l", androidArmv8.navigatorPlatform)
        assertEquals("arm", androidArmv8.chArchitecture)
        assertEquals(64, androidArmv8.chBitness)

        val androidArm32 = WebDeviceMask.buildResolvedMask(
            profile = DeviceMaskProfile.ANDROID_PHONE,
            cpuArch = DeviceCpuArch.ARM32,
            fullVersion = "135.0.7049.38"
        )
        assertEquals("Linux armv7l", androidArm32.navigatorPlatform)
        assertEquals("arm", androidArm32.chArchitecture)
        assertEquals(32, androidArm32.chBitness)
    }

    @Test
    fun defaultSites_includeYouTubeYouTubeMusicFacebookInstagramAndX() {
        val defaults = buildDefaultSites()
        assertEquals(
            listOf("youtube", "youtube_music", "facebook", "instagram", "x"),
            defaults.map { it.id }
        )
        assertEquals(listOf(0, 1, 2, 3, 4), defaults.map { it.position })
    }

    @Test
    fun computeMissingDefaultSites_seedsSocialDefaultsWithoutDuplicatingExistingHostsOrSlots() {
        val existing = listOf(
            SavedSiteEntity("youtube", "YouTube", "https://m.youtube.com", 0, "YT", 0xFFE53935),
            SavedSiteEntity("youtube_music", "YouTube Music", "https://music.youtube.com", 2, "YTM", 0xFFFF0033),
            SavedSiteEntity("custom_tw", "Twitter", "https://twitter.com", 4, "TW", 0xFF1DA1F2)
        )

        val missing = computeMissingDefaultSites(existing)

        assertEquals(listOf("facebook", "instagram"), missing.map { it.id })
        assertEquals(listOf(1, 3), missing.map { it.position })
    }

    @Test
    fun privacyTrackerGuard_blocksTelemetryWhileAllowingCoreSiteTraffic() {
        assertTrue(PrivacyTrackerGuard.isKnownTrackerUrl("https://m.facebook.com/ajax/bz?__a=1"))
        assertTrue(PrivacyTrackerGuard.isKnownTrackerUrl("https://m.facebook.com/logging/falco"))
        assertTrue(PrivacyTrackerGuard.isKnownTrackerUrl("https://www.instagram.com/logging_client_events"))
        assertTrue(PrivacyTrackerGuard.isKnownTrackerUrl("https://connect.facebook.net/en_US/fbevents.js"))
        assertTrue(PrivacyTrackerGuard.isKnownTrackerUrl("https://analytics.x.com/i/jot"))
        assertTrue(PrivacyTrackerGuard.isKnownTrackerUrl("https://www.google-analytics.com/g/collect"))

        assertFalse(PrivacyTrackerGuard.isKnownTrackerUrl("https://m.facebook.com/home.php"))
        assertFalse(PrivacyTrackerGuard.isKnownTrackerUrl("https://www.instagram.com/api/v1/feed/timeline/"))
        assertFalse(PrivacyTrackerGuard.isKnownTrackerUrl("https://x.com/home"))
        assertFalse(PrivacyTrackerGuard.isKnownTrackerUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun webPageThemeBridge_usesCuratedDefaultCutoutColorsAndExtractsCustomSiteColors() {
        val ytDark = WebPageThemeBridge.resolveCameraAreaColorArgb(
            siteUrl = "https://m.youtube.com",
            activePageUrl = "https://m.youtube.com/watch?v=1",
            pageThemeColorArgb = 0xFFFFFFFF.toInt(),
            isDarkTheme = true,
            fallbackArgb = 0xFF123456.toInt()
        )
        assertEquals(0xFF0F0F0F.toInt(), ytDark)

        val ytmAlwaysDark = WebPageThemeBridge.resolveCameraAreaColorArgb(
            siteUrl = "https://music.youtube.com",
            activePageUrl = "https://music.youtube.com/",
            pageThemeColorArgb = 0xFFFFFFFF.toInt(),
            isDarkTheme = false,
            fallbackArgb = 0xFFFFFFFF.toInt()
        )
        assertEquals(0xFF030303.toInt(), ytmAlwaysDark)

        val fbDark = WebPageThemeBridge.resolveCameraAreaColorArgb(
            siteUrl = "https://m.facebook.com",
            activePageUrl = "https://m.facebook.com/",
            pageThemeColorArgb = 0xFF111111.toInt(),
            isDarkTheme = false,
            fallbackArgb = 0xFFFFFFFF.toInt()
        )
        assertEquals(0xFF242526.toInt(), fbDark)

        val customSiteExtracted = WebPageThemeBridge.resolveCameraAreaColorArgb(
            siteUrl = "https://news.ycombinator.com",
            activePageUrl = "https://news.ycombinator.com/",
            pageThemeColorArgb = WebPageThemeBridge.parseCssColorToArgb("#ff6600"),
            isDarkTheme = false,
            fallbackArgb = 0xFFFFFFFF.toInt()
        )
        assertEquals(0xFFFF6600.toInt(), customSiteExtracted)

        val lightPageDarkenedInDarkMode = WebPageThemeBridge.resolveCameraAreaColorArgb(
            siteUrl = "https://example.com",
            activePageUrl = "https://example.com/",
            pageThemeColorArgb = 0xFFFFFFFF.toInt(),
            isDarkTheme = true,
            fallbackArgb = 0xFF121212.toInt()
        )
        assertEquals(0xFF121212.toInt(), lightPageDarkenedInDarkMode)
    }

    @Test
    fun siteCookieExporter_parsesHeaderPreservesEqualsAndBuildsUrlFileName() {
        assertEquals("m.youtube.com.json", SiteCookieExporter.buildExportFileName("https://m.youtube.com/"))
        assertEquals("www.instagram.com.json", SiteCookieExporter.buildExportFileName("https://www.instagram.com"))
        assertEquals("example.com_login.json", SiteCookieExporter.buildExportFileName("http://example.com/login"))

        val parsed = SiteCookieExporter.parseCookieHeader("GPS=1; c_user=10001; xs=abc%3D123==; pref=a=b")
        assertEquals(
            listOf(
                "GPS" to "1",
                "c_user" to "10001",
                "xs" to "abc%3D123==",
                "pref" to "a=b"
            ),
            parsed
        )

        val candidates = SiteCookieExporter.buildCandidateCookieUrls("https://m.facebook.com/home.php")
        assertEquals(
            listOf(
                "https://m.facebook.com/home.php",
                "https://m.facebook.com/",
                "https://facebook.com/",
                "https://www.facebook.com/"
            ),
            candidates
        )

        val json = SiteCookieExporter.buildExportJson(
            siteName = "Facebook",
            siteUrl = "https://m.facebook.com",
            cookies = listOf(
                CookieExportEntry("xs", "abc==123", "m.facebook.com", "/", true)
            ),
            exportedAtIso = "2026-12-02T23:00:00Z"
        )
        assertTrue(json.contains("\"includesHttpOnlyCookies\": true"))
        assertTrue(json.contains("\"siteUrl\": \"https:\\/\\/m.facebook.com\"") || json.contains("\"siteUrl\": \"https://m.facebook.com\""))
        assertTrue(json.contains("\"name\": \"xs\""))
        assertTrue(json.contains("\"value\": \"abc==123\""))
    }

    @Test
    fun siteCookieImporter_parsesExportedAndArrayJsonAndBuildsSetCookieHeaders() {
        val exportedJson = """
            {
              "siteName": "YouTube",
              "siteUrl": "https://m.youtube.com",
              "cookies": [
                { "name": "YSC", "value": "abc==123", "domain": "m.youtube.com", "path": "/", "secure": true, "httpOnlyIncluded": true }
              ]
            }
        """.trimIndent()
        val fromObject = SiteCookieExporter.parseImportCookiesJson(exportedJson, "https://m.youtube.com")!!
        assertEquals(1, fromObject.size)
        assertEquals("YSC", fromObject[0].name)
        assertEquals("abc==123", fromObject[0].value)
        assertEquals(true, fromObject[0].httpOnly)

        val browserArrayJson = """
            [
              { "name": "sessionid", "value": "xyz\"1", "domain": ".instagram.com", "path": "/", "secure": true, "httpOnly": true }
            ]
        """.trimIndent()
        val fromArray = SiteCookieExporter.parseImportCookiesJson(browserArrayJson, "https://www.instagram.com")!!
        assertEquals(1, fromArray.size)
        assertEquals("xyz\"1", fromArray[0].value)
        assertEquals(".instagram.com", fromArray[0].domain)

        val setCookie = SiteCookieExporter.buildSetCookieHeader(
            ImportedCookieEntry("sessionid", "xyz", ".instagram.com", "/", secure = true, httpOnly = true),
            cleanDomain = "instagram.com"
        )
        assertEquals("sessionid=xyz; Path=/; Domain=instagram.com; Secure; HttpOnly", setCookie)
    }

    @Test
    fun floatingMenuPositioning_mapsFractionsAndChoosesExpandDirection() {
        val (x, y) = resolveFloatingMenuOffsetPx(
            containerWidthPx = 1000f,
            containerHeightPx = 2000f,
            triggerSizePx = 100f,
            marginPx = 20f,
            bottomInsetPx = 80f,
            xFraction = 0.25f,
            yFraction = 0.5f
        )
        assertEquals(20f + 0.25f * (1000f - 100f - 40f), x, 0.01f)
        assertEquals(20f + 0.5f * (2000f - 80f - 100f - 40f), y, 0.01f)

        val (rxFrac, ryFrac) = computeFloatingMenuFractions(
            offsetX = x,
            offsetY = y,
            containerWidthPx = 1000f,
            containerHeightPx = 2000f,
            triggerSizePx = 100f,
            marginPx = 20f,
            bottomInsetPx = 80f
        )
        assertEquals(0.25f, rxFrac, 0.001f)
        assertEquals(0.5f, ryFrac, 0.001f)

        assertEquals(false to false, resolveFloatingMenuExpandDirection(120f, 200f, 1000f, 2000f))
        assertEquals(true to true, resolveFloatingMenuExpandDirection(900f, 1800f, 1000f, 2000f))
    }

    @Test
    fun siteKeepRunningMode_defaultsToKeepStateOnHomeAndMapsLegacyFlag() {
        assertEquals(SiteKeepRunningMode.KEEP_STATE_ON_HOME, SiteKeepRunningMode.DEFAULT)
        assertEquals(SiteKeepRunningMode.KEEP_STATE_ON_HOME, SiteKeepRunningMode.fromStorage(null, false))
        assertEquals(
            SiteKeepRunningMode.KEEP_RUNNING_ON_EXIT_OR_LOCK,
            SiteKeepRunningMode.fromStorage(null, legacyKeepInBackground = true)
        )
        assertEquals(SiteKeepRunningMode.OFF, SiteKeepRunningMode.fromStorage("off", true))
        assertEquals(
            SiteKeepRunningMode.KEEP_RUNNING_FOREGROUND_ONLY,
            SiteKeepRunningMode.fromStorage("keep_running_foreground_only", true)
        )
        assertTrue(SiteKeepRunningMode.KEEP_RUNNING_FOREGROUND_ONLY.keepStateOnHome)
        assertFalse(SiteKeepRunningMode.KEEP_RUNNING_FOREGROUND_ONLY.keepRunningOnExitOrLock)
        assertFalse(SiteKeepRunningMode.OFF.keepStateOnHome)
        assertTrue(SiteKeepRunningMode.KEEP_STATE_ON_HOME.keepStateOnHome)
        assertFalse(SiteKeepRunningMode.KEEP_STATE_ON_HOME.keepRunningOnExitOrLock)
        assertTrue(SiteKeepRunningMode.KEEP_RUNNING_ON_EXIT_OR_LOCK.keepRunningOnExitOrLock)
    }

    @Test
    fun siteCookieDeleter_buildsExpiredHeadersForHostAndParentDomain() {
        val headers = SiteCookieExporter.buildDeleteCookieHeaders(
            cookieName = "YSC",
            parentDomain = "youtube.com",
            isSecure = true
        )
        assertTrue(headers.any { it.contains("YSC=; Path=/;") && it.contains("Max-Age=0") })
        assertTrue(headers.any { it.contains("Domain=youtube.com") && it.contains("Secure") })
    }
}
