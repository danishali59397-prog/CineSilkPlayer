package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.net.Uri as AndroidUri
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.SurfaceView
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.audio.AudioOutputRoute
import com.example.audio.AudioPreset
import com.example.audio.BassHapticsIntensity
import com.example.audio.SilkDspConfig
import com.example.audio.SilkEngineStatus
import com.example.audio.SpatialStatus
import com.example.data.db.CustomEqPresetEntity
import com.example.data.db.SceneBookmarkEntity
import com.example.data.prefs.PlayerPreferences
import com.example.player.AmbilightPalette
import com.example.player.AspectRatioMode
import com.example.player.FrameTools
import com.example.player.PictureGradingConfig
import com.example.player.PlaybackUiState
import com.example.player.SleepTimerOption
import com.example.player.StoryboardFrame
import com.example.player.SubtitleStyleConfig
import com.example.player.TrackOption
import com.example.player.VisualProfile
import com.example.player.WatchTogetherState
import com.example.ui.components.ChaptersBottomSheet
import com.example.ui.components.ClipAndAbRepeatSheet
import com.example.ui.components.DialogueFinderSheet
import com.example.ui.components.NerdStatsOverlay
import com.example.ui.components.SilkAudioPanel
import com.example.ui.components.SilkWaveRibbon
import com.example.ui.components.StoryboardAndBookmarksSheet
import com.example.ui.components.formatTimeMs
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnAuroraCyan
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.WarmEyeCareTint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class HudMode { NONE, BRIGHTNESS, VOLUME, SEEK, DOUBLE_TAP_BACK, DOUBLE_TAP_FWD }

@OptIn(UnstableApi::class)
@ExperimentalMaterial3Api
@Composable
fun PlayerScreen(
    player: ExoPlayer?,
    state: PlaybackUiState,
    playerPrefs: PlayerPreferences,
    dspConfig: SilkDspConfig,
    dspStatus: SilkEngineStatus,
    spatialStatus: SpatialStatus,
    audioRoute: AudioOutputRoute,
    customPresets: List<CustomEqPresetEntity>,
    storyboardFrames: List<StoryboardFrame>,
    isGeneratingStoryboard: Boolean,
    sceneBookmarks: List<SceneBookmarkEntity>,
    isInPipMode: Boolean,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSkipIntro85s: () -> Unit,
    onSmartReplay7s: () -> Unit,
    onToggleAudioOnlyMode: () -> Unit,
    onToggleQuickHear: () -> Unit,
    onSetAbA: () -> Unit,
    onSetAbB: () -> Unit,
    onClearAbLoop: () -> Unit,
    onClipMp4: () -> Unit,
    onExtractM4a: () -> Unit,
    onRequestStoryboard: () -> Unit,
    onAddSceneBookmark: (String) -> Unit,
    onDeleteSceneBookmark: (Int) -> Unit,
    onBeamCurrentMedia: (Uri, String, String) -> Unit,
    onStartHold2x: () -> Unit,
    onStopHold2x: () -> Unit,
    onPlayNext: () -> Unit,
    onPlayPrevious: () -> Unit,
    onCancelNextCountdown: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectAudioTrack: (TrackOption) -> Unit,
    onSelectSubtitleTrack: (TrackOption) -> Unit,
    onLoadExternalSubtitle: (Uri, Boolean) -> Unit,
    onClearSecondarySubtitle: () -> Unit,
    onSelectVisualProfile: (VisualProfile) -> Unit,
    onSelectAspectRatio: (AspectRatioMode) -> Unit,
    onUpdateSubtitleStyle: (SubtitleStyleConfig) -> Unit,
    onSetSleepTimer: (SleepTimerOption) -> Unit,
    onSetDoubleTapSeconds: (Int) -> Unit,
    onSetAutoNextEpisode: (Boolean) -> Unit,
    onSelectAudioPreset: (AudioPreset) -> Unit,
    onUpdateDspConfig: ((SilkDspConfig) -> SilkDspConfig) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onApplyCustomPreset: (CustomEqPresetEntity) -> Unit,
    onDeleteCustomPreset: (Int) -> Unit,
    onToggleSpatializer: (Boolean) -> Unit,
    onToggleAmbientKnock: (Boolean) -> Unit,
    onOpenBtSyncWizard: () -> Unit,
    onToggleAdaptSound: (Boolean) -> Unit = {},
    onOpenHearingWizard: () -> Unit = {},
    bassHapticsStatus: String = "Off",
    onSelectBassHaptics: (BassHapticsIntensity) -> Unit = {},
    onToggleSkipSilence: (Boolean) -> Unit = {},
    onSavePictureGradingCsv: (String) -> Unit = {},
    watchTogetherState: WatchTogetherState = WatchTogetherState(),
    onOpenWatchTogether: () -> Unit = {},
    onControlsVisibilityChanged: (Boolean) -> Unit = {},
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var showAudioDspSheet by remember { mutableStateOf(false) }
    var showAudioTracksSheet by remember { mutableStateOf(false) }
    var showSubtitlesSheet by remember { mutableStateOf(false) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showDialogueFinderSheet by remember { mutableStateOf(false) }
    var showStoryboardSheet by remember { mutableStateOf(false) }
    var showChaptersSheet by remember { mutableStateOf(false) }
    var showClipSheet by remember { mutableStateOf(false) }
    var showNerdStats by remember { mutableStateOf(false) }
    var selectedSubtitleLine by remember { mutableStateOf<String?>(null) }
    var isLandscapeForced by remember { mutableStateOf(false) }
    var pickSecondarySub by remember { mutableStateOf(false) }
    var gradingConfig by remember(playerPrefs.pictureGradingCsv) {
        mutableStateOf(PictureGradingConfig.decodeCsv(playerPrefs.pictureGradingCsv))
    }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    // Sub-Zero Night Dimmer: negative brightness values add smooth dark screen overlay (0..0.78f)
    var virtualBrightness by remember { mutableFloatStateOf(0.5f) } // -0.6f .. 1.0f
    val nightDimmerAlpha = if (virtualBrightness < 0.02f) {
        ((-virtualBrightness) / 0.6f * 0.76f).coerceIn(0f, 0.76f)
    } else 0f

    var ambilightPalette by remember { mutableStateOf(AmbilightPalette()) }

    var hudMode by remember { mutableStateOf(HudMode.NONE) }
    var hudValue by remember { mutableFloatStateOf(0f) }
    var seekDeltaMs by remember { mutableLongStateOf(0L) }
    var seekPreviewPosMs by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableFloatStateOf(0f) }

    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onLoadExternalSubtitle(uri, pickSecondarySub)
    }

    // Report controls visibility so PlaybackManager throttles polling (500ms visible / 1000ms hidden)
    LaunchedEffect(controlsVisible) {
        try { onControlsVisibilityChanged(controlsVisible) } catch (_: Throwable) {}
    }
    DisposableEffect(Unit) {
        onDispose {
            try { onControlsVisibilityChanged(false) } catch (_: Throwable) {}
        }
    }

    // OLED Ambilight Edge Glow sampler (strictly OFF by default; throttled to 750ms only while actively playing)
    LaunchedEffect(playerPrefs.ambilightEnabled, state.isPlaying, state.mediaUri, state.isAudioOnlyMode, isInPipMode) {
        try {
            if (!playerPrefs.ambilightEnabled || !state.isPlaying || !state.isVideo || state.isAudioOnlyMode || isInPipMode) {
                ambilightPalette = AmbilightPalette()
                return@LaunchedEffect
            }
            val uri = state.mediaUri?.let { Uri.parse(it) }
            while (true) {
                val sampled = try {
                    FrameTools.sampleAmbilight(
                        context = context,
                        videoSurfaceChild = playerViewRef?.videoSurfaceView,
                        mediaUri = uri,
                        positionMs = state.currentPositionMs
                    )
                } catch (_: Throwable) {
                    null
                }
                if (sampled != null) ambilightPalette = sampled
                delay(750L)
            }
        } catch (_: Throwable) {
        }
    }

    // Match Cinema Frame Rate (Android 11+ Surface.setFrameRate)
    LaunchedEffect(playerPrefs.matchFrameRateEnabled, state.videoFrameRate, playerViewRef) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sv = playerViewRef?.videoSurfaceView as? SurfaceView
                if (playerPrefs.matchFrameRateEnabled && state.videoFrameRate > 10f) {
                    sv?.holder?.surface?.setFrameRate(
                        state.videoFrameRate,
                        Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE
                    )
                } else {
                    sv?.holder?.surface?.setFrameRate(0f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
                }
            }
        } catch (_: Throwable) {
        }
    }

    val topGlow by animateColorAsState(
        if (playerPrefs.ambilightEnabled && state.isPlaying) Color(ambilightPalette.top) else Color.Transparent,
        tween(450),
        label = "ambi_top"
    )
    val bottomGlow by animateColorAsState(
        if (playerPrefs.ambilightEnabled && state.isPlaying) Color(ambilightPalette.bottom) else Color.Transparent,
        tween(450),
        label = "ambi_bot"
    )

    val subtitleMetaText by remember(state.subtitle, state.isStream, dspConfig.preset, state.hasAbLoop, playerPrefs.ambilightEnabled) {
        derivedStateOf {
            buildString {
                append(state.subtitle.ifBlank { if (state.isStream) "Stream" else "Local Media" })
                if (dspConfig.preset != AudioPreset.NORMAL) append(" • ${dspConfig.preset.shortName}")
                if (state.hasAbLoop) append(" • A–B")
                if (playerPrefs.ambilightEnabled) append(" • Ambilight")
            }
        }
    }

    // Keep system bars immersive during playback, restore cleanly on exit (FLAG_SECURE remains OFF!)
    DisposableEffect(activity, view) {
        if (activity != null) {
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val controller = WindowCompat.getInsetsController(act.window, view)
                controller.show(WindowInsetsCompat.Type.systemBars())
                val lp = act.window.attributes
                lp.screenBrightness = -1f
                act.window.attributes = lp
            }
        }
    }

    val anySheetOpen = showAudioDspSheet || showAudioTracksSheet || showSubtitlesSheet ||
        showOptionsSheet || showDialogueFinderSheet || showStoryboardSheet || showChaptersSheet || showClipSheet

    LaunchedEffect(controlsVisible, state.isPlaying, isScrubbing, anySheetOpen) {
        if (controlsVisible && state.isPlaying && !isScrubbing && !anySheetOpen) {
            delay(4000L)
            controlsVisible = false
        }
    }

    LaunchedEffect(hudMode, hudValue, seekDeltaMs) {
        if (hudMode != HudMode.NONE && hudMode != HudMode.SEEK) {
            delay(950L)
            hudMode = HudMode.NONE
        }
    }

    BackHandler {
        when {
            showAudioDspSheet -> showAudioDspSheet = false
            showAudioTracksSheet -> showAudioTracksSheet = false
            showSubtitlesSheet -> showSubtitlesSheet = false
            showOptionsSheet -> showOptionsSheet = false
            showDialogueFinderSheet -> showDialogueFinderSheet = false
            showStoryboardSheet -> showStoryboardSheet = false
            showChaptersSheet -> showChaptersSheet = false
            showClipSheet -> showClipSheet = false
            isLocked -> controlsVisible = !controlsVisible
            else -> onBack()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val isCompactHeight = maxHeight < 500.dp
        val isUltraCompact = maxHeight < 360.dp

        // Optional OLED Ambilight Radial Backlight behind letterbox bars (only rendered when enabled & playing)
        if (playerPrefs.ambilightEnabled && state.isPlaying && state.isVideo && !state.isAudioOnlyMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(listOf(topGlow.copy(alpha = 0.40f), Color.Transparent, bottomGlow.copy(alpha = 0.40f)))
                    )
            )
        }

        // Video Surface Layer (or Pocket Audio offload view)
        if (state.isVideo && !state.isAudioOnlyMode && player != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        keepScreenOn = false
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    }.also { playerViewRef = it }
                },
                update = { pv ->
                    try {
                        playerViewRef = pv
                        if (pv.player !== player) pv.player = player
                        // Release keepScreenOn immediately when paused or in Pocket Audio mode
                        pv.keepScreenOn = state.isPlaying && state.isVideo && !state.isAudioOnlyMode
                        pv.resizeMode = when (playerPrefs.aspectRatioMode) {
                            AspectRatioMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            AspectRatioMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            AspectRatioMode.CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            AspectRatioMode.RATIO_16_9 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
                            AspectRatioMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val filter = buildVisualColorFilter(playerPrefs.visualProfile, gradingConfig)
                            pv.setRenderEffect(
                                if (filter != null) RenderEffect.createColorFilterEffect(filter) else null
                            )
                        }
                    } catch (_: Throwable) {
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    }
            )
        } else {
            // Audio-only / Pocket Audio Offload visualization
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.radialGradient(listOf(AuroraCyan.copy(alpha = 0.16f), ObsidianBlack))),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(32.dp)
                ) {
                    SilkWaveRibbon(
                        active = state.isPlaying,
                        modifier = Modifier.fillMaxWidth(0.75f).height(72.dp)
                    )
                    if (state.isAudioOnlyMode) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = AuroraCyan.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.5f))
                        ) {
                            Text(
                                "Pocket Audio Mode • Video Decoder Off",
                                style = MaterialTheme.typography.labelLarge,
                                color = AuroraCyan,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Text(state.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, color = Color.White)
                    Text(state.subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Warm Eye-Care overlay
        if (playerPrefs.visualProfile == VisualProfile.WARM_EYE_CARE) {
            Box(modifier = Modifier.fillMaxSize().background(WarmEyeCareTint))
        }

        // Secondary Dual Subtitle Overlay (Top)
        if (state.activeSecondaryCueText.isNotBlank() && !isInPipMode) {
            val subStyle = playerPrefs.subtitleStyle
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 24.dp, vertical = if (controlsVisible) 74.dp else 18.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = subStyle.bgOpacity))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = state.activeSecondaryCueText,
                    style = TextStyle(
                        fontSize = (subStyle.fontSizeSp * 0.9f).sp,
                        color = ChampagneGold,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        shadow = if (subStyle.hasShadow) Shadow(Color.Black, Offset(2f, 2f), 6f) else null
                    )
                )
            }
        }

        // Primary External Styled Subtitles Overlay (Bottom) — tap to Copy / Search / Resume
        if (state.activeCueText.isNotBlank() && !isInPipMode) {
            val subStyle = playerPrefs.subtitleStyle
            Surface(
                onClick = {
                    val wasPlaying = state.isPlaying
                    if (wasPlaying) onTogglePlayPause()
                    selectedSubtitleLine = state.activeCueText
                },
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = subStyle.bgOpacity),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = if (controlsVisible) 164.dp else 32.dp)
                    .testTag("active_subtitle_overlay")
            ) {
                Text(
                    text = state.activeCueText,
                    style = TextStyle(
                        fontSize = subStyle.fontSizeSp.sp,
                        color = subStyle.textColor,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        shadow = if (subStyle.hasShadow) Shadow(Color.Black, Offset(2f, 2f), 6f) else null
                    ),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Unified Touch Gesture Layer (Tap, Double-Tap ±10s, Long-Press 2x, Sub-Zero Bright / Vol, Seek, Pinch-Zoom)
        if (!isInPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isLocked, playerPrefs.doubleTapSeekSeconds) {
                        detectTapGestures(
                            onTap = { controlsVisible = !controlsVisible },
                            onDoubleTap = { offset ->
                                if (isLocked) return@detectTapGestures
                                val stepMs = playerPrefs.doubleTapSeekSeconds * 1000L
                                if (offset.x < size.width / 2f) {
                                    onSeekBy(-stepMs); hudMode = HudMode.DOUBLE_TAP_BACK
                                } else {
                                    onSeekBy(stepMs); hudMode = HudMode.DOUBLE_TAP_FWD
                                }
                            },
                            onLongPress = { if (!isLocked) onStartHold2x() },
                            onPress = { tryAwaitRelease(); onStopHold2x() }
                        )
                    }
                    .pointerInput(isLocked, state.durationMs) {
                        if (isLocked) return@pointerInput
                        awaitPointerEventScope {
                            var startPos = Offset.Zero
                            var tracking = false
                            var axis = 0
                            var startBright = 0.5f
                            var startVol = 0
                            var basePosMs = 0L

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount > 1) {
                                    tracking = false; axis = 0
                                    if (hudMode == HudMode.SEEK) hudMode = HudMode.NONE
                                    continue
                                }
                                val change = event.changes.firstOrNull() ?: continue
                                when {
                                    event.type == PointerEventType.Press -> {
                                        startPos = change.position
                                        tracking = true
                                        axis = 0
                                        basePosMs = state.currentPositionMs
                                        startBright = virtualBrightness
                                        startVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    }
                                    event.type == PointerEventType.Move && tracking && change.pressed -> {
                                        val dx = change.position.x - startPos.x
                                        val dy = change.position.y - startPos.y
                                        if (axis == 0 && (abs(dx) > 28f || abs(dy) > 28f)) {
                                            axis = if (abs(dx) > abs(dy)) 1 else if (startPos.x < size.width / 2f) 2 else 3
                                            onStopHold2x()
                                        }
                                        when (axis) {
                                            1 -> {
                                                val totalDeltaMs = ((dx / size.width.toFloat()) * 120_000f).toLong()
                                                seekDeltaMs = totalDeltaMs
                                                seekPreviewPosMs = (basePosMs + totalDeltaMs).coerceIn(0L, state.durationMs.coerceAtLeast(1L))
                                                hudMode = HudMode.SEEK
                                                change.consume()
                                            }
                                            2 -> {
                                                // Sub-zero dimmer allows swiping down to -0.6f for pitch-dark comfort
                                                val nextBright = (startBright + (-dy / (size.height * 0.68f))).coerceIn(-0.6f, 1f)
                                                virtualBrightness = nextBright
                                                activity?.let { act ->
                                                    val lp = act.window.attributes
                                                    lp.screenBrightness = nextBright.coerceIn(0.01f, 1f)
                                                    act.window.attributes = lp
                                                }
                                                hudMode = HudMode.BRIGHTNESS
                                                hudValue = nextBright
                                                change.consume()
                                            }
                                            3 -> {
                                                val fraction = (startVol.toFloat() / maxVolume) + (-dy / (size.height * 0.72f))
                                                val clamped = fraction.coerceIn(0f, 1f)
                                                val targetVol = (clamped * maxVolume).roundToInt()
                                                try { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0) } catch (_: Throwable) {}
                                                hudMode = HudMode.VOLUME
                                                hudValue = clamped
                                                change.consume()
                                            }
                                        }
                                    }
                                    event.type == PointerEventType.Release || !change.pressed -> {
                                        if (axis == 1 && abs(seekDeltaMs) > 400L) onSeekTo(seekPreviewPosMs)
                                        if (hudMode == HudMode.SEEK) hudMode = HudMode.NONE
                                        tracking = false; axis = 0
                                    }
                                }
                            }
                        }
                    }
                    .pointerInput(isLocked) {
                        if (isLocked) return@pointerInput
                        detectTransformGestures { _, pan, zoom, _ ->
                            if (zoom != 1f || zoomScale > 1.02f) {
                                val nextZoom = (zoomScale * zoom).coerceIn(1f, 3.2f)
                                zoomScale = nextZoom
                                panOffset = if (nextZoom <= 1.02f) Offset.Zero else panOffset + pan
                            }
                        }
                    }
            )
        }

        // Sub-Zero Night Dimmer & Sleep Timer 30s Fade-out Overlays
        val combinedDimAlpha = maxOf(nightDimmerAlpha, state.sleepFadeDimmerAlpha)
        if (combinedDimAlpha > 0.01f) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = combinedDimAlpha)))
        }

        if (state.isBuffering) {
            CircularProgressIndicator(color = AuroraCyan, modifier = Modifier.align(Alignment.Center).size(48.dp))
        }

        // Live Stream Auto-Reconnect Pill
        AnimatedVisibility(
            visible = state.liveReconnectAttempt > 0 && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 104.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = GlassSurface,
                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.7f))
            ) {
                Text(
                    text = "Reconnecting live stream (${state.liveReconnectAttempt}/3)…",
                    style = MaterialTheme.typography.labelMedium,
                    color = ChampagneGold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Interactive Tap-to-Copy Subtitle Line Pill
        AnimatedVisibility(
            visible = selectedSubtitleLine != null && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = if (controlsVisible) 222.dp else 94.dp)
        ) {
            val line = selectedSubtitleLine.orEmpty()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceElevated.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.65f)),
                modifier = Modifier.testTag("subtitle_action_pill")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            clipboard.setText(AnnotatedString(line))
                            onShowMessage("Copied subtitle line")
                            selectedSubtitleLine = null
                            if (!state.isPlaying) onTogglePlayPause()
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = AuroraCyan, modifier = Modifier.size(16.dp))
                            Text(" Copy", color = AuroraCyan)
                        }
                        TextButton(onClick = {
                            runCatching {
                                val searchUri = AndroidUri.parse("https://www.google.com/search?q=" + AndroidUri.encode("define $line"))
                                context.startActivity(Intent(Intent.ACTION_VIEW, searchUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }.onFailure {
                                onShowMessage("No browser available to search")
                            }
                            selectedSubtitleLine = null
                        }) {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(16.dp))
                            Text(" Search", color = ChampagneGold)
                        }
                        TextButton(onClick = {
                            selectedSubtitleLine = null
                            if (!state.isPlaying) onTogglePlayPause()
                        }) {
                            Text("Resume", color = Color.White)
                        }
                    }
                }
            }
        }

        // Translucent Stats for Nerds Diagnostic HUD
        AnimatedVisibility(
            visible = showNerdStats && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 12.dp, top = 66.dp)
        ) {
            NerdStatsOverlay(
                player = player,
                audioRoute = audioRoute,
                activePreset = dspConfig.preset,
                dspBackend = dspStatus.backend,
                bassHapticsStatus = bassHapticsStatus,
                onClose = { showNerdStats = false }
            )
        }

        // Ambient Knock / Call Alert visual pulse
        AnimatedVisibility(
            visible = state.ambientKnockPulse && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 60.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = ChampagneGold.copy(alpha = 0.92f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Hearing, contentDescription = null, tint = OnAuroraCyan, modifier = Modifier.size(18.dp))
                    Text("Sound Detected Nearby • Audio Ducked", style = MaterialTheme.typography.labelLarge, color = OnAuroraCyan)
                }
            }
        }

        // Hold 2x / Smart Replay Status Pill
        AnimatedVisibility(
            visible = (state.isHolding2x || state.isSmartReplayActive) && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 18.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = GlassSurface,
                border = BorderStroke(1.dp, (if (state.isSmartReplayActive) ChampagneGold else AuroraCyan).copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        if (state.isSmartReplayActive) Icons.Rounded.Replay else Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = if (state.isSmartReplayActive) ChampagneGold else AuroraCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        if (state.isSmartReplayActive) "Smart Dialogue Boost (10s)" else "${playerPrefs.holdSpeedMultiplier}x Speed",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (state.isSmartReplayActive) ChampagneGold else AuroraCyan
                    )
                }
            }
        }

        // Transient HUD Pills
        AnimatedVisibility(
            visible = hudMode != HudMode.NONE && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            when (hudMode) {
                HudMode.BRIGHTNESS -> HudGaugePill(
                    icon = Icons.Rounded.BrightnessHigh,
                    label = if (hudValue < 0f) "Dim ${(hudValue * 100).roundToInt()}%" else "${(hudValue * 100).roundToInt()}%",
                    progress = hudValue.coerceIn(0f, 1f),
                    accent = ChampagneGold
                )
                HudMode.VOLUME -> HudGaugePill(
                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                    label = "${(hudValue * 100).roundToInt()}%",
                    progress = hudValue,
                    accent = AuroraCyan
                )
                HudMode.SEEK -> Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = GlassSurface,
                    border = BorderStroke(1.dp, GlassBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("${if (seekDeltaMs >= 0) "+" else "-"}${formatTimeMs(abs(seekDeltaMs))}", style = MaterialTheme.typography.headlineMedium, color = AuroraCyan)
                        Text("${formatTimeMs(seekPreviewPosMs)} / ${formatTimeMs(state.durationMs)}", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }
                HudMode.DOUBLE_TAP_BACK -> HudIconPill(Icons.Rounded.FastRewind, "-${playerPrefs.doubleTapSeekSeconds}s")
                HudMode.DOUBLE_TAP_FWD -> HudIconPill(Icons.Rounded.FastForward, "+${playerPrefs.doubleTapSeekSeconds}s")
                HudMode.NONE -> Unit
            }
        }

        // Auto-Next Episode Countdown Card
        AnimatedVisibility(
            visible = state.nextEpisodeCountdownSec != null && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = 156.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = GlassSurface,
                border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Next in ${state.nextEpisodeCountdownSec ?: 0}s", style = MaterialTheme.typography.labelMedium, color = AuroraCyan)
                    Text(state.nextEpisodeTitle.orEmpty(), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onPlayNext,
                            colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) { Text("Play Now") }
                        TextButton(onClick = onCancelNextCountdown) { Text("Cancel") }
                    }
                }
            }
        }

        // Error Banner
        state.errorMessage?.let { msg ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfaceElevated,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                modifier = Modifier.align(Alignment.Center).padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(msg, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    Button(onClick = onBack) { Text("Back to Library") }
                }
            }
        }

        // Screen Lock Pill
        if (isLocked && controlsVisible && !isInPipMode) {
            Surface(
                onClick = { isLocked = false },
                shape = RoundedCornerShape(50),
                color = GlassSurface,
                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.6f)),
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 24.dp).testTag("player_unlock_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = "Unlock screen", tint = ChampagneGold)
                    Text("Tap to Unlock", style = MaterialTheme.typography.labelLarge, color = ChampagneGold)
                }
            }
        }

        // Full Glassmorphic Controls Overlay (compact cinema layout on landscape phones)
        AnimatedVisibility(
            visible = controlsVisible && !isLocked && !isInPipMode,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize()
        ) {
            val topBtnSize = if (isCompactHeight) 36.dp else 40.dp
            val topIconSize = if (isCompactHeight) 19.dp else 21.dp
            val bottomBtnSize = if (isCompactHeight) 36.dp else 40.dp

            Box(modifier = Modifier.fillMaxSize()) {
                // Sleek Compact Top Bar
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(ObsidianBlack.copy(alpha = 0.86f), Color.Transparent)))
                        .statusBarsPadding()
                        .padding(
                            horizontal = if (isCompactHeight) 6.dp else 8.dp,
                            vertical = if (isCompactHeight) 2.dp else 6.dp
                        )
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.size(topBtnSize).testTag("player_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(topIconSize))
                        }
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                            Text(
                                text = state.title.ifBlank { "CineSilk Player" },
                                fontSize = if (isCompactHeight) 14.sp else 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 16.sp
                            )
                            if (!isUltraCompact) {
                                Text(
                                    text = subtitleMetaText,
                                    fontSize = 11.sp,
                                    color = AuroraCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 13.sp
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val uri = state.mediaUri?.let { Uri.parse(it) }
                                    val res = FrameTools.captureAndSaveSnapshot(
                                        context,
                                        playerViewRef?.videoSurfaceView,
                                        uri,
                                        state.currentPositionMs,
                                        state.title
                                    )
                                    onShowMessage(
                                        if (res.isSuccess) "Saved snapshot to Pictures/CineSilk/"
                                        else "Snapshot failed: ${res.exceptionOrNull()?.localizedMessage}"
                                    )
                                }
                            },
                            modifier = Modifier.size(topBtnSize).testTag("player_snapshot_button")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = "Save frame snapshot", tint = Color.White, modifier = Modifier.size(topIconSize))
                        }
                        IconButton(
                            onClick = { showAudioTracksSheet = true },
                            modifier = Modifier.size(topBtnSize).testTag("player_audio_track_button")
                        ) {
                            Icon(Icons.Rounded.Audiotrack, contentDescription = "Audio track", tint = Color.White, modifier = Modifier.size(topIconSize))
                        }
                        IconButton(
                            onClick = { showSubtitlesSheet = true },
                            modifier = Modifier.size(topBtnSize).testTag("player_subtitles_button")
                        ) {
                            Icon(
                                Icons.Rounded.ClosedCaption,
                                contentDescription = "Subtitles",
                                tint = if (state.externalSubtitleName != null || state.secondarySubtitleName != null) ChampagneGold else Color.White,
                                modifier = Modifier.size(topIconSize)
                            )
                        }
                        IconButton(
                            onClick = { showAudioDspSheet = true },
                            modifier = Modifier.size(topBtnSize).testTag("player_silk_dsp_button")
                        ) {
                            Icon(
                                Icons.Rounded.GraphicEq,
                                contentDescription = "Silk Audio DSP",
                                tint = if (dspConfig.preset != AudioPreset.NORMAL) AuroraCyan else Color.White,
                                modifier = Modifier.size(topIconSize)
                            )
                        }
                        IconButton(
                            onClick = { showOptionsSheet = true },
                            modifier = Modifier.size(topBtnSize).testTag("player_options_button")
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = "More options", tint = Color.White, modifier = Modifier.size(topIconSize))
                        }
                    }
                }

                // Compact Bottom Controls Overlay
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.90f))))
                        .navigationBarsPadding()
                        .padding(
                            horizontal = if (isCompactHeight) 10.dp else 14.dp,
                            vertical = if (isCompactHeight) 4.dp else 8.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 3.dp else 6.dp)
                ) {
                    // Single-line compact translucent Action Pills Row
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(ObsidianBlack.copy(alpha = 0.42f))
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item {
                            QuickPill(label = "+85s Intro", icon = Icons.Rounded.FastForward, active = false, compact = isCompactHeight, onClick = onSkipIntro85s)
                        }
                        item {
                            QuickPill(label = "Replay 7s", icon = Icons.Rounded.Replay, active = state.isSmartReplayActive, accent = ChampagneGold, compact = isCompactHeight, onClick = onSmartReplay7s)
                        }
                        item {
                            QuickPill(label = if (state.isAudioOnlyMode) "Video Off" else "Pocket Audio", icon = Icons.Rounded.Headphones, active = state.isAudioOnlyMode, compact = isCompactHeight, onClick = onToggleAudioOnlyMode)
                        }
                        item {
                            QuickPill(label = if (state.isQuickHearActive) "Resume" else "Quick-Hear", icon = Icons.Rounded.Hearing, active = state.isQuickHearActive, accent = ChampagneGold, compact = isCompactHeight, onClick = onToggleQuickHear)
                        }
                        item {
                            QuickPill(label = "Storyboard", icon = Icons.Rounded.GridView, active = false, compact = isCompactHeight, onClick = { showStoryboardSheet = true })
                        }
                        if (state.chapters.isNotEmpty()) {
                            item {
                                QuickPill(label = "Chapters (${state.chapters.size})", icon = Icons.Rounded.FormatListNumbered, active = false, compact = isCompactHeight, onClick = { showChaptersSheet = true })
                            }
                        }
                        item {
                            QuickPill(label = if (state.hasAbLoop) "A–B On" else "A–B / Clip", icon = Icons.Rounded.Repeat, active = state.hasAbLoop, compact = isCompactHeight, onClick = { showClipSheet = true })
                        }
                        item {
                            QuickPill(
                                label = if (watchTogetherState.active) "Synced • ${watchTogetherState.peerCount}" else "Watch Party",
                                icon = Icons.Rounded.Group,
                                active = watchTogetherState.active,
                                accent = AuroraCyan,
                                compact = isCompactHeight,
                                onClick = onOpenWatchTogether
                            )
                        }
                        item {
                            QuickPill(
                                label = "Stats",
                                icon = Icons.Rounded.Insights,
                                active = showNerdStats,
                                accent = ChampagneGold,
                                compact = isCompactHeight,
                                onClick = { showNerdStats = !showNerdStats }
                            )
                        }
                        if (state.mediaUri != null && !state.isStream) {
                            item {
                                QuickPill(label = "Beam TV", icon = Icons.Rounded.CastConnected, active = false, compact = isCompactHeight, onClick = {
                                    onBeamCurrentMedia(Uri.parse(state.mediaUri), state.title, if (state.isVideo) "video/mp4" else "audio/mpeg")
                                })
                            }
                        }
                    }

                    // Isolated Slim Seekbar Row (prevents full PlayerScreen recomposition during scrub)
                    CompactSeekbarRow(
                        currentPositionMs = state.currentPositionMs,
                        durationMs = state.durationMs,
                        chapters = state.chapters,
                        isScrubbing = isScrubbing,
                        scrubPositionMs = scrubPositionMs,
                        compact = isCompactHeight,
                        onScrubChange = { isScrubbing = true; scrubPositionMs = it },
                        onScrubFinished = { isScrubbing = false; onSeekTo(scrubPositionMs.toLong()) }
                    )

                    // Compact Primary Playback Controls Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { isLocked = true }, modifier = Modifier.size(bottomBtnSize).testTag("player_lock_button")) {
                                Icon(Icons.Rounded.Lock, contentDescription = "Lock screen", tint = Color.White, modifier = Modifier.size(topIconSize))
                            }
                            IconButton(
                                onClick = {
                                    isLandscapeForced = !isLandscapeForced
                                    activity?.requestedOrientation = if (isLandscapeForced) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                },
                                modifier = Modifier.size(bottomBtnSize).testTag("player_rotate_button")
                            ) {
                                Icon(Icons.Rounded.ScreenRotation, contentDescription = "Rotate screen", tint = Color.White, modifier = Modifier.size(topIconSize))
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 10.dp)) {
                            IconButton(onClick = onPlayPrevious, enabled = state.hasPrevInQueue, modifier = Modifier.size(bottomBtnSize)) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = if (state.hasPrevInQueue) Color.White else Color.White.copy(alpha = 0.3f), modifier = Modifier.size(if (isCompactHeight) 24.dp else 28.dp))
                            }
                            Surface(
                                onClick = onTogglePlayPause,
                                shape = CircleShape,
                                color = AuroraCyan,
                                modifier = Modifier.size(if (isCompactHeight) 40.dp else 52.dp).testTag("player_play_pause_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                                        tint = OnAuroraCyan,
                                        modifier = Modifier.size(if (isCompactHeight) 24.dp else 30.dp)
                                    )
                                }
                            }
                            IconButton(onClick = onPlayNext, enabled = state.hasNextInQueue, modifier = Modifier.size(bottomBtnSize)) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = if (state.hasNextInQueue) Color.White else Color.White.copy(alpha = 0.3f), modifier = Modifier.size(if (isCompactHeight) 24.dp else 28.dp))
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    zoomScale = 1f; panOffset = Offset.Zero
                                    onSelectAspectRatio(playerPrefs.aspectRatioMode.next())
                                },
                                modifier = Modifier.size(bottomBtnSize).testTag("player_aspect_button")
                            ) {
                                Icon(Icons.Rounded.AspectRatio, contentDescription = "Aspect ratio", tint = Color.White, modifier = Modifier.size(topIconSize))
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                IconButton(onClick = onEnterPip, modifier = Modifier.size(bottomBtnSize).testTag("player_pip_button")) {
                                    Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "Picture in picture", tint = Color.White, modifier = Modifier.size(topIconSize))
                                }
                            }
                        }
                    }

                    // Compact 1-Tap Silk Preset Bar (32.dp height, 12.sp text)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(AudioPreset.NORMAL, AudioPreset.EARBUDS_SILK, AudioPreset.CRYSTAL_DIALOGUE, AudioPreset.NIGHT_CINEMA).forEach { preset ->
                            val selected = dspConfig.preset == preset
                            Surface(
                                onClick = { onSelectAudioPreset(preset) },
                                shape = RoundedCornerShape(50),
                                color = if (selected) AuroraCyan.copy(alpha = 0.24f) else ObsidianBlack.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, if (selected) AuroraCyan else GlassBorder.copy(alpha = 0.6f)),
                                modifier = Modifier.weight(1f).height(32.dp).testTag("player_quick_preset_${preset.id}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = preset.shortName,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) AuroraCyan else Color.White.copy(alpha = 0.88f),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAudioDspSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAudioDspSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceElevated
        ) {
            SilkAudioPanel(
                config = dspConfig,
                engineStatus = dspStatus,
                audioRoute = audioRoute,
                customPresets = customPresets,
                onSelectPreset = onSelectAudioPreset,
                onUpdateConfig = onUpdateDspConfig,
                onSaveCustomPreset = onSaveCustomPreset,
                onApplyCustomPreset = onApplyCustomPreset,
                onDeleteCustomPreset = onDeleteCustomPreset,
                spatializerEnabled = playerPrefs.spatializerEnabled,
                spatialBackendLabel = spatialStatus.backend,
                onToggleSpatializer = onToggleSpatializer,
                onOpenBtSyncWizard = onOpenBtSyncWizard,
                ambientKnockEnabled = playerPrefs.ambientKnockAlertEnabled,
                onToggleAmbientKnock = onToggleAmbientKnock,
                adaptSoundEnabled = playerPrefs.adaptSoundEnabled,
                onToggleAdaptSound = onToggleAdaptSound,
                onOpenHearingWizard = onOpenHearingWizard,
                bassHapticsIntensity = playerPrefs.bassHapticsIntensity,
                bassHapticsStatus = bassHapticsStatus,
                onSelectBassHaptics = onSelectBassHaptics,
                showHeroBanner = false,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxHeight(0.84f)
            )
        }
    }

    if (showAudioTracksSheet) {
        AudioTracksBottomSheet(tracks = state.audioTracks, onSelect = onSelectAudioTrack, onDismiss = { showAudioTracksSheet = false })
    }

    if (showSubtitlesSheet) {
        SubtitlesBottomSheet(
            tracks = state.subtitleTracks,
            externalSubtitleName = state.externalSubtitleName,
            secondarySubtitleName = state.secondarySubtitleName,
            style = playerPrefs.subtitleStyle,
            onSelectTrack = onSelectSubtitleTrack,
            onPickExternalSubtitle = { pickSecondarySub = false; subtitlePicker.launch(arrayOf("*/*")) },
            onPickSecondarySubtitle = { pickSecondarySub = true; subtitlePicker.launch(arrayOf("*/*")) },
            onClearSecondarySubtitle = onClearSecondarySubtitle,
            onOpenDialogueFinder = { showDialogueFinderSheet = true },
            onUpdateStyle = onUpdateSubtitleStyle,
            onDismiss = { showSubtitlesSheet = false }
        )
    }

    if (showOptionsSheet) {
        VisualAndOptionsSheet(
            currentSpeed = state.playbackSpeed,
            currentVisualProfile = playerPrefs.visualProfile,
            sleepTimerRemainingSec = state.sleepTimerRemainingSec,
            doubleTapSeconds = playerPrefs.doubleTapSeekSeconds,
            autoNextEpisode = playerPrefs.autoNextEpisode,
            skipSilenceEnabled = playerPrefs.skipSilenceEnabled,
            pictureGrading = gradingConfig,
            onSelectSpeed = onSelectSpeed,
            onSelectVisualProfile = onSelectVisualProfile,
            onSelectSleepTimer = onSetSleepTimer,
            onSetDoubleTapSeconds = onSetDoubleTapSeconds,
            onSetAutoNextEpisode = onSetAutoNextEpisode,
            onToggleSkipSilence = onToggleSkipSilence,
            onUpdatePictureGrading = { gradingConfig = it },
            onSavePictureGrading = {
                gradingConfig = it
                onSavePictureGradingCsv(it.encodeCsv())
                onShowMessage("Saved custom cinema look")
            },
            onDismiss = { showOptionsSheet = false }
        )
    }

    if (showDialogueFinderSheet) {
        DialogueFinderSheet(
            cues = state.externalSubtitleCues + state.secondarySubtitleCues,
            onJumpToMs = onSeekTo,
            onLoadSubtitle = { pickSecondarySub = false; subtitlePicker.launch(arrayOf("*/*")) },
            onDismiss = { showDialogueFinderSheet = false }
        )
    }

    if (showStoryboardSheet) {
        StoryboardAndBookmarksSheet(
            frames = storyboardFrames,
            isGenerating = isGeneratingStoryboard,
            bookmarks = sceneBookmarks,
            currentPositionMs = state.currentPositionMs,
            onRequestGenerate = onRequestStoryboard,
            onJumpToMs = onSeekTo,
            onAddBookmark = onAddSceneBookmark,
            onDeleteBookmark = onDeleteSceneBookmark,
            onDismiss = { showStoryboardSheet = false }
        )
    }

    if (showChaptersSheet) {
        ChaptersBottomSheet(
            chapters = state.chapters,
            currentPositionMs = state.currentPositionMs,
            onJumpToMs = onSeekTo,
            onDismiss = { showChaptersSheet = false }
        )
    }

    if (showClipSheet) {
        ClipAndAbRepeatSheet(
            abStartMs = state.abStartMs,
            abEndMs = state.abEndMs,
            currentPositionMs = state.currentPositionMs,
            onSetA = onSetAbA,
            onSetB = onSetAbB,
            onClearLoop = onClearAbLoop,
            onClipMp4 = onClipMp4,
            onExtractM4a = onExtractM4a,
            onDismiss = { showClipSheet = false }
        )
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompactSeekbarRow(
    currentPositionMs: Long,
    durationMs: Long,
    chapters: List<com.example.player.ChapterMarker>,
    isScrubbing: Boolean,
    scrubPositionMs: Float,
    compact: Boolean,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit
) {
    val safeDuration = durationMs.coerceAtLeast(1000L).toFloat()
    val shownPos = if (isScrubbing) scrubPositionMs else currentPositionMs.toFloat().coerceIn(0f, safeDuration)
    val trackHeight = if (compact) 2.5.dp else 3.dp
    val thumbSize = if (compact) 11.dp else 13.dp

    Row(
        modifier = Modifier.fillMaxWidth().height(if (compact) 22.dp else 28.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = formatTimeMs(shownPos.toLong()),
            fontSize = 11.sp,
            color = Color.White,
            maxLines = 1
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Slider(
                value = shownPos,
                onValueChange = onScrubChange,
                onValueChangeFinished = onScrubFinished,
                valueRange = 0f..safeDuration,
                thumb = {
                    Box(
                        modifier = Modifier
                            .size(thumbSize)
                            .clip(CircleShape)
                            .background(AuroraCyan)
                    )
                },
                track = { sliderState ->
                    val frac = ((sliderState.value - sliderState.valueRange.start) /
                        (sliderState.valueRange.endInclusive - sliderState.valueRange.start).coerceAtLeast(1f))
                        .coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(trackHeight)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.24f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(frac)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(AuroraCyan)
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().height(if (compact) 20.dp else 26.dp).testTag("player_seek_slider")
            )
            if (chapters.isNotEmpty() && durationMs > 0L) {
                Canvas(modifier = Modifier.fillMaxWidth().height(6.dp).padding(horizontal = 6.dp)) {
                    chapters.forEach { ch ->
                        val frac = (ch.startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        drawCircle(color = ChampagneGold, radius = 3f, center = Offset(frac * size.width, size.height / 2f))
                    }
                }
            }
        }
        Text(
            text = formatTimeMs(durationMs),
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.78f),
            maxLines = 1
        )
    }
}

@Composable
private fun QuickPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    accent: Color = AuroraCyan,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (active) accent.copy(alpha = 0.24f) else ObsidianBlack.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, if (active) accent else GlassBorder.copy(alpha = 0.55f)),
        modifier = Modifier.height(if (compact) 28.dp else 30.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = if (active) accent else Color.White, modifier = Modifier.size(13.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = if (active) accent else Color.White,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HudGaugePill(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, progress: Float, accent: Color) {
    Surface(shape = RoundedCornerShape(18.dp), color = GlassSurface, border = BorderStroke(1.dp, GlassBorder)) {
        Row(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            Box(modifier = Modifier.width(96.dp).height(6.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.2f))) {
                Box(modifier = Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(accent))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
    }
}

@Composable
private fun HudIconPill(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    Surface(shape = RoundedCornerShape(50), color = GlassSurface, border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.6f))) {
        Row(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, tint = AuroraCyan)
            Text(label, style = MaterialTheme.typography.labelLarge, color = AuroraCyan)
        }
    }
}

private fun buildVisualColorFilter(profile: VisualProfile, grading: PictureGradingConfig): ColorMatrixColorFilter? {
    val base: ColorMatrix? = when (profile) {
        VisualProfile.NORMAL -> null
        VisualProfile.CINEMA -> ColorMatrix(floatArrayOf(1.06f, 0f, 0f, 0f, 4f, 0f, 1.02f, 0f, 0f, 0f, 0f, 0f, 0.96f, 0f, -4f, 0f, 0f, 0f, 1f, 0f))
        VisualProfile.VIVID -> {
            ColorMatrix().apply {
                setSaturation(1.28f)
                postConcat(ColorMatrix(floatArrayOf(1.08f, 0f, 0f, 0f, -6f, 0f, 1.08f, 0f, 0f, -6f, 0f, 0f, 1.08f, 0f, -6f, 0f, 0f, 0f, 1f, 0f)))
            }
        }
        VisualProfile.OLED_DEEP -> ColorMatrix(floatArrayOf(1.14f, 0f, 0f, 0f, -14f, 0f, 1.14f, 0f, 0f, -14f, 0f, 0f, 1.14f, 0f, -14f, 0f, 0f, 0f, 1f, 0f))
        VisualProfile.WARM_EYE_CARE -> ColorMatrix(floatArrayOf(1.02f, 0f, 0f, 0f, 6f, 0f, 0.96f, 0f, 0f, 2f, 0f, 0f, 0.80f, 0f, -6f, 0f, 0f, 0f, 1f, 0f))
    }

    val gradingMatrix: ColorMatrix? = if (grading.isNeutral) {
        null
    } else {
        val c = (grading.contrast + grading.crispness * 0.18f).coerceIn(0.5f, 1.9f)
        val b = grading.brightness + (1f - c) * 128f
        val s = (grading.saturation + grading.crispness * 0.08f).coerceIn(0f, 2f)
        val w = grading.warmth
        val sr = 0.2126f * (1f - s)
        val sg = 0.7152f * (1f - s)
        val sb = 0.0722f * (1f - s)
        val rGain = (1f + w * 0.45f).coerceIn(0.75f, 1.25f)
        val bGain = (1f - w * 0.45f).coerceIn(0.75f, 1.25f)
        ColorMatrix(
            floatArrayOf(
                (sr + s) * c * rGain, sg * c * rGain, sb * c * rGain, 0f, b,
                sr * c, (sg + s) * c, sb * c, 0f, b,
                sr * c * bGain, sg * c * bGain, (sb + s) * c * bGain, 0f, b,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    return when {
        base == null && gradingMatrix == null -> null
        base != null && gradingMatrix != null -> {
            base.postConcat(gradingMatrix)
            ColorMatrixColorFilter(base)
        }
        base != null -> ColorMatrixColorFilter(base)
        else -> ColorMatrixColorFilter(gradingMatrix!!)
    }
}
