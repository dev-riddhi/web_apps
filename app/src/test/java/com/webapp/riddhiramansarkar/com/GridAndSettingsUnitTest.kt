package com.webapp.riddhiramansarkar.com

import com.webapp.riddhiramansarkar.com.media.cleanMediaTitle
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.findTargetGridPosition
import com.webapp.riddhiramansarkar.com.ui.view.WebDeviceMask
import com.webapp.riddhiramansarkar.com.ui.view.buildSlotSiteMap
import org.junit.Assert.assertEquals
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
}
