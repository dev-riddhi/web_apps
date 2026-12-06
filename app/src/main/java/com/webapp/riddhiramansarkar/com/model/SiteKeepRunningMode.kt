package com.webapp.riddhiramansarkar.com.model

/**
 * Three-state lifecycle retention policy per website:
 * - [OFF]: Destroy WebView immediately when exiting to Home.
 * - [KEEP_STATE_ON_HOME]: Keep WebView & page state alive when exiting to Home,
 *   but pause when exiting the app or locking the screen (default).
 * - [KEEP_RUNNING_ON_EXIT_OR_LOCK]: Keep WebView & media playback active even when
 *   exiting the app or locking the phone.
 */
enum class SiteKeepRunningMode(
    val storageValue: String,
    val label: String,
    val subtitle: String,
    val keepStateOnHome: Boolean,
    val keepRunningOnExitOrLock: Boolean
) {
    OFF(
        storageValue = "off",
        label = "Off",
        subtitle = "Close site completely when exiting to Home",
        keepStateOnHome = false,
        keepRunningOnExitOrLock = false
    ),
    KEEP_STATE_ON_HOME(
        storageValue = "keep_state_on_home",
        label = "Keep State on Home",
        subtitle = "Keep page state on Home exit; pause on app exit/lock",
        keepStateOnHome = true,
        keepRunningOnExitOrLock = false
    ),
    KEEP_RUNNING_FOREGROUND_ONLY(
        storageValue = "keep_running_foreground_only",
        label = "Keep Running (Foreground Only)",
        subtitle = "Run only while site is open, app is in foreground, and phone is unlocked; stop media otherwise without moving to app background",
        keepStateOnHome = true,
        keepRunningOnExitOrLock = false
    ),
    KEEP_RUNNING_ON_EXIT_OR_LOCK(
        storageValue = "keep_running_exit_lock",
        label = "Keep Running (Exit / Lock)",
        subtitle = "Keep running on Home exit, app exit, or phone lock",
        keepStateOnHome = true,
        keepRunningOnExitOrLock = true
    );

    companion object {
        val DEFAULT: SiteKeepRunningMode = KEEP_STATE_ON_HOME

        fun fromStorage(raw: String?, legacyKeepInBackground: Boolean = false): SiteKeepRunningMode {
            return entries.firstOrNull { it.storageValue == raw }
                ?: if (legacyKeepInBackground) KEEP_RUNNING_ON_EXIT_OR_LOCK else DEFAULT
        }
    }
}
