package com.webapp.riddhiramansarkar.com.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.webapp.riddhiramansarkar.com.MainActivity
import com.webapp.riddhiramansarkar.com.webview.BackgroundWebViewPool

class WebMediaPlaybackService : Service() {

    companion object {
        const val CHANNEL_ID = "web_media_playback"
        const val NOTIFICATION_ID = 4101

        const val ACTION_UPDATE = "com.webapp.riddhiramansarkar.com.MEDIA_UPDATE"
        const val ACTION_PLAY_PAUSE = "com.webapp.riddhiramansarkar.com.MEDIA_PLAY_PAUSE"
        const val ACTION_NEXT = "com.webapp.riddhiramansarkar.com.MEDIA_NEXT"
        const val ACTION_PREVIOUS = "com.webapp.riddhiramansarkar.com.MEDIA_PREVIOUS"
        const val ACTION_OUTPUT = "com.webapp.riddhiramansarkar.com.MEDIA_OUTPUT"
        const val ACTION_STOP = "com.webapp.riddhiramansarkar.com.MEDIA_STOP"
    }

    private lateinit var mediaSession: MediaSessionCompat
    private lateinit var notificationManager: NotificationManager
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var foregroundStarted: Boolean = false

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NotificationManager::class.java)
        val powerManager = getSystemService(PowerManager::class.java)
        wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "WebApps:BackgroundPlaybackLock"
        )?.apply {
            setReferenceCounted(false)
        }
        val wifiManager = applicationContext.getSystemService(WifiManager::class.java)
        val wifiMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            @Suppress("DEPRECATION")
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
        wifiLock = wifiManager?.createWifiLock(wifiMode, "WebApps:BackgroundWifiLock")?.apply {
            setReferenceCounted(false)
        }
        ensureChannel()

        mediaSession = createMediaSession()
        WebMediaBridge.onDirectPlaybackPositionUpdate = { state ->
            if (::mediaSession.isInitialized) {
                updatePlaybackStateOnly(state)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
            WebMediaBridge.dispatchAction("pause")
            WebMediaBridge.stopService()
            foregroundStarted = false
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return START_NOT_STICKY
        }

        when (action) {
            ACTION_PLAY_PAUSE -> WebMediaBridge.dispatchAction("toggle")
            ACTION_NEXT -> WebMediaBridge.dispatchAction("next")
            ACTION_PREVIOUS -> WebMediaBridge.dispatchAction("previous")
            ACTION_OUTPUT -> openAudioOutputSwitcher()
        }

        val state = WebMediaBridge.currentState
        updateWakeAndAudioFocus(state)
        updateSession(state)
        val notification = buildNotification(state)
        postOrStartForegroundNotification(notification)
        return START_NOT_STICKY
    }

    private fun postOrStartForegroundNotification(notification: Notification) {
        if (foregroundStarted) {
            runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
        } else {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                foregroundStarted = true
            }.onFailure {
                stopSelf()
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        WebMediaBridge.dispatchAction("pause")
        BackgroundWebViewPool.destroyAll()
        WebMediaBridge.stopService()
        releaseWakeAndAudioFocus()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        WebMediaBridge.onDirectPlaybackPositionUpdate = null
        foregroundStarted = false
        releaseWakeAndAudioFocus()
        mediaSession.isActive = false
        mediaSession.release()
        super.onDestroy()
    }

    private fun updateWakeAndAudioFocus(state: WebMediaState) {
        if (state.isPlaying) {
            if (wakeLock?.isHeld == false) {
                runCatching { wakeLock?.acquire(4 * 60 * 60 * 1000L) }
            }
            if (wifiLock?.isHeld == false) {
                runCatching { wifiLock?.acquire() }
            }
        } else {
            releaseWakeAndAudioFocus()
        }
    }

    private fun releaseWakeAndAudioFocus() {
        if (wakeLock?.isHeld == true) {
            runCatching { wakeLock?.release() }
        }
        if (wifiLock?.isHeld == true) {
            runCatching { wifiLock?.release() }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createMediaSession(): MediaSessionCompat =
        MediaSessionCompat(this, "WebAppsMediaSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() = WebMediaBridge.dispatchAction("play")
                override fun onPause() = WebMediaBridge.dispatchAction("pause")
                override fun onSkipToNext() = WebMediaBridge.dispatchAction("next")
                override fun onSkipToPrevious() = WebMediaBridge.dispatchAction("previous")
                override fun onSeekTo(pos: Long) = WebMediaBridge.dispatchAction("seek", pos)
                override fun onStop() {
                    WebMediaBridge.dispatchAction("pause")
                    stopSelf()
                }
            })
            isActive = true
        }

    private fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Media Playback",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Controls for audio and video playing in WebView"
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun updateSession(state: WebMediaState) {
        val hasRealArtwork = state.artwork != null
        val mediaId = "${state.title}|${state.artist}|${if (hasRealArtwork) state.artworkUrl.ifBlank { "art" } else "pending"}"
        val metadataBuilder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, mediaId)
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, state.title.ifBlank { "Web Media" })
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, state.artist)
        if (state.album.isNotBlank()) {
            metadataBuilder.putString(MediaMetadataCompat.METADATA_KEY_ALBUM, state.album)
        }
        if (state.durationMs > 0L) {
            metadataBuilder.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, state.durationMs)
        }
        val sessionArt = state.artwork ?: state.icon
        if (sessionArt != null) {
            metadataBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ART, sessionArt)
            metadataBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, sessionArt)
            metadataBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, sessionArt)
        }
        mediaSession.setMetadata(metadataBuilder.build())
        updatePlaybackStateOnly(state)
    }

    private fun updatePlaybackStateOnly(state: WebMediaState) {
        val playbackState = PlaybackStateCompat.Builder()
            .setActions(
                PlaybackStateCompat.ACTION_PLAY or
                    PlaybackStateCompat.ACTION_PAUSE or
                    PlaybackStateCompat.ACTION_PLAY_PAUSE or
                    PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                    PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                    PlaybackStateCompat.ACTION_SEEK_TO or
                    PlaybackStateCompat.ACTION_STOP
            )
            .setState(
                if (state.isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                state.positionMs,
                if (state.isPlaying) 1f else 0f
            )
            .build()
        mediaSession.setPlaybackState(playbackState)
    }

    private fun buildNotification(state: WebMediaState): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (!state.hasMedia && state.isBackgroundKeepAlive) {
            val stopIntent = serviceActionPendingIntent(ACTION_STOP, 5)
            return NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setLargeIcon(state.icon)
                .setContentTitle(state.title.ifBlank { "Web App" })
                .setContentText("Running in background")
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
                .build()
        }

        val prevIntent = serviceActionPendingIntent(ACTION_PREVIOUS, 1)
        val playPauseIntent = serviceActionPendingIntent(ACTION_PLAY_PAUSE, 2)
        val nextIntent = serviceActionPendingIntent(ACTION_NEXT, 3)
        val outputIntent = serviceActionPendingIntent(ACTION_OUTPUT, 4)

        val playPauseIcon = if (state.isPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        val playPauseLabel = if (state.isPlaying) "Pause" else "Play"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setLargeIcon(state.artwork ?: state.icon)
            .setContentTitle(state.title.ifBlank { "Web Media" })
            .setContentText(state.artist.ifBlank { "Playing in WebView" })
            .apply {
                if (state.album.isNotBlank()) {
                    setSubText(state.album)
                }
            }
            .setContentIntent(contentIntent)
            .setOngoing(state.isPlaying)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_previous, "Previous", prevIntent)
            .addAction(playPauseIcon, playPauseLabel, playPauseIntent)
            .addAction(android.R.drawable.ic_media_next, "Next", nextIntent)
            .addAction(android.R.drawable.stat_sys_headset, "Output", outputIntent)
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()
    }

    private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, WebMediaPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun openAudioOutputSwitcher() {
        val mediaOutputIntent = Intent("com.android.settings.panel.action.MEDIA_OUTPUT").apply {
            putExtra("com.android.settings.panel.extra.PACKAGE_NAME", packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedMediaPanel = runCatching {
            startActivity(mediaOutputIntent)
            true
        }.getOrDefault(false)
        if (openedMediaPanel) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val volumePanelIntent = Intent(Settings.Panel.ACTION_VOLUME).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val openedVolumePanel = runCatching {
                startActivity(volumePanelIntent)
                true
            }.getOrDefault(false)
            if (openedVolumePanel) return
        }

        val audioManager = getSystemService(AudioManager::class.java)
        audioManager?.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            AudioManager.ADJUST_SAME,
            AudioManager.FLAG_SHOW_UI
        )
    }
}
