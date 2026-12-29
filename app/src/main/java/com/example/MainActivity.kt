package com.example

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon as AndroidIcon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.annotation.RequiresApi
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.audio.AudioPreset
import com.example.audio.BassHapticsIntensity
import com.example.audio.BluetoothLatencyStore
import com.example.ui.CineSilkViewModel
import com.example.ui.components.BeamToTvDialog
import com.example.ui.components.BluetoothSyncWizardDialog
import com.example.ui.components.HearingCalibrationDialog
import com.example.ui.components.MiniNowPlayingBar
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.components.SilkAudioPanel
import com.example.ui.components.StreamUrlDialog
import com.example.ui.components.UpdateDetailsDialog
import com.example.ui.components.WatchTogetherDialog
import com.example.ui.screens.LiveTvScreen
import com.example.ui.screens.MusicScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.screens.VideosLibraryScreen
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.CineSilkTheme
import com.example.ui.theme.DeepMidnight
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnAuroraCyan

private const val ROUTE_VIDEOS = "videos"
private const val ROUTE_MUSIC = "music"
private const val ROUTE_LIVE_TV = "live_tv"
private const val ROUTE_AUDIO = "audio"
private const val ROUTE_VAULT = "vault"
private const val ROUTE_PLAYER = "player"

private const val ACTION_PIP_REWIND = "com.example.cinesilk.PIP_REWIND"
private const val ACTION_PIP_TOGGLE = "com.example.cinesilk.PIP_TOGGLE"
private const val ACTION_PIP_FORWARD = "com.example.cinesilk.PIP_FORWARD"

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector
)

private val mainTabs = listOf(
    NavTab(ROUTE_VIDEOS, R.string.nav_videos, Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary),
    NavTab(ROUTE_MUSIC, R.string.nav_music, Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    NavTab(ROUTE_LIVE_TV, R.string.nav_live_tv, Icons.Rounded.LiveTv, Icons.Outlined.LiveTv),
    NavTab(ROUTE_AUDIO, R.string.nav_audio, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    NavTab(ROUTE_VAULT, R.string.nav_vault, Icons.Rounded.Lock, Icons.Outlined.Lock)
)

class MainActivity : FragmentActivity() {

    private val viewModel: CineSilkViewModel by viewModels()
    private val isInPipState = mutableStateOf(false)

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_REWIND -> viewModel.seekBy(-10_000L)
                ACTION_PIP_TOGGLE -> {
                    viewModel.togglePlayPause()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPipState.value) {
                        updatePipActionsSafe(!viewModel.playbackState.value.isPlaying)
                    }
                }
                ACTION_PIP_FORWARD -> viewModel.seekBy(10_000L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_REWIND)
            addAction(ACTION_PIP_TOGGLE)
            addAction(ACTION_PIP_FORWARD)
        }
        ContextCompat.registerReceiver(this, pipReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        setContent {
            CineSilkTheme {
                val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
                LaunchedEffect(isInPipState.value, playbackState.isPlaying) {
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPipState.value) {
                            updatePipActionsSafe(playbackState.isPlaying)
                        }
                    } catch (_: Throwable) {
                    }
                }
                CineSilkApp(
                    viewModel = viewModel,
                    isInPipMode = isInPipState.value,
                    onEnterPip = { enterPipSafe() }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.setAppInForeground(true)
    }

    override fun onStop() {
        if (!isInPipState.value) {
            viewModel.setAppInForeground(false)
        }
        super.onStop()
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(pipReceiver)
        } catch (_: Throwable) {
        }
        if (!isChangingConfigurations) {
            viewModel.stopBackgroundServers()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipState.value = isInPictureInPictureMode
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return
            viewModel.playExternalUri(uri, intent.type)
        }
    }

    private fun enterPipSafe() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                enterPictureInPictureMode(buildPipParams(viewModel.playbackState.value.isPlaying))
            } catch (_: Throwable) {
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun updatePipActionsSafe(isPlaying: Boolean) {
        try {
            setPictureInPictureParams(buildPipParams(isPlaying))
        } catch (_: Throwable) {
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipParams(isPlaying: Boolean): PictureInPictureParams {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val rewindIntent = PendingIntent.getBroadcast(this, 101, Intent(ACTION_PIP_REWIND).setPackage(packageName), flags)
        val toggleIntent = PendingIntent.getBroadcast(this, 102, Intent(ACTION_PIP_TOGGLE).setPackage(packageName), flags)
        val forwardIntent = PendingIntent.getBroadcast(this, 103, Intent(ACTION_PIP_FORWARD).setPackage(packageName), flags)

        val actions = listOf(
            RemoteAction(
                AndroidIcon.createWithResource(this, android.R.drawable.ic_media_rew),
                "Back 10s",
                "Rewind 10 seconds",
                rewindIntent
            ),
            RemoteAction(
                AndroidIcon.createWithResource(
                    this,
                    if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
                ),
                if (isPlaying) "Pause" else "Play",
                if (isPlaying) "Pause playback" else "Play playback",
                toggleIntent
            ),
            RemoteAction(
                AndroidIcon.createWithResource(this, android.R.drawable.ic_media_ff),
                "Forward 10s",
                "Forward 10 seconds",
                forwardIntent
            )
        )
        return PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(actions)
            .build()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CineSilkApp(
    viewModel: CineSilkViewModel,
    isInPipMode: Boolean,
    onEnterPip: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: ROUTE_VIDEOS

    val videos by viewModel.videos.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
    val audioItems by viewModel.audioItems.collectAsStateWithLifecycle()
    val selectedFolder by viewModel.selectedFolder.collectAsStateWithLifecycle()
    val hasVideoPerm by viewModel.hasVideoPermission.collectAsStateWithLifecycle()
    val hasAudioPerm by viewModel.hasAudioPermission.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val playerRef by viewModel.playerRef.collectAsStateWithLifecycle()
    val dspConfig by viewModel.dspConfig.collectAsStateWithLifecycle()
    val dspStatus by viewModel.dspStatus.collectAsStateWithLifecycle()
    val spatialStatus by viewModel.spatialStatus.collectAsStateWithLifecycle()
    val audioRoute by viewModel.audioRoute.collectAsStateWithLifecycle()
    val playerPrefs by viewModel.playerPrefs.collectAsStateWithLifecycle()
    val customPresets by viewModel.customEqPresets.collectAsStateWithLifecycle()
    val vaultItems by viewModel.vaultItems.collectAsStateWithLifecycle()
    val vaultUnlocked by viewModel.vaultUnlocked.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val beamTarget by viewModel.beamTarget.collectAsStateWithLifecycle()
    val storyboardFrames by viewModel.storyboardFrames.collectAsStateWithLifecycle()
    val isGeneratingStoryboard by viewModel.isGeneratingStoryboard.collectAsStateWithLifecycle()
    val sceneBookmarks by viewModel.currentSceneBookmarks.collectAsStateWithLifecycle()
    val livePlaylists by viewModel.livePlaylists.collectAsStateWithLifecycle()
    val liveChannels by viewModel.liveChannels.collectAsStateWithLifecycle()
    val favoriteLiveUrls by viewModel.favoriteLiveUrls.collectAsStateWithLifecycle()
    val recentLiveUrls by viewModel.recentLiveUrls.collectAsStateWithLifecycle()
    val isLoadingLiveTv by viewModel.isLoadingLiveTv.collectAsStateWithLifecycle()
    val bassHapticsStatus by viewModel.bassHapticsStatus.collectAsStateWithLifecycle()
    val watchTogetherState by viewModel.watchTogetherState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val openPlayerEvent by viewModel.openPlayerEvent.collectAsStateWithLifecycle()

    var showStreamDialog by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var showBtSyncWizard by remember { mutableStateOf(false) }
    var showHearingWizard by remember { mutableStateOf(false) }
    var showWatchTogetherDialog by remember { mutableStateOf(false) }
    var pendingBassHaptics by remember { mutableStateOf<BassHapticsIntensity?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val videoPermName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_VIDEO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val audioPermName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val vGranted = result[videoPermName] == true ||
            ContextCompat.checkSelfPermission(context, videoPermName) == PackageManager.PERMISSION_GRANTED
        val aGranted = result[audioPermName] == true ||
            ContextCompat.checkSelfPermission(context, audioPermName) == PackageManager.PERMISSION_GRANTED
        viewModel.setPermissions(vGranted, aGranted)
    }

    // Strictly opt-in mic permission requested ONLY if user turns on Ambient Knock / Call Alert
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val hapticsChoice = pendingBassHaptics
        if (hapticsChoice != null) {
            pendingBassHaptics = null
            if (granted) {
                viewModel.setBassHapticsIntensity(hapticsChoice)
                viewModel.showMessage("4D Cinema Bass Haptics: ${hapticsChoice.label}")
            } else {
                viewModel.setBassHapticsIntensity(BassHapticsIntensity.OFF)
                viewModel.showMessage("Audio permission needed for sub-bass Visualizer haptics.")
            }
            return@rememberLauncherForActivityResult
        }
        if (granted) {
            viewModel.setAmbientKnockAlertEnabled(true)
            viewModel.showMessage("Ambient Knock Alert enabled (100% offline)")
        } else {
            viewModel.setAmbientKnockAlertEnabled(false)
            viewModel.showMessage("Microphone permission denied — Knock Alert remains off.")
        }
    }

    val onToggleKnockAlert: (Boolean) -> Unit = { enable ->
        if (!enable) {
            viewModel.setAmbientKnockAlertEnabled(false)
        } else {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.setAmbientKnockAlertEnabled(true)
            } else {
                pendingBassHaptics = null
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val onSelectBassHaptics: (BassHapticsIntensity) -> Unit = { intensity ->
        if (intensity == BassHapticsIntensity.OFF) {
            viewModel.setBassHapticsIntensity(BassHapticsIntensity.OFF)
        } else {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.setBassHapticsIntensity(intensity)
            } else {
                pendingBassHaptics = intensity
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val m3uPlaylistPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importLocalM3uPlaylist(uri)
    }

    val lrcLyricsPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.loadExternalLyrics(uri)
    }

    val openMediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Throwable) {}
            viewModel.playExternalUri(uri)
        }
    }

    val vaultImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importToVault(uri)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importBackup(uri)
    }

    // Check existing permissions and silently check GitHub Releases for updates on launch
    LaunchedEffect(Unit) {
        try {
            val vGranted = ContextCompat.checkSelfPermission(context, videoPermName) == PackageManager.PERMISSION_GRANTED
            val aGranted = ContextCompat.checkSelfPermission(context, audioPermName) == PackageManager.PERMISSION_GRANTED
            viewModel.setPermissions(vGranted, aGranted)
            viewModel.checkForUpdates(silent = true)
        } catch (_: Throwable) {
        }
    }

    LaunchedEffect(openPlayerEvent) {
        try {
            if (openPlayerEvent) {
                viewModel.consumeOpenPlayerEvent()
                if (currentRoute != ROUTE_PLAYER) {
                    navController.navigate(ROUTE_PLAYER) { launchSingleTop = true }
                }
            }
        } catch (_: Throwable) {
        }
    }

    LaunchedEffect(statusMessage) {
        try {
            statusMessage?.let { msg ->
                snackbarHostState.showSnackbar(msg)
                viewModel.clearStatusMessage()
            }
        } catch (_: Throwable) {
        }
    }

    val requestMediaPermissions: () -> Unit = {
        val toRequest = buildList {
            add(videoPermName)
            if (audioPermName != videoPermName) add(audioPermName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()
        mediaPermissionLauncher.launch(toRequest)
    }

    val isPlayerRoute = currentRoute == ROUTE_PLAYER

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = ObsidianBlack,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!isPlayerRoute && !isInPipMode) {
                Column(
                    modifier = Modifier
                        .background(DeepMidnight.copy(alpha = 0.96f))
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    MiniNowPlayingBar(
                        state = playbackState,
                        onTogglePlay = { viewModel.togglePlayPause() },
                        onNext = { viewModel.playNext() },
                        onOpen = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } }
                    )
                    NavigationBar(containerColor = DeepMidnight, tonalElevation = 0.dp) {
                        mainTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(tab.route) {
                                            popUpTo(ROUTE_VIDEOS) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.activeIcon else tab.inactiveIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = OnAuroraCyan,
                                    selectedTextColor = AuroraCyan,
                                    indicatorColor = AuroraCyan,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(DeepMidnight, ObsidianBlack, ObsidianBlack)))
                .then(
                    if (isPlayerRoute) Modifier else Modifier
                        .padding(bottom = innerPadding.calculateBottomPadding())
                        .statusBarsPadding()
                )
        ) {
            NavHost(navController = navController, startDestination = ROUTE_VIDEOS) {
                composable(ROUTE_VIDEOS) {
                    VideosLibraryScreen(
                        videos = videos,
                        folders = folders,
                        continueWatching = continueWatching,
                        selectedFolder = selectedFolder,
                        sortMode = playerPrefs.videoSortMode,
                        hasPermission = hasVideoPerm,
                        isScanning = isScanning,
                        activePreset = dspConfig.preset,
                        audioRoute = audioRoute,
                        updateState = updateState,
                        onRequestPermission = requestMediaPermissions,
                        onRefresh = { viewModel.scanLibrary(scanVideos = true, scanAudio = hasAudioPerm) },
                        onSelectFolder = viewModel::selectFolder,
                        onSelectSortMode = viewModel::setVideoSortMode,
                        onPlayVideo = viewModel::playVideo,
                        onResumeProgress = viewModel::resumeProgress,
                        onOpenFilePicker = { openMediaPicker.launch(arrayOf("video/*", "audio/*")) },
                        onOpenStreamDialog = { showStreamDialog = true },
                        onOpenAudioTab = {
                            navController.navigate(ROUTE_AUDIO) {
                                popUpTo(ROUTE_VIDEOS) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenSettings = { showSettingsSheet = true },
                        onOpenUpdateDialog = { showUpdateDialog = true },
                        onMoveToVault = { video ->
                            viewModel.importToVault(video.uri, video.title, video.durationMs, isVideo = true)
                        },
                        onShareVideo = viewModel::shareVideo,
                        onRenameVideo = viewModel::renameVideo,
                        onDeleteVideo = viewModel::deleteVideo,
                        onBeamVideo = { video ->
                            viewModel.startBeamToTv(video.uri, video.title, video.mimeType)
                        }
                    )
                }

                composable(ROUTE_MUSIC) {
                    MusicScreen(
                        tracks = audioItems,
                        currentMediaUri = playbackState.mediaUri,
                        isPlaying = playbackState.isPlaying,
                        hasPermission = hasAudioPerm,
                        activePreset = dspConfig.preset,
                        audioRoute = audioRoute,
                        onRequestPermission = requestMediaPermissions,
                        onRefresh = { viewModel.scanLibrary(scanVideos = hasVideoPerm, scanAudio = true) },
                        onPlayTrack = { track -> viewModel.playAudio(track) },
                        onOpenAudioFile = { openMediaPicker.launch(arrayOf("audio/*")) },
                        onToggleEarbudsSilk = {
                            val next = if (dspConfig.preset == AudioPreset.EARBUDS_SILK) AudioPreset.NORMAL else AudioPreset.EARBUDS_SILK
                            viewModel.selectAudioPreset(next)
                        },
                        onOpenAudioTab = {
                            navController.navigate(ROUTE_AUDIO) {
                                popUpTo(ROUTE_VIDEOS) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        artworkUri = playbackState.artworkUri,
                        lyricLines = playbackState.lyricLines,
                        activeLyricIndex = playbackState.activeLyricIndex,
                        crossfadeSeconds = playerPrefs.crossfadeSeconds,
                        loudnessNormEnabled = playerPrefs.loudnessNormalizationEnabled,
                        onSeekTo = viewModel::seekTo,
                        onPickLrcFile = { lrcLyricsPicker.launch(arrayOf("*/*")) }
                    )
                }

                composable(ROUTE_LIVE_TV) {
                    LiveTvScreen(
                        playlists = livePlaylists,
                        channels = liveChannels,
                        favoriteUrls = favoriteLiveUrls,
                        recentUrls = recentLiveUrls,
                        isLoading = isLoadingLiveTv,
                        onAddPlaylistUrl = viewModel::addLivePlaylistUrl,
                        onImportLocalPlaylist = { m3uPlaylistPicker.launch(arrayOf("*/*")) },
                        onRefreshPlaylists = viewModel::refreshLivePlaylists,
                        onDeletePlaylist = viewModel::deleteLivePlaylist,
                        onToggleFavorite = viewModel::toggleLiveChannelFavorite,
                        onPlayChannel = viewModel::playLiveChannel
                    )
                }

                composable(ROUTE_AUDIO) {
                    SilkAudioPanel(
                        config = dspConfig,
                        engineStatus = dspStatus,
                        audioRoute = audioRoute,
                        customPresets = customPresets,
                        onSelectPreset = viewModel::selectAudioPreset,
                        onUpdateConfig = viewModel::updateDspConfig,
                        onSaveCustomPreset = viewModel::saveCustomEqPreset,
                        onApplyCustomPreset = viewModel::applyCustomEqPreset,
                        onDeleteCustomPreset = viewModel::deleteCustomEqPreset,
                        spatializerEnabled = playerPrefs.spatializerEnabled,
                        spatialBackendLabel = spatialStatus.backend,
                        onToggleSpatializer = viewModel::setSpatializerEnabled,
                        onOpenBtSyncWizard = { showBtSyncWizard = true },
                        ambientKnockEnabled = playerPrefs.ambientKnockAlertEnabled,
                        onToggleAmbientKnock = onToggleKnockAlert,
                        adaptSoundEnabled = playerPrefs.adaptSoundEnabled,
                        onToggleAdaptSound = viewModel::setAdaptSoundEnabled,
                        onOpenHearingWizard = { showHearingWizard = true },
                        bassHapticsIntensity = playerPrefs.bassHapticsIntensity,
                        bassHapticsStatus = bassHapticsStatus,
                        onSelectBassHaptics = onSelectBassHaptics,
                        showHeroBanner = true,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    )
                }

                composable(ROUTE_VAULT) {
                    VaultScreen(
                        isUnlocked = vaultUnlocked,
                        hasPinConfigured = playerPrefs.vaultPinHash != null,
                        flagSecureEnabled = playerPrefs.vaultFlagSecure,
                        items = vaultItems,
                        onUnlockSuccess = viewModel::unlockVault,
                        onVerifyPin = viewModel::verifyVaultPin,
                        onSetPin = viewModel::setVaultPin,
                        onLockVault = viewModel::lockVault,
                        onToggleFlagSecure = viewModel::setVaultFlagSecure,
                        onImportToVault = { vaultImportPicker.launch(arrayOf("video/*", "audio/*")) },
                        onPlayItem = viewModel::playVaultItem,
                        onRestoreItem = viewModel::restoreFromVault,
                        onDeleteItem = viewModel::deleteVaultItem
                    )
                }

                composable(ROUTE_PLAYER) {
                    PlayerScreen(
                        player = playerRef,
                        state = playbackState,
                        playerPrefs = playerPrefs,
                        dspConfig = dspConfig,
                        dspStatus = dspStatus,
                        spatialStatus = spatialStatus,
                        audioRoute = audioRoute,
                        customPresets = customPresets,
                        storyboardFrames = storyboardFrames,
                        isGeneratingStoryboard = isGeneratingStoryboard,
                        sceneBookmarks = sceneBookmarks,
                        isInPipMode = isInPipMode,
                        onBack = { navController.popBackStack() },
                        onEnterPip = onEnterPip,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onSeekTo = viewModel::seekTo,
                        onSeekBy = viewModel::seekBy,
                        onSkipIntro85s = viewModel::skipIntro85s,
                        onSmartReplay7s = viewModel::triggerSmartReplay,
                        onToggleAudioOnlyMode = viewModel::toggleAudioOnlyMode,
                        onToggleQuickHear = viewModel::toggleQuickHear,
                        onSetAbA = viewModel::setAbPointA,
                        onSetAbB = viewModel::setAbPointB,
                        onClearAbLoop = viewModel::clearAbLoop,
                        onClipMp4 = viewModel::clipCurrentAbRange,
                        onExtractM4a = viewModel::extractCurrentAudio,
                        onRequestStoryboard = viewModel::loadStoryboardForCurrentVideo,
                        onAddSceneBookmark = viewModel::addSceneBookmark,
                        onDeleteSceneBookmark = viewModel::deleteSceneBookmark,
                        onBeamCurrentMedia = viewModel::startBeamToTv,
                        onStartHold2x = viewModel::startHold2x,
                        onStopHold2x = viewModel::stopHold2x,
                        onPlayNext = { viewModel.playNext() },
                        onPlayPrevious = { viewModel.playPrevious() },
                        onCancelNextCountdown = viewModel::cancelNextEpisodeCountdown,
                        onSelectSpeed = viewModel::setSpeed,
                        onSelectAudioTrack = viewModel::selectAudioTrack,
                        onSelectSubtitleTrack = viewModel::selectSubtitleTrack,
                        onLoadExternalSubtitle = viewModel::loadExternalSubtitle,
                        onClearSecondarySubtitle = viewModel::clearSecondarySubtitle,
                        onSelectVisualProfile = viewModel::setVisualProfile,
                        onSelectAspectRatio = viewModel::setAspectRatio,
                        onUpdateSubtitleStyle = viewModel::updateSubtitleStyle,
                        onSetSleepTimer = viewModel::setSleepTimer,
                        onSetDoubleTapSeconds = viewModel::setDoubleTapSeconds,
                        onSetAutoNextEpisode = viewModel::setAutoNextEpisode,
                        onSelectAudioPreset = viewModel::selectAudioPreset,
                        onUpdateDspConfig = viewModel::updateDspConfig,
                        onSaveCustomPreset = viewModel::saveCustomEqPreset,
                        onApplyCustomPreset = viewModel::applyCustomEqPreset,
                        onDeleteCustomPreset = viewModel::deleteCustomEqPreset,
                        onToggleSpatializer = viewModel::setSpatializerEnabled,
                        onToggleAmbientKnock = onToggleKnockAlert,
                        onOpenBtSyncWizard = { showBtSyncWizard = true },
                        onToggleAdaptSound = viewModel::setAdaptSoundEnabled,
                        onOpenHearingWizard = { showHearingWizard = true },
                        bassHapticsStatus = bassHapticsStatus,
                        onSelectBassHaptics = onSelectBassHaptics,
                        onToggleSkipSilence = viewModel::setSkipSilenceEnabled,
                        onSavePictureGradingCsv = viewModel::setPictureGradingCsv,
                        watchTogetherState = watchTogetherState,
                        onOpenWatchTogether = { showWatchTogetherDialog = true },
                        onControlsVisibilityChanged = viewModel::setPlayerControlsVisible,
                        onShowMessage = viewModel::showMessage
                    )
                }
            }
        }
    }

    if (showStreamDialog) {
        StreamUrlDialog(
            onDismiss = { showStreamDialog = false },
            onPlayStream = { url, title -> viewModel.playStreamUrl(url, title) }
        )
    }

    if (showSettingsSheet) {
        SettingsBottomSheet(
            playerPrefs = playerPrefs,
            updateState = updateState,
            onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
            onSaveCustomRepo = viewModel::setCustomGithubRepo,
            onExportBackup = { exportBackupLauncher.launch("cinesilk-backup.json") },
            onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
            onToggleAmbilight = viewModel::setAmbilightEnabled,
            onToggleSpatializer = viewModel::setSpatializerEnabled,
            onToggleMatchFrameRate = viewModel::setMatchFrameRateEnabled,
            onToggleKnockAlert = onToggleKnockAlert,
            onToggleAutoMatchSubtitles = viewModel::setAutoMatchSubtitles,
            onToggleLoudnessNorm = viewModel::setLoudnessNormalizationEnabled,
            onSelectCrossfadeSeconds = viewModel::setCrossfadeSeconds,
            onSetDoubleTapSeconds = viewModel::setDoubleTapSeconds,
            onSetHoldSpeedMultiplier = viewModel::setHoldSpeedMultiplier,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showUpdateDialog) {
        UpdateDetailsDialog(
            updateState = updateState,
            onUpdateNow = { rel -> viewModel.downloadUpdate(rel) },
            onAllowInstall = { viewModel.openInstallPermissionSettings() },
            onRetryInstall = { viewModel.retryPendingUpdateInstall() },
            onDismiss = { showUpdateDialog = false }
        )
    }

    beamTarget?.let { (title, url) ->
        BeamToTvDialog(
            title = title,
            url = url,
            onCopied = { viewModel.showMessage("Copied $url") },
            onStopAndDismiss = { viewModel.stopBeamToTv() }
        )
    }

    if (showBtSyncWizard) {
        val currentOffset = BluetoothLatencyStore.getOffsetForDevice(
            playerPrefs.btLatencyMapJson,
            audioRoute.deviceName
        ) ?: dspConfig.audioDelayMs
        BluetoothSyncWizardDialog(
            deviceName = audioRoute.deviceName,
            initialOffsetMs = currentOffset,
            onSaveOffset = { offset -> viewModel.saveBluetoothLatencyOffset(audioRoute.deviceName, offset) },
            onDismiss = { showBtSyncWizard = false }
        )
    }

    if (showHearingWizard) {
        HearingCalibrationDialog(
            deviceName = audioRoute.deviceName,
            onSaveProfile = viewModel::saveHearingProfile,
            onDismiss = { showHearingWizard = false }
        )
    }

    if (showWatchTogetherDialog) {
        WatchTogetherDialog(
            state = watchTogetherState,
            onHostParty = viewModel::hostWatchTogether,
            onJoinParty = viewModel::joinWatchTogether,
            onLeaveParty = viewModel::leaveWatchTogether,
            onDismiss = { showWatchTogetherDialog = false }
        )
    }
}
