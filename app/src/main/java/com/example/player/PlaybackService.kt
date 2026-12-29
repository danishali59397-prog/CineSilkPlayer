package com.example.player

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.CineSilkApplication
import com.example.MainActivity

/**
 * Background MediaSessionService powering both video and music playback with notification controls,
 * screen-off audio listening, software decoder fallback, real-time AudioDelayProcessor, and
 * guaranteed instant pause on Bluetooth/headset unplug (ACTION_AUDIO_BECOMING_NOISY).
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    companion object {
        private const val TAG = "PlaybackService"
        // Matches Media3 DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID so Media3 updates it in-place.
        const val NOTIFICATION_ID = 1001
        const val CHANNEL_ID = "cinesilk_playback"
        private const val CHANNEL_NAME = "Media Playback"
    }

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                if (::player.isInitialized && player.isPlaying) {
                    player.pause()
                }
            }
        }
    }
    private var receiverRegistered = false

    private fun createContentIntent(): PendingIntent {
        return PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createNotificationChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val manager = getSystemService(NotificationManager::class.java) ?: return
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Controls active audio and video playback"
                        setShowBadge(false)
                        enableLights(false)
                        enableVibration(false)
                        setSound(null, null)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    }
                    manager.createNotificationChannel(channel)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to create notification channel", t)
            }
        }
    }

    private fun buildInitialNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("CineSilk Player")
            .setContentText("Media playback")
            .setContentIntent(createContentIntent())
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun promoteToForeground() {
        try {
            createNotificationChannelIfNeeded()
            val notification = buildInitialNotification()
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        } catch (t: Throwable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && t is ForegroundServiceStartNotAllowedException) {
                Log.w(TAG, "Foreground service start not allowed in current state", t)
            } else {
                Log.w(TAG, "Failed to promote PlaybackService to foreground", t)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Synchronously satisfy Android's 5-second FGS contract before any ExoPlayer/MediaSession work.
        promoteToForeground()

        val app = application as CineSilkApplication
        val audioDelayProcessor = app.container.audioDelayProcessor

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(audioDelayProcessor))
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
            .setEnableDecoderFallback(true)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 1_200, 2_500)
            .build()

        val trackSelector = DefaultTrackSelector(this).apply {
            setParameters(
                buildUponParameters()
                    .setPreferredTextLanguage("en")
            )
        }

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()

        player = ExoPlayer.Builder(this, renderersFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        try {
            registerReceiver(becomingNoisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
            receiverRegistered = true
        } catch (_: Throwable) {
        }

        app.container.playbackManager.attachPlayer(player)

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(createContentIntent())
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Re-promote synchronously on every start command (e.g., repeated startForegroundService calls).
        promoteToForeground()
        return try {
            super.onStartCommand(intent, flags, startId)
        } catch (t: Throwable) {
            Log.w(TAG, "super.onStartCommand error", t)
            START_NOT_STICKY
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        try {
            val currentPlayer = mediaSession?.player
            if (currentPlayer == null || !currentPlayer.playWhenReady || currentPlayer.mediaItemCount == 0) {
                stopSelf()
            }
        } catch (_: Throwable) {
        }
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            try { unregisterReceiver(becomingNoisyReceiver) } catch (_: Throwable) {}
            receiverRegistered = false
        }
        try {
            val app = application as? CineSilkApplication
            app?.container?.let { c ->
                c.playbackManager.detachPlayer()
                c.silkAudioEngine.releaseEffects()
                c.spatialController.release()
                c.bassHapticsEngine.stop()
            }
        } catch (_: Throwable) {
        }
        try {
            mediaSession?.run {
                player.release()
                release()
            }
        } catch (_: Throwable) {
        }
        mediaSession = null
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Throwable) {
        }
        super.onDestroy()
    }
}
