package com.example.player

import android.app.ForegroundServiceStartNotAllowedException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.audio.AmbientKnockDetector
import com.example.audio.AudioOutputRoute
import com.example.audio.AudioPreset
import com.example.audio.BassHapticsEngine
import com.example.audio.BassHapticsIntensity
import com.example.audio.BluetoothAudioMonitor
import com.example.audio.BluetoothLatencyStore
import com.example.audio.HearingCurveCalculator
import com.example.audio.SilkAudioEngine
import com.example.audio.SilkDspConfig
import com.example.audio.SilkDspCurveCalculator
import com.example.audio.SpatialAudioController
import com.example.data.db.CineSilkDao
import com.example.data.db.PlaybackProgressEntity
import com.example.data.db.VideoProfileEntity
import com.example.data.media.PlayableMedia
import com.example.data.prefs.UserPreferencesRepository
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

@OptIn(UnstableApi::class)
class PlaybackManager(
    private val context: Context,
    private val dao: CineSilkDao,
    private val prefs: UserPreferencesRepository,
    val silkAudioEngine: SilkAudioEngine,
    val spatialController: SpatialAudioController,
    val bassHapticsEngine: BassHapticsEngine,
    val watchTogetherManager: WatchTogetherManager,
    val ambientKnockDetector: AmbientKnockDetector,
    val audioDelayProcessor: AudioDelayProcessor,
    val bluetoothMonitor: BluetoothAudioMonitor
) {
    private val scopeErrorHandler = CoroutineExceptionHandler { _, throwable ->
        Log.w("PlaybackManager", "Caught background playback coroutine error", throwable)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + scopeErrorHandler)

    private var player: ExoPlayer? = null
    private val _playerRef = MutableStateFlow<ExoPlayer?>(null)
    val playerRef: StateFlow<ExoPlayer?> = _playerRef.asStateFlow()

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private val _dspConfig = MutableStateFlow(SilkDspConfig())
    val dspConfig: StateFlow<SilkDspConfig> = _dspConfig.asStateFlow()

    private var currentQueue: List<PlayableMedia> = emptyList()
    private var currentQueueIndex: Int = 0
    private var pendingMedia: PlayableMedia? = null
    private var currentMedia: PlayableMedia? = null
    private var normalSpeedBeforeHold: Float = 1.0f
    private var subtitleDelayMs: Int = 0
    private var spatializerEnabled: Boolean = false
    private var btLatencyMapJson: String = "{}"
    private var adaptSoundEnabled: Boolean = false
    private var adaptSoundEncoded: String = ""
    private var bassHapticsIntensity: BassHapticsIntensity = BassHapticsIntensity.OFF
    private var skipSilenceEnabled: Boolean = false
    private var crossfadeSeconds: Int = 0
    private var loudnessNormEnabled: Boolean = false
    private var autoMatchSubtitles: Boolean = true
    private var holdSpeedMultiplier: Float = 2.0f
    private var liveReconnectAttempts: Int = 0
    private var lastSelectedAudioLang: String = ""

    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var nextEpisodeJob: Job? = null
    private var smartReplayJob: Job? = null
    private var knockPulseJob: Job? = null
    private var fadeInJob: Job? = null
    private var liveRetryJob: Job? = null
    private var dspSaveJob: Job? = null
    private var lastSavedAtMs: Long = 0L
    private var previousRouteName: String? = null
    private var previousRouteWireless: Boolean? = null
    private var controlsVisible: Boolean = true
    private var appInForeground: Boolean = true

    private fun isValidAudioSessionId(sessionId: Int): Boolean {
        return sessionId > 0 && sessionId != C.AUDIO_SESSION_ID_UNSET
    }

    fun setControlsVisible(visible: Boolean) {
        controlsVisible = visible
    }

    fun setAppInForeground(inForeground: Boolean) {
        appInForeground = inForeground
        val p = player
        if (inForeground && p != null && p.isPlaying) {
            startProgressLoop()
        } else if (!inForeground && p != null && !p.isPlaying) {
            progressJob?.cancel()
            progressJob = null
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            try {
                if (isValidAudioSessionId(audioSessionId)) {
                    val ch = player?.audioFormat?.channelCount?.takeIf { it > 0 } ?: 2
                    silkAudioEngine.setActiveChannelCount(ch)
                    spatialController.setActiveChannelCount(ch)
                    bassHapticsEngine.setActiveChannelCount(ch)
                    silkAudioEngine.attachToSession(audioSessionId, _dspConfig.value)
                    spatialController.attach(audioSessionId, spatializerEnabled)
                    bassHapticsEngine.configure(audioSessionId, bassHapticsIntensity)
                    bassHapticsEngine.setPlaybackActive(player?.isPlaying == true)
                } else {
                    bassHapticsEngine.setPlaybackActive(false)
                }
                _uiState.update { it.copy(audioSessionId = audioSessionId) }
            } catch (t: Throwable) {
                Log.w("PlaybackManager", "onAudioSessionIdChanged error", t)
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            try {
                val rate = player?.videoFormat?.frameRate?.takeIf { it > 0f } ?: 0f
                _uiState.update { it.copy(videoFrameRate = rate) }
            } catch (_: Throwable) {
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            try {
                _uiState.update { it.copy(isPlaying = isPlaying) }
                bassHapticsEngine.setPlaybackActive(isPlaying)
                if (isPlaying) {
                    liveReconnectAttempts = 0
                    startProgressLoop()
                } else {
                    progressJob?.cancel()
                    progressJob = null
                    saveCurrentProgress()
                }
                watchTogetherManager.sendLocalAction(
                    if (isPlaying) WatchSyncAction.PLAY else WatchSyncAction.PAUSE,
                    player?.currentPosition ?: _uiState.value.currentPositionMs,
                    isPlaying
                )
            } catch (t: Throwable) {
                Log.w("PlaybackManager", "onIsPlayingChanged error", t)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            try {
                val buffering = playbackState == Player.STATE_BUFFERING
                val ended = playbackState == Player.STATE_ENDED
                val dur = player?.duration?.takeIf { d -> d > 0L } ?: _uiState.value.durationMs
                val rate = player?.videoFormat?.frameRate?.takeIf { it > 0f } ?: _uiState.value.videoFrameRate
                _uiState.update {
                    it.copy(
                        isBuffering = buffering,
                        isEnded = ended,
                        durationMs = dur,
                        videoFrameRate = rate
                    )
                }
                if (playbackState == Player.STATE_READY) {
                    val ch = player?.audioFormat?.channelCount?.takeIf { it > 0 } ?: 2
                    silkAudioEngine.setActiveChannelCount(ch)
                    spatialController.setActiveChannelCount(ch)
                    bassHapticsEngine.setActiveChannelCount(ch)
                }
                if (ended) {
                    progressJob?.cancel()
                    progressJob = null
                    bassHapticsEngine.setPlaybackActive(false)
                    saveCurrentProgress(markCompleted = true)
                    maybeStartNextEpisodeCountdown()
                }
            } catch (t: Throwable) {
                Log.w("PlaybackManager", "onPlaybackStateChanged error", t)
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            try {
                refreshTracks(tracks)
            } catch (t: Throwable) {
                Log.w("PlaybackManager", "onTracksChanged error", t)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            try {
                val media = currentMedia
                if (media != null && media.isStream && liveReconnectAttempts < 3) {
                    liveReconnectAttempts++
                    val attempt = liveReconnectAttempts
                    _uiState.update { it.copy(isBuffering = true, liveReconnectAttempt = attempt, errorMessage = null) }
                    liveRetryJob?.cancel()
                    liveRetryJob = scope.launch {
                        try {
                            delay(1800L * attempt)
                            val p = player ?: return@launch
                            p.prepare()
                            p.playWhenReady = true
                        } catch (_: Throwable) {
                        }
                    }
                    return
                }
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        liveReconnectAttempt = 0,
                        errorMessage = "Playback error: ${error.errorCodeName.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() }}"
                    )
                }
            } catch (t: Throwable) {
                Log.w("PlaybackManager", "onPlayerError handler failed", t)
            }
        }
    }

    init {
        bluetoothMonitor.start()
        scope.launch {
            prefs.silkDspConfig.collect { saved ->
                try {
                    if (saved != _dspConfig.value) {
                        _dspConfig.value = saved
                        audioDelayProcessor.setDelayMs(saved.audioDelayMs)
                        silkAudioEngine.applyConfig(saved)
                    }
                } catch (t: Throwable) {
                    Log.w("PlaybackManager", "silkDspConfig collect error", t)
                }
            }
        }
        scope.launch {
            prefs.playerPreferences.collect { p ->
                try {
                    subtitleDelayMs = p.subtitleStyle.delayMs
                    spatializerEnabled = p.spatializerEnabled
                    btLatencyMapJson = p.btLatencyMapJson
                    adaptSoundEnabled = p.adaptSoundEnabled
                    adaptSoundEncoded = p.adaptSoundProfilesEncoded
                    bassHapticsIntensity = p.bassHapticsIntensity
                    skipSilenceEnabled = p.skipSilenceEnabled
                    crossfadeSeconds = p.crossfadeSeconds
                    loudnessNormEnabled = p.loudnessNormalizationEnabled
                    autoMatchSubtitles = p.autoMatchSubtitles
                    holdSpeedMultiplier = p.holdSpeedMultiplier

                    spatialController.setEnabled(p.spatializerEnabled)
                    silkAudioEngine.setLoudnessNormalization(p.loudnessNormalizationEnabled)
                    applyAdaptSoundForRoute(bluetoothMonitor.currentRoute.value)
                    try {
                        player?.skipSilenceEnabled = p.skipSilenceEnabled
                    } catch (_: Throwable) {
                    }
                    val sid = _uiState.value.audioSessionId
                    if (isValidAudioSessionId(sid)) {
                        bassHapticsEngine.configure(sid, p.bassHapticsIntensity)
                        bassHapticsEngine.setPlaybackActive(player?.isPlaying == true)
                    } else {
                        bassHapticsEngine.setPlaybackActive(false)
                    }

                    if (p.ambientKnockAlertEnabled && ambientKnockDetector.hasMicPermission()) {
                        ambientKnockDetector.start()
                    } else {
                        ambientKnockDetector.stop()
                    }
                    updateActiveCues(_uiState.value.currentPositionMs)
                } catch (t: Throwable) {
                    Log.w("PlaybackManager", "playerPreferences collect error", t)
                }
            }
        }
        scope.launch {
            bluetoothMonitor.currentRoute.collect { route ->
                try {
                    handleAudioRouteChanged(route)
                } catch (t: Throwable) {
                    Log.w("PlaybackManager", "audioRoute collect error", t)
                }
            }
        }
        scope.launch {
            ambientKnockDetector.knockEvents.collect {
                try {
                    triggerKnockAlertPulse()
                } catch (_: Throwable) {
                }
            }
        }
        scope.launch {
            watchTogetherManager.incomingPackets.collect { pkt ->
                try {
                    handleWatchTogetherPacket(pkt)
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun applyAdaptSoundForRoute(route: AudioOutputRoute) {
        if (!adaptSoundEnabled) {
            silkAudioEngine.setAdaptSoundProfile(null)
            return
        }
        val map = HearingCurveCalculator.decodeMap(adaptSoundEncoded)
        val matched = map[route.deviceName] ?: map.values.firstOrNull()
        silkAudioEngine.setAdaptSoundProfile(matched)
    }

    private fun handleWatchTogetherPacket(pkt: WatchSyncPacket) {
        val p = player ?: return
        when (pkt.action) {
            WatchSyncAction.PLAY -> {
                if (watchTogetherManager.shouldApplyDriftCorrection(p.currentPosition, pkt.positionMs)) {
                    p.seekTo(pkt.positionMs.coerceAtLeast(0L))
                }
                if (!p.isPlaying) p.play()
            }
            WatchSyncAction.PAUSE -> {
                if (p.isPlaying) p.pause()
                if (watchTogetherManager.shouldApplyDriftCorrection(p.currentPosition, pkt.positionMs)) {
                    p.seekTo(pkt.positionMs.coerceAtLeast(0L))
                }
            }
            WatchSyncAction.SEEK -> {
                p.seekTo(pkt.positionMs.coerceAtLeast(0L))
            }
            WatchSyncAction.HEARTBEAT_POSITION -> {
                if (pkt.isPlaying && !p.isPlaying && pkt.positionMs > 0L) p.play()
                else if (!pkt.isPlaying && p.isPlaying && pkt.positionMs > 0L) p.pause()
                if (pkt.positionMs > 0L && watchTogetherManager.shouldApplyDriftCorrection(p.currentPosition, pkt.positionMs)) {
                    p.seekTo(pkt.positionMs.coerceAtLeast(0L))
                }
            }
        }
    }

    private fun triggerKnockAlertPulse() {
        knockPulseJob?.cancel()
        knockPulseJob = scope.launch {
            _uiState.update { it.copy(ambientKnockPulse = true) }
            val p = player
            val restoreVol = p?.volume ?: 1f
            if (!_uiState.value.isQuickHearActive) {
                p?.volume = 0.2f
            }
            delay(3200L)
            if (!_uiState.value.isQuickHearActive) {
                p?.volume = restoreVol
            }
            _uiState.update { it.copy(ambientKnockPulse = false) }
        }
    }

    private fun handleAudioRouteChanged(route: AudioOutputRoute) {
        val prevWireless = previousRouteWireless
        val prevName = previousRouteName
        previousRouteWireless = route.isWirelessOrHeadphones
        previousRouteName = route.deviceName

        applyAdaptSoundForRoute(route)

        // Apply saved per-Bluetooth device lip-sync offset whenever those earbuds connect
        if (route.isBluetoothEarbuds && route.deviceName != prevName) {
            val savedOffset = BluetoothLatencyStore.getOffsetForDevice(btLatencyMapJson, route.deviceName)
            if (savedOffset != null) {
                updateDspConfig(_dspConfig.value.copy(audioDelayMs = savedOffset))
            }
        }

        if (prevWireless == null || prevWireless == route.isWirelessOrHeadphones) return

        val config = _dspConfig.value
        if (!config.btAutoSwitchEnabled) return

        val targetPreset = if (route.isWirelessOrHeadphones) config.btPreferredPreset else AudioPreset.NORMAL
        val nextOffset = if (route.isBluetoothEarbuds) {
            BluetoothLatencyStore.getOffsetForDevice(btLatencyMapJson, route.deviceName) ?: config.audioDelayMs
        } else {
            0
        }
        val updated = SilkDspCurveCalculator.presetDefaults(targetPreset).copy(
            btAutoSwitchEnabled = config.btAutoSwitchEnabled,
            btPreferredPreset = config.btPreferredPreset,
            audioDelayMs = nextOffset
        )
        updateDspConfig(updated)
    }

    fun ensureServiceStarted() {
        if (player != null) return
        val intent = Intent(context, PlaybackService::class.java)
        try {
            if (appInForeground) {
                context.startService(intent)
            } else {
                ContextCompat.startForegroundService(context, intent)
            }
        } catch (t: Throwable) {
            if (appInForeground) {
                try {
                    ContextCompat.startForegroundService(context, intent)
                } catch (fgsError: Throwable) {
                    logServiceStartFailure(fgsError)
                }
            } else {
                logServiceStartFailure(t)
            }
        }
    }

    private fun logServiceStartFailure(t: Throwable) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && t is ForegroundServiceStartNotAllowedException) {
            Log.w("PlaybackManager", "Foreground service start blocked by system", t)
        } else {
            Log.w("PlaybackManager", "Failed to start PlaybackService", t)
        }
    }

    fun attachPlayer(exoPlayer: ExoPlayer) {
        if (player === exoPlayer) return
        player?.removeListener(playerListener)
        player = exoPlayer
        exoPlayer.addListener(playerListener)
        _playerRef.value = exoPlayer

        val sid = try { exoPlayer.audioSessionId } catch (_: Throwable) { C.AUDIO_SESSION_ID_UNSET }
        try { exoPlayer.skipSilenceEnabled = skipSilenceEnabled } catch (_: Throwable) {}
        if (isValidAudioSessionId(sid)) {
            val ch = try { exoPlayer.audioFormat?.channelCount?.takeIf { it > 0 } ?: 2 } catch (_: Throwable) { 2 }
            silkAudioEngine.setActiveChannelCount(ch)
            spatialController.setActiveChannelCount(ch)
            bassHapticsEngine.setActiveChannelCount(ch)
            silkAudioEngine.attachToSession(sid, _dspConfig.value)
            spatialController.attach(sid, spatializerEnabled)
            bassHapticsEngine.configure(sid, bassHapticsIntensity)
            bassHapticsEngine.setPlaybackActive(exoPlayer.isPlaying)
        } else {
            bassHapticsEngine.setPlaybackActive(false)
        }
        _uiState.update { it.copy(audioSessionId = sid) }

        pendingMedia?.let { media ->
            pendingMedia = null
            playMediaInternal(exoPlayer, media)
        }
    }

    fun detachPlayer() {
        saveCurrentProgress()
        saveCurrentVideoProfile()
        progressJob?.cancel()
        progressJob = null
        liveRetryJob?.cancel()
        fadeInJob?.cancel()
        smartReplayJob?.cancel()
        knockPulseJob?.cancel()
        bassHapticsEngine.setPlaybackActive(false)
        player?.removeListener(playerListener)
        player = null
        _playerRef.value = null
    }

    fun releaseAll() {
        detachPlayer()
        sleepTimerJob?.cancel()
        nextEpisodeJob?.cancel()
        dspSaveJob?.cancel()
        silkAudioEngine.releaseEffects()
        spatialController.release()
        bassHapticsEngine.stop()
        ambientKnockDetector.stop()
        bluetoothMonitor.stop()
        watchTogetherManager.stop()
    }

    fun playMedia(media: PlayableMedia) {
        cancelNextEpisodeCountdown()
        currentQueue = if (media.queue.isNotEmpty()) media.queue else listOf(media)
        currentQueueIndex = media.queueIndex.coerceIn(0, currentQueue.lastIndex)
        ensureServiceStarted()
        val p = player
        if (p != null) {
            playMediaInternal(p, media)
        } else {
            pendingMedia = media
            _uiState.update {
                it.copy(
                    mediaUri = media.uri.toString(),
                    title = media.title,
                    subtitle = media.subtitle,
                    isVideo = media.isVideo,
                    isStream = media.isStream,
                    isBuffering = true,
                    errorMessage = null
                )
            }
        }
    }

    private fun playMediaInternal(p: ExoPlayer, media: PlayableMedia) {
        // Save profile for previous video before switching
        saveCurrentVideoProfile()
        currentMedia = media
        lastSelectedAudioLang = ""

        val metadata = MediaMetadata.Builder()
            .setTitle(media.title)
            .setArtist(media.subtitle.ifBlank { "CineSilk Player" })
            .setArtworkUri(media.artworkUri)
            .build()

        val mediaItemBuilder = MediaItem.Builder()
            .setUri(media.uri)
            .setMediaMetadata(metadata)
        if (!media.mimeType.isNullOrBlank()) {
            mediaItemBuilder.setMimeType(media.mimeType)
        }

        val nextItem = currentQueue.getOrNull(currentQueueIndex + 1)

        liveReconnectAttempts = 0
        liveRetryJob?.cancel()
        fadeInJob?.cancel()

        // Ensure video track is re-enabled cleanly for a new video
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
            .build()
        p.skipSilenceEnabled = skipSilenceEnabled

        val doCrossfadeIn = !media.isVideo && crossfadeSeconds > 0
        p.volume = if (doCrossfadeIn) 0.1f else 1.0f

        _uiState.update {
            it.copy(
                mediaUri = media.uri.toString(),
                title = media.title,
                subtitle = media.subtitle,
                isVideo = media.isVideo,
                isStream = media.isStream,
                isBuffering = true,
                isEnded = false,
                currentPositionMs = media.resumePositionMs,
                durationMs = 0L,
                externalSubtitleCues = emptyList(),
                externalSubtitleName = null,
                activeCueText = "",
                secondarySubtitleCues = emptyList(),
                secondarySubtitleName = null,
                activeSecondaryCueText = "",
                abStartMs = null,
                abEndMs = null,
                isAudioOnlyMode = false,
                isQuickHearActive = false,
                isSmartReplayActive = false,
                sleepFadeDimmerAlpha = 0f,
                chapters = emptyList(),
                lyricLines = emptyList(),
                activeLyricIndex = -1,
                artworkUri = media.artworkUri?.toString(),
                liveReconnectAttempt = 0,
                hasNextInQueue = currentQueueIndex < currentQueue.lastIndex,
                hasPrevInQueue = currentQueueIndex > 0,
                nextEpisodeTitle = nextItem?.title,
                nextEpisodeCountdownSec = null,
                errorMessage = null
            )
        }

        if (doCrossfadeIn) {
            fadeInJob = scope.launch {
                val steps = 12
                val stepMs = ((crossfadeSeconds * 1000L) / steps).coerceAtLeast(80L)
                for (i in 1..steps) {
                    p.volume = (i / steps.toFloat()).coerceIn(0.1f, 1.0f)
                    delay(stepMs)
                }
            }
        }

        // Auto-match sidecar .lrc lyrics for audio tracks
        if (!media.isVideo && !media.isStream) {
            scope.launch {
                val lrc = LrcLyricsParser.findSidecarLyrics(media.uri)
                if (lrc.isNotEmpty() && _uiState.value.mediaUri == media.uri.toString()) {
                    _uiState.update { it.copy(lyricLines = lrc) }
                }
            }
        }

        // Smart auto-match sidecar .srt / .vtt subtitles for local videos
        if (media.isVideo && !media.isStream && autoMatchSubtitles) {
            scope.launch {
                val matched = SubtitleAutoMatcher.findMatchingSubtitleUri(media.uri, media.title)
                if (matched != null && _uiState.value.mediaUri == media.uri.toString() && _uiState.value.externalSubtitleCues.isEmpty()) {
                    loadExternalSubtitle(matched.first, isSecondary = false)
                }
            }
        }

        scope.launch {
            try {
                val resumePos = if (media.resumePositionMs > 0L) {
                    media.resumePositionMs
                } else {
                    dao.getProgress(media.uri.toString())?.positionMs ?: 0L
                }

                // Restore Per-Video Audio & Playback Profile Memory when saved
                val savedProfile = dao.getVideoProfile(media.uri.toString())
                if (savedProfile != null) {
                    val restoredPreset = AudioPreset.fromId(savedProfile.presetId)
                    val restoredCfg = SilkDspCurveCalculator.presetDefaults(restoredPreset).copy(
                        volumeBoostPercent = savedProfile.volumeBoostPercent.coerceIn(100, 200),
                        audioDelayMs = _dspConfig.value.audioDelayMs,
                        btAutoSwitchEnabled = _dspConfig.value.btAutoSwitchEnabled,
                        btPreferredPreset = _dspConfig.value.btPreferredPreset
                    )
                    _dspConfig.value = restoredCfg
                    silkAudioEngine.applyConfig(restoredCfg)
                    try {
                        p.setPlaybackSpeed(savedProfile.playbackSpeed.coerceIn(0.25f, 3.0f))
                    } catch (_: Throwable) {
                    }
                    _uiState.update { it.copy(playbackSpeed = savedProfile.playbackSpeed.coerceIn(0.25f, 3.0f)) }
                    if (savedProfile.preferredAudioLang.isNotBlank()) {
                        lastSelectedAudioLang = savedProfile.preferredAudioLang
                        try {
                            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                                .setPreferredAudioLanguage(savedProfile.preferredAudioLang)
                                .build()
                        } catch (_: Throwable) {
                        }
                    }
                    val curStyle = prefs.playerPreferences.first().subtitleStyle
                    if (curStyle.delayMs != savedProfile.subtitleDelayMs) {
                        prefs.saveSubtitleStyle(curStyle.copy(delayMs = savedProfile.subtitleDelayMs))
                    }
                }

                if (player === p) {
                    p.setMediaItem(mediaItemBuilder.build(), if (media.isStream) 0L else resumePos)
                    p.prepare()
                    p.playWhenReady = true
                    startProgressLoop()
                }
            } catch (t: Throwable) {
                Log.w("PlaybackManager", "playMediaInternal prepare error", t)
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        errorMessage = "Could not start playback: ${t.localizedMessage ?: "Unknown error"}"
                    )
                }
            }
        }
    }

    private fun saveCurrentVideoProfile() {
        val media = currentMedia ?: return
        if (!media.isVideo || media.isStream) return
        val cfg = _dspConfig.value
        val speed = _uiState.value.playbackSpeed
        val subDelay = subtitleDelayMs
        val lang = lastSelectedAudioLang
        scope.launch {
            dao.upsertVideoProfile(
                VideoProfileEntity(
                    mediaUri = media.uri.toString(),
                    presetId = cfg.preset.id,
                    volumeBoostPercent = cfg.volumeBoostPercent,
                    preferredAudioLang = lang,
                    subtitleDelayMs = subDelay,
                    playbackSpeed = speed,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun togglePlayPause() {
        val p = player ?: return
        if (p.playbackState == Player.STATE_ENDED) {
            p.seekTo(0L)
            p.play()
        } else if (p.isPlaying) {
            p.pause()
        } else {
            p.play()
        }
    }

    fun pause() {
        player?.pause()
    }

    fun seekTo(positionMs: Long) {
        val p = player ?: return
        val max = p.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, max)
        p.seekTo(target)
        _uiState.update { it.copy(currentPositionMs = target, isEnded = false) }
        updateActiveCues(target)
        watchTogetherManager.sendLocalAction(WatchSyncAction.SEEK, target, p.isPlaying)
    }

    fun seekBy(deltaMs: Long) {
        val p = player ?: return
        seekTo(p.currentPosition + deltaMs)
    }

    fun skipIntro85s() {
        seekBy(85_000L)
    }

    /**
     * "What Did They Say?" Smart Replay:
     * Rewinds 7s, temporarily enables subtitles + Crystal Dialogue clarity for 10s,
     * then automatically restores the user's prior subtitle & DSP configuration.
     */
    fun triggerSmartReplay() {
        val p = player ?: return
        seekTo((p.currentPosition - 7000L).coerceAtLeast(0L))
        if (_uiState.value.isSmartReplayActive) return

        val previousDsp = _dspConfig.value
        val previousSubDisabled = p.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)

        smartReplayJob?.cancel()
        smartReplayJob = scope.launch {
            _uiState.update { it.copy(isSmartReplayActive = true) }
            val boosted = SilkDspCurveCalculator.presetDefaults(AudioPreset.CRYSTAL_DIALOGUE).copy(
                voiceClarity = 95,
                noiseAndBoomReduction = 82,
                volumeBoostPercent = maxOf(previousDsp.volumeBoostPercent, 120),
                audioDelayMs = previousDsp.audioDelayMs,
                btAutoSwitchEnabled = previousDsp.btAutoSwitchEnabled,
                btPreferredPreset = previousDsp.btPreferredPreset
            )
            silkAudioEngine.applyConfig(boosted)
            if (_uiState.value.externalSubtitleCues.isEmpty()) {
                p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .build()
            }
            delay(10_000L)
            silkAudioEngine.applyConfig(previousDsp)
            if (_uiState.value.externalSubtitleCues.isEmpty()) {
                p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, previousSubDisabled)
                    .build()
            }
            _uiState.update { it.copy(isSmartReplayActive = false) }
        }
    }

    /**
     * True "Pocket Audio" Decoder Offload: disables video track rendering while preserving audio + Silk DSP.
     */
    fun toggleAudioOnlyMode() {
        val p = player ?: return
        val next = !_uiState.value.isAudioOnlyMode
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, next)
            .build()
        _uiState.update { it.copy(isAudioOnlyMode = next) }
    }

    /**
     * 1-Tap Quick-Hear awareness ducking: drops volume to 15% and pauses/resumes cleanly.
     */
    fun toggleQuickHear() {
        val p = player ?: return
        val next = !_uiState.value.isQuickHearActive
        if (next) {
            p.volume = 0.15f
            if (p.isPlaying) p.pause()
        } else {
            p.volume = 1.0f
            p.play()
        }
        _uiState.update { it.copy(isQuickHearActive = next) }
    }

    // A-B Repeat Loop
    fun setAbPointA() {
        val pos = _uiState.value.currentPositionMs
        _uiState.update {
            val end = it.abEndMs
            it.copy(abStartMs = pos, abEndMs = if (end != null && end <= pos) null else end)
        }
    }

    fun setAbPointB() {
        val pos = _uiState.value.currentPositionMs
        _uiState.update {
            val start = it.abStartMs ?: 0L
            if (pos > start + 500L) it.copy(abStartMs = start, abEndMs = pos) else it
        }
    }

    fun clearAbLoop() {
        _uiState.update { it.copy(abStartMs = null, abEndMs = null) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3.0f)
        player?.setPlaybackSpeed(clamped)
        _uiState.update { it.copy(playbackSpeed = clamped, isHolding2x = false) }
        saveCurrentVideoProfile()
    }

    fun startHold2x() {
        val p = player ?: return
        if (_uiState.value.isHolding2x) return
        normalSpeedBeforeHold = _uiState.value.playbackSpeed
        p.setPlaybackSpeed(holdSpeedMultiplier)
        _uiState.update { it.copy(isHolding2x = true) }
    }

    fun stopHold2x() {
        val p = player ?: return
        if (!_uiState.value.isHolding2x) return
        p.setPlaybackSpeed(normalSpeedBeforeHold)
        _uiState.update { it.copy(isHolding2x = false, playbackSpeed = normalSpeedBeforeHold) }
    }

    fun playNext(): Boolean {
        cancelNextEpisodeCountdown()
        if (currentQueueIndex < currentQueue.lastIndex) {
            currentQueueIndex++
            playMedia(currentQueue[currentQueueIndex].copy(queue = currentQueue, queueIndex = currentQueueIndex))
            return true
        }
        return false
    }

    fun playPrevious(): Boolean {
        cancelNextEpisodeCountdown()
        if (currentQueueIndex > 0) {
            currentQueueIndex--
            playMedia(currentQueue[currentQueueIndex].copy(queue = currentQueue, queueIndex = currentQueueIndex))
            return true
        }
        return false
    }

    fun cancelNextEpisodeCountdown() {
        nextEpisodeJob?.cancel()
        nextEpisodeJob = null
        _uiState.update { it.copy(nextEpisodeCountdownSec = null) }
    }

    private fun maybeStartNextEpisodeCountdown() {
        if (!_uiState.value.isVideo || currentQueueIndex >= currentQueue.lastIndex) return
        nextEpisodeJob?.cancel()
        nextEpisodeJob = scope.launch {
            val autoNext = prefs.playerPreferences.first().autoNextEpisode
            if (!autoNext) return@launch
            for (sec in 5 downTo 1) {
                _uiState.update { it.copy(nextEpisodeCountdownSec = sec) }
                delay(1000L)
            }
            playNext()
        }
    }

    fun selectAudioTrack(option: TrackOption) {
        val p = player ?: return
        try {
            val groups = p.currentTracks.groups
            val group = groups.getOrNull(option.groupIndex) ?: return
            if (group.type != C.TRACK_TYPE_AUDIO) return
            if (option.trackIndex !in 0 until group.length) return

            val fmt = try { group.getTrackFormat(option.trackIndex) } catch (_: Throwable) { null }
            val chCount = fmt?.channelCount?.takeIf { it > 0 } ?: 2
            // Pre-emptively notify DSP / Spatializer / BassHaptics BEFORE switching to 5.1/multichannel
            silkAudioEngine.setActiveChannelCount(chCount)
            spatialController.setActiveChannelCount(chCount)
            bassHapticsEngine.setActiveChannelCount(chCount)

            lastSelectedAudioLang = option.language
            val builder = p.trackSelectionParameters.buildUpon()
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            p.trackSelectionParameters = builder.build()
            saveCurrentVideoProfile()
        } catch (t: Throwable) {
            Log.w("PlaybackManager", "selectAudioTrack failed safely", t)
            _uiState.update { it.copy(errorMessage = "Could not switch audio track safely.") }
        }
    }

    fun selectSubtitleTrack(option: TrackOption) {
        val p = player ?: return
        try {
            if (option.isOffOption) {
                p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
                _uiState.update {
                    it.copy(
                        externalSubtitleCues = emptyList(),
                        externalSubtitleName = null,
                        activeCueText = ""
                    )
                }
                return
            }
            val group = p.currentTracks.groups.getOrNull(option.groupIndex) ?: return
            if (group.type != C.TRACK_TYPE_TEXT) return
            if (option.trackIndex !in 0 until group.length) return
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
                .build()
            _uiState.update { it.copy(externalSubtitleCues = emptyList(), externalSubtitleName = null, activeCueText = "") }
        } catch (t: Throwable) {
            Log.w("PlaybackManager", "selectSubtitleTrack failed safely", t)
        }
    }

    fun loadExternalSubtitle(uri: Uri, isSecondary: Boolean = false) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val name = queryFileName(uri) ?: "External Subtitle"
                    val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                    } ?: return@withContext null
                    name to SrtSubtitleParser.parse(content)
                } catch (_: Throwable) {
                    null
                }
            }
            if (result != null && result.second.isNotEmpty()) {
                if (isSecondary) {
                    _uiState.update {
                        it.copy(
                            secondarySubtitleName = result.first,
                            secondarySubtitleCues = result.second
                        )
                    }
                } else {
                    player?.let { p ->
                        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                            .build()
                    }
                    _uiState.update {
                        it.copy(
                            externalSubtitleName = result.first,
                            externalSubtitleCues = result.second
                        )
                    }
                }
                updateActiveCues(_uiState.value.currentPositionMs)
            } else {
                _uiState.update { it.copy(errorMessage = "Could not load subtitle file.") }
            }
        }
    }

    fun clearSecondarySubtitle() {
        _uiState.update {
            it.copy(
                secondarySubtitleName = null,
                secondarySubtitleCues = emptyList(),
                activeSecondaryCueText = ""
            )
        }
    }

    fun loadExternalLyrics(uri: Uri) {
        scope.launch {
            val lines = LrcLyricsParser.loadFromUri(context, uri)
            if (lines.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        lyricLines = lines,
                        activeLyricIndex = LrcLyricsParser.findActiveLineIndex(lines, it.currentPositionMs)
                    )
                }
            } else {
                _uiState.update { it.copy(errorMessage = "Could not load .lrc lyrics file.") }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun updateDspConfig(config: SilkDspConfig) {
        if (_dspConfig.value == config) return
        _dspConfig.value = config
        audioDelayProcessor.setDelayMs(config.audioDelayMs)
        silkAudioEngine.applyConfig(config)
        dspSaveJob?.cancel()
        dspSaveJob = scope.launch {
            delay(120L)
            prefs.saveSilkDspConfig(config)
            saveCurrentVideoProfile()
        }
    }

    /**
     * Sleep Timer with gentle 30-second audio volume & screen fade-out before pausing.
     */
    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        player?.volume = if (_uiState.value.isQuickHearActive) 0.15f else 1.0f
        if (option == SleepTimerOption.OFF) {
            _uiState.update { it.copy(sleepTimerRemainingSec = null, sleepFadeDimmerAlpha = 0f) }
            return
        }
        sleepTimerJob = scope.launch {
            var remaining = option.minutes * 60
            while (remaining > 0) {
                val fadeAlpha = if (remaining <= 30) {
                    val progress = (30 - remaining) / 30f
                    player?.volume = (1f - progress).coerceIn(0f, 1f)
                    (progress * 0.72f).coerceIn(0f, 0.72f)
                } else {
                    0f
                }
                _uiState.update {
                    it.copy(sleepTimerRemainingSec = remaining, sleepFadeDimmerAlpha = fadeAlpha)
                }
                delay(1000L)
                remaining--
            }
            player?.pause()
            player?.volume = 1.0f
            _uiState.update { it.copy(sleepTimerRemainingSec = null, sleepFadeDimmerAlpha = 0f) }
        }
    }

    private fun refreshTracks(tracks: Tracks) {
        try {
            val audioList = mutableListOf<TrackOption>()
            val subList = mutableListOf(
                TrackOption(
                    groupIndex = -1,
                    trackIndex = -1,
                    label = "Off",
                    language = "",
                    isSelected = tracks.groups.none { it.type == C.TRACK_TYPE_TEXT && it.isSelected } &&
                        _uiState.value.externalSubtitleCues.isEmpty(),
                    isOffOption = true
                )
            )

            var activeAudioChannels = 0
            tracks.groups.forEachIndexed { gIdx, group ->
                for (tIdx in 0 until group.length) {
                    val fmt = try { group.getTrackFormat(tIdx) } catch (_: Throwable) { continue }
                    val selected = try { group.isTrackSelected(tIdx) } catch (_: Throwable) { false }
                    val lang = fmt.language?.uppercase().orEmpty()
                    val label = fmt.label?.takeIf { it.isNotBlank() }
                        ?: listOfNotNull(
                            lang.takeIf { it.isNotBlank() },
                            if (group.type == C.TRACK_TYPE_AUDIO && fmt.channelCount > 0) "${fmt.channelCount}ch" else null,
                            fmt.sampleMimeType?.substringAfterLast('/')?.uppercase()
                        ).joinToString(" • ").ifBlank { "Track ${tIdx + 1}" }

                    when (group.type) {
                        C.TRACK_TYPE_AUDIO -> {
                            if (selected && fmt.channelCount > 0) {
                                activeAudioChannels = fmt.channelCount
                            }
                            audioList.add(TrackOption(gIdx, tIdx, label, lang, selected))
                        }
                        C.TRACK_TYPE_TEXT -> subList.add(
                            TrackOption(gIdx, tIdx, label, lang, selected)
                        )
                    }
                }
            }
            if (activeAudioChannels > 0) {
                silkAudioEngine.setActiveChannelCount(activeAudioChannels)
                spatialController.setActiveChannelCount(activeAudioChannels)
                bassHapticsEngine.setActiveChannelCount(activeAudioChannels)
            }
            _uiState.update { it.copy(audioTracks = audioList, subtitleTracks = subList) }
        } catch (t: Throwable) {
            Log.w("PlaybackManager", "refreshTracks error", t)
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                val p = player ?: break
                val stillActive = try {
                    p.isPlaying || p.playbackState == Player.STATE_BUFFERING
                } catch (_: Throwable) {
                    false
                }
                if (!stillActive) break

                try {
                    val pos = p.currentPosition.coerceAtLeast(0L)
                    val dur = p.duration.takeIf { it > 0L } ?: 0L
                    val buf = p.bufferedPosition.coerceAtLeast(0L)

                    val stateSnap = _uiState.value
                    val a = stateSnap.abStartMs
                    val b = stateSnap.abEndMs
                    if (a != null && b != null && b > a && pos >= b && p.isPlaying) {
                        p.seekTo(a)
                    }

                    if (!stateSnap.isVideo && crossfadeSeconds > 0 && dur > 0L && p.isPlaying) {
                        val remainingMs = dur - pos
                        val crossMs = crossfadeSeconds * 1000L
                        if (remainingMs in 1..crossMs) {
                            val fadeRatio = (remainingMs.toFloat() / crossMs.toFloat()).coerceIn(0.08f, 1f)
                            p.volume = fadeRatio
                            if (remainingMs < 320L && currentQueueIndex < currentQueue.lastIndex) {
                                playNext()
                                break
                            }
                        }
                    }

                    _uiState.update {
                        it.copy(
                            currentPositionMs = pos,
                            durationMs = if (dur > 0L) dur else it.durationMs,
                            bufferedPositionMs = buf
                        )
                    }
                    updateActiveCues(pos)
                    val now = System.currentTimeMillis()
                    if (now - lastSavedAtMs > 5000L && p.isPlaying) {
                        saveCurrentProgress()
                        lastSavedAtMs = now
                    }
                    val needsFasterSync = appInForeground && (
                        controlsVisible ||
                            stateSnap.externalSubtitleCues.isNotEmpty() ||
                            stateSnap.secondarySubtitleCues.isNotEmpty() ||
                            stateSnap.lyricLines.isNotEmpty()
                        )
                    delay(if (needsFasterSync) 500L else 1000L)
                } catch (_: kotlinx.coroutines.CancellationException) {
                    break
                } catch (t: Throwable) {
                    Log.w("PlaybackManager", "progress loop tick error", t)
                    delay(1000L)
                }
            }
        }
    }

    private fun updateActiveCues(positionMs: Long) {
        val state = _uiState.value
        val primary = if (state.externalSubtitleCues.isNotEmpty()) {
            SrtSubtitleParser.findActiveCue(state.externalSubtitleCues, positionMs, subtitleDelayMs)
        } else {
            state.activeCueText
        }
        val secondary = if (state.secondarySubtitleCues.isNotEmpty()) {
            SrtSubtitleParser.findActiveCue(state.secondarySubtitleCues, positionMs, subtitleDelayMs)
        } else {
            ""
        }
        val lyricIdx = if (state.lyricLines.isNotEmpty()) {
            LrcLyricsParser.findActiveLineIndex(state.lyricLines, positionMs)
        } else {
            -1
        }
        if (primary != state.activeCueText || secondary != state.activeSecondaryCueText || lyricIdx != state.activeLyricIndex) {
            _uiState.update {
                it.copy(activeCueText = primary, activeSecondaryCueText = secondary, activeLyricIndex = lyricIdx)
            }
        }
    }

    private fun saveCurrentProgress(markCompleted: Boolean = false) {
        val media = currentMedia ?: return
        if (media.isStream) return
        val p = player
        val pos = if (markCompleted) 0L else (p?.currentPosition ?: _uiState.value.currentPositionMs)
        val dur = p?.duration?.takeIf { it > 0L } ?: _uiState.value.durationMs
        if (dur <= 0L) return

        scope.launch {
            dao.upsertProgress(
                PlaybackProgressEntity(
                    mediaUri = media.uri.toString(),
                    title = media.title,
                    isVideo = media.isVideo,
                    positionMs = pos.coerceAtLeast(0L),
                    durationMs = dur,
                    folderName = media.folderName,
                    lastPlayedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private fun queryFileName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Throwable) {
            null
        }
    }
}
