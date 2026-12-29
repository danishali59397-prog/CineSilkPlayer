package com.example.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.CineSilkApplication
import com.example.audio.AudioOutputRoute
import com.example.audio.AudioPreset
import com.example.audio.BassHapticsIntensity
import com.example.audio.BluetoothLatencyStore
import com.example.audio.HearingCurveCalculator
import com.example.audio.HearingProfile
import com.example.audio.SilkDspConfig
import com.example.audio.SilkDspCurveCalculator
import com.example.audio.SilkEngineStatus
import com.example.audio.SpatialStatus
import com.example.data.db.CustomEqPresetEntity
import com.example.data.db.LiveChannelStateEntity
import com.example.data.db.LiveTvPlaylistEntity
import com.example.data.db.PlaybackProgressEntity
import com.example.data.db.SceneBookmarkEntity
import com.example.data.db.VaultItemEntity
import com.example.data.media.AudioItem
import com.example.data.media.LibraryFileActions
import com.example.data.media.MediaFolder
import com.example.data.media.MediaStoreScanner
import com.example.data.media.PlayableMedia
import com.example.data.media.VideoItem
import com.example.data.media.VideoSortMode
import com.example.data.prefs.PlayerPreferences
import com.example.data.vault.VaultManager
import com.example.player.AspectRatioMode
import com.example.player.FrameTools
import com.example.player.M3uChannel
import com.example.player.M3uPlaylistParser
import com.example.player.MediaClipper
import com.example.player.PlaybackUiState
import com.example.player.SleepTimerOption
import com.example.player.StoryboardFrame
import com.example.player.SubtitleStyleConfig
import com.example.player.TrackOption
import com.example.player.VisualProfile
import com.example.player.WatchTogetherState
import com.example.update.RemoteReleaseInfo
import com.example.update.UpdateUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class CineSilkViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as CineSilkApplication
    private val container = app.container
    private val playbackManager = container.playbackManager
    private val dao = container.dao
    private val prefs = container.preferences
    private val scanner = container.mediaScanner
    private val vaultManager = container.vaultManager
    private val backupManager = container.backupManager
    val updateManager = container.updateManager
    val beamServer = container.beamServer
    val watchTogetherManager = container.watchTogetherManager
    val bassHapticsEngine = container.bassHapticsEngine

    private val _rawVideos = MutableStateFlow<List<VideoItem>>(emptyList())
    private val _audioItems = MutableStateFlow<List<AudioItem>>(emptyList())
    val audioItems: StateFlow<List<AudioItem>> = _audioItems.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _isLoadingLiveTv = MutableStateFlow(false)
    val isLoadingLiveTv: StateFlow<Boolean> = _isLoadingLiveTv.asStateFlow()

    private val _hasVideoPermission = MutableStateFlow(false)
    val hasVideoPermission: StateFlow<Boolean> = _hasVideoPermission.asStateFlow()

    private val _hasAudioPermission = MutableStateFlow(false)
    val hasAudioPermission: StateFlow<Boolean> = _hasAudioPermission.asStateFlow()

    private val _selectedFolder = MutableStateFlow<String?>(null)
    val selectedFolder: StateFlow<String?> = _selectedFolder.asStateFlow()

    private val _vaultUnlocked = MutableStateFlow(false)
    val vaultUnlocked: StateFlow<Boolean> = _vaultUnlocked.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _openPlayerEvent = MutableStateFlow(false)
    val openPlayerEvent: StateFlow<Boolean> = _openPlayerEvent.asStateFlow()

    private val _beamTarget = MutableStateFlow<Pair<String, String>?>(null) // title to url
    val beamTarget: StateFlow<Pair<String, String>?> = _beamTarget.asStateFlow()

    private val _storyboardFrames = MutableStateFlow<List<StoryboardFrame>>(emptyList())
    val storyboardFrames: StateFlow<List<StoryboardFrame>> = _storyboardFrames.asStateFlow()

    private val _isGeneratingStoryboard = MutableStateFlow(false)
    val isGeneratingStoryboard: StateFlow<Boolean> = _isGeneratingStoryboard.asStateFlow()

    val playbackState: StateFlow<PlaybackUiState> = playbackManager.uiState
    val playerRef = playbackManager.playerRef
    val dspConfig: StateFlow<SilkDspConfig> = playbackManager.dspConfig
    val dspStatus: StateFlow<SilkEngineStatus> = playbackManager.silkAudioEngine.status
    val spatialStatus: StateFlow<SpatialStatus> = playbackManager.spatialController.status
    val bassHapticsStatus: StateFlow<String> = bassHapticsEngine.statusLabel
    val watchTogetherState: StateFlow<WatchTogetherState> = watchTogetherManager.state
    val audioRoute: StateFlow<AudioOutputRoute> = playbackManager.bluetoothMonitor.currentRoute
    val updateState: StateFlow<UpdateUiState> = updateManager.state

    val playerPrefs: StateFlow<PlayerPreferences> = prefs.playerPreferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlayerPreferences()
    )

    val allProgress: StateFlow<List<PlaybackProgressEntity>> = dao.observeAllProgress().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val videos: StateFlow<List<VideoItem>> = combine(_rawVideos, allProgress, playerPrefs) { list, progress, p ->
        val progressMap = progress.associateBy { it.mediaUri }
        val enriched = list.map { item ->
            val saved = progressMap[item.uri.toString()]?.positionMs ?: 0L
            item.copy(resumePositionMs = saved)
        }
        LibraryFileActions.sortVideos(enriched, p.videoSortMode)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val folders: StateFlow<List<MediaFolder>> = combine(videos) { (list) ->
        MediaStoreScanner.groupFolders(list)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val continueWatching: StateFlow<List<PlaybackProgressEntity>> = dao.observeContinueWatching().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val customEqPresets: StateFlow<List<CustomEqPresetEntity>> = dao.observeCustomPresets().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val vaultItems: StateFlow<List<VaultItemEntity>> = vaultManager.observeVaultItems().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val currentSceneBookmarks: StateFlow<List<SceneBookmarkEntity>> = playbackState
        .flatMapLatest { st ->
            val uri = st.mediaUri
            if (uri.isNullOrBlank()) flowOf(emptyList()) else dao.observeSceneBookmarks(uri)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Live TV Hub flows
    val livePlaylists: StateFlow<List<LiveTvPlaylistEntity>> = dao.observeLivePlaylists().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val liveChannelStates: StateFlow<List<LiveChannelStateEntity>> = dao.observeLiveChannelStates().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val liveChannels: StateFlow<List<M3uChannel>> = combine(livePlaylists) { (lists) ->
        lists.flatMap { pl -> M3uPlaylistParser.parse(pl.cachedM3uContent, pl.name) }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val favoriteLiveUrls: StateFlow<Set<String>> = combine(liveChannelStates) { (states) ->
        states.filter { it.isFavorite }.map { it.streamUrl }.toSet()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptySet()
    )

    val recentLiveUrls: StateFlow<List<String>> = combine(liveChannelStates) { (states) ->
        states.filter { it.lastWatchedAt > 0L }.sortedByDescending { it.lastWatchedAt }.map { it.streamUrl }.take(25)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun setPermissions(videoGranted: Boolean, audioGranted: Boolean) {
        _hasVideoPermission.value = videoGranted
        _hasAudioPermission.value = audioGranted
        if (videoGranted || audioGranted) {
            scanLibrary(videoGranted, audioGranted)
        }
    }

    fun scanLibrary(
        scanVideos: Boolean = _hasVideoPermission.value,
        scanAudio: Boolean = _hasAudioPermission.value
    ) {
        viewModelScope.launch {
            _isScanning.value = true
            if (scanVideos) _rawVideos.value = scanner.scanVideos()
            if (scanAudio) _audioItems.value = scanner.scanAudio()
            _isScanning.value = false
        }
    }

    fun selectFolder(folderName: String?) {
        _selectedFolder.value = folderName
    }

    fun setVideoSortMode(mode: VideoSortMode) = viewModelScope.launch {
        prefs.saveVideoSortMode(mode)
    }

    fun renameVideo(video: VideoItem, newName: String) {
        viewModelScope.launch {
            val res = LibraryFileActions.renameVideo(app, video, newName)
            _statusMessage.value = if (res.isSuccess) {
                scanLibrary(scanVideos = true, scanAudio = false)
                "Renamed to \"${res.getOrNull()}\""
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Rename failed."
            }
        }
    }

    fun deleteVideo(video: VideoItem) {
        viewModelScope.launch {
            val res = LibraryFileActions.deleteVideo(app, video)
            _statusMessage.value = if (res.isSuccess) {
                scanLibrary(scanVideos = true, scanAudio = false)
                "Deleted \"${video.title}\""
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Delete failed."
            }
        }
    }

    fun shareVideo(video: VideoItem) {
        LibraryFileActions.shareVideo(app, video)
    }

    fun startBeamToTv(uri: Uri, title: String, mimeType: String) {
        val result = beamServer.start(uri, title, mimeType)
        result.fold(
            onSuccess = { url -> _beamTarget.value = title to url },
            onFailure = { err -> _statusMessage.value = "Beam failed: ${err.localizedMessage}" }
        )
    }

    fun stopBeamToTv() {
        beamServer.stop()
        _beamTarget.value = null
    }

    fun consumeOpenPlayerEvent() {
        _openPlayerEvent.value = false
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun playVideo(item: VideoItem, folderQueue: List<VideoItem>? = null) {
        val list = folderQueue ?: videos.value.filter { it.folderName == item.folderName }.ifEmpty { listOf(item) }
        val playableQueue = list.map {
            PlayableMedia(
                uri = it.uri,
                title = it.title,
                subtitle = it.folderName,
                isVideo = true,
                folderName = it.folderName,
                mimeType = it.mimeType,
                resumePositionMs = it.resumePositionMs
            )
        }
        val idx = list.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        _storyboardFrames.value = emptyList()
        playbackManager.playMedia(playableQueue[idx].copy(queue = playableQueue, queueIndex = idx))
        _openPlayerEvent.value = true
    }

    fun resumeProgress(entity: PlaybackProgressEntity) {
        val uri = Uri.parse(entity.mediaUri)
        val matchingVideo = videos.value.firstOrNull { it.uri.toString() == entity.mediaUri }
        if (matchingVideo != null) {
            playVideo(matchingVideo)
        } else {
            _storyboardFrames.value = emptyList()
            playbackManager.playMedia(
                PlayableMedia(
                    uri = uri,
                    title = entity.title,
                    subtitle = entity.folderName.ifBlank { "Resuming" },
                    isVideo = entity.isVideo,
                    folderName = entity.folderName,
                    resumePositionMs = entity.positionMs
                )
            )
            _openPlayerEvent.value = true
        }
    }

    fun playAudio(item: AudioItem, queue: List<AudioItem> = audioItems.value) {
        val playableQueue = queue.map {
            PlayableMedia(
                uri = it.uri,
                title = it.title,
                subtitle = it.artist,
                isVideo = false,
                mimeType = it.mimeType,
                artworkUri = it.albumArtUri
            )
        }
        val idx = queue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        playbackManager.playMedia(playableQueue[idx].copy(queue = playableQueue, queueIndex = idx))
    }

    fun playStreamUrl(rawUrl: String, title: String? = null) {
        val trimmed = rawUrl.trim()
        val parsed = runCatching { Uri.parse(trimmed) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase().orEmpty()
        if (parsed == null || scheme !in listOf("http", "https", "rtsp", "rtmp")) {
            _statusMessage.value = "Please enter a valid http, https, or rtsp URL."
            return
        }
        val cleanTitle = title?.takeIf { it.isNotBlank() }
            ?: parsed.lastPathSegment?.substringBefore('?')?.ifBlank { "Network Stream" }
            ?: "Network Stream"
        val isAudioOnly = listOf(".mp3", ".aac", ".flac", ".wav", ".ogg", ".m4a")
            .any { trimmed.lowercase().substringBefore('?').endsWith(it) }
        _storyboardFrames.value = emptyList()
        playbackManager.playMedia(
            PlayableMedia(
                uri = parsed,
                title = cleanTitle,
                subtitle = parsed.host ?: "Live Stream",
                isVideo = !isAudioOnly,
                isStream = true
            )
        )
        if (!isAudioOnly) _openPlayerEvent.value = true
    }

    fun playExternalUri(uri: Uri, mimeType: String? = null) {
        val resolvedMime = mimeType ?: app.contentResolver.getType(uri)
        val displayName = resolveDisplayName(uri) ?: uri.lastPathSegment ?: "Media File"
        val lower = uri.toString().lowercase()
        val isAudio = resolvedMime?.startsWith("audio/") == true ||
            listOf(".mp3", ".aac", ".flac", ".wav", ".m4a", ".ogg").any { lower.endsWith(it) }
        val isStream = uri.scheme?.lowercase() in listOf("http", "https", "rtsp", "rtmp")
        _storyboardFrames.value = emptyList()
        playbackManager.playMedia(
            PlayableMedia(
                uri = uri,
                title = displayName.substringBeforeLast('.').ifBlank { displayName },
                subtitle = if (isStream) (uri.host ?: "Network Stream") else "Opened File",
                isVideo = !isAudio,
                isStream = isStream,
                mimeType = resolvedMime
            )
        )
        if (!isAudio) _openPlayerEvent.value = true
    }

    fun playVaultItem(item: VaultItemEntity) {
        val file = File(item.filePath)
        if (!file.exists()) {
            _statusMessage.value = "Vault file could not be found."
            return
        }
        _storyboardFrames.value = emptyList()
        playbackManager.playMedia(
            PlayableMedia(
                uri = Uri.fromFile(file),
                title = item.displayName,
                subtitle = "Private Vault",
                isVideo = item.isVideo,
                mimeType = item.mimeType
            )
        )
        if (item.isVideo) _openPlayerEvent.value = true
    }

    // Player controls
    fun togglePlayPause() = playbackManager.togglePlayPause()
    fun pausePlayback() = playbackManager.pause()
    fun seekTo(ms: Long) = playbackManager.seekTo(ms)
    fun seekBy(deltaMs: Long) = playbackManager.seekBy(deltaMs)
    fun skipIntro85s() = playbackManager.skipIntro85s()
    fun triggerSmartReplay() = playbackManager.triggerSmartReplay()
    fun toggleAudioOnlyMode() = playbackManager.toggleAudioOnlyMode()
    fun toggleQuickHear() = playbackManager.toggleQuickHear()
    fun setAbPointA() = playbackManager.setAbPointA()
    fun setAbPointB() = playbackManager.setAbPointB()
    fun clearAbLoop() = playbackManager.clearAbLoop()
    fun setSpeed(speed: Float) = playbackManager.setPlaybackSpeed(speed)
    fun startHold2x() = playbackManager.startHold2x()
    fun stopHold2x() = playbackManager.stopHold2x()
    fun playNext() = playbackManager.playNext()
    fun playPrevious() = playbackManager.playPrevious()
    fun cancelNextEpisodeCountdown() = playbackManager.cancelNextEpisodeCountdown()
    fun selectAudioTrack(option: TrackOption) = playbackManager.selectAudioTrack(option)
    fun selectSubtitleTrack(option: TrackOption) = playbackManager.selectSubtitleTrack(option)
    fun loadExternalSubtitle(uri: Uri, isSecondary: Boolean = false) =
        playbackManager.loadExternalSubtitle(uri, isSecondary)
    fun clearSecondarySubtitle() = playbackManager.clearSecondarySubtitle()
    fun loadExternalLyrics(uri: Uri) = playbackManager.loadExternalLyrics(uri)
    fun setSleepTimer(option: SleepTimerOption) = playbackManager.setSleepTimer(option)
    fun clearPlaybackError() = playbackManager.clearError()
    fun setPlayerControlsVisible(visible: Boolean) = playbackManager.setControlsVisible(visible)
    fun setAppInForeground(inForeground: Boolean) = playbackManager.setAppInForeground(inForeground)

    fun stopBackgroundServers() {
        beamServer.stop()
        watchTogetherManager.stop()
        container.ambientKnockDetector.stop()
        container.bassHapticsEngine.setPlaybackActive(false)
        FrameTools.clearThumbnailCache()
    }

    // Live TV Hub actions
    fun addLivePlaylistUrl(name: String, url: String) {
        viewModelScope.launch {
            _isLoadingLiveTv.value = true
            val res = M3uPlaylistParser.fetchRemotePlaylist(url, name)
            res.fold(
                onSuccess = { body ->
                    val parsed = M3uPlaylistParser.parse(body, name)
                    if (parsed.isEmpty()) {
                        _statusMessage.value = "Playlist loaded, but no valid stream URLs were found."
                    } else {
                        dao.upsertLivePlaylist(
                            LiveTvPlaylistEntity(name = name, sourceUrl = url, cachedM3uContent = body)
                        )
                        _statusMessage.value = "Added \"$name\" (${parsed.size} channels)"
                    }
                },
                onFailure = { err ->
                    _statusMessage.value = "Failed to load playlist: ${err.localizedMessage}"
                }
            )
            _isLoadingLiveTv.value = false
        }
    }

    fun importLocalM3uPlaylist(uri: Uri) {
        viewModelScope.launch {
            _isLoadingLiveTv.value = true
            val name = (resolveDisplayName(uri) ?: "Local Playlist").substringBeforeLast('.')
            val raw = runCatching {
                app.contentResolver.openInputStream(uri)?.use { it.bufferedReader(Charsets.UTF_8).readText() }.orEmpty()
            }.getOrDefault("")
            val parsed = M3uPlaylistParser.parse(raw, name)
            if (parsed.isEmpty()) {
                _statusMessage.value = "No valid M3U/M3U8 channels found in file."
            } else {
                dao.upsertLivePlaylist(
                    LiveTvPlaylistEntity(name = name, sourceUrl = uri.toString(), cachedM3uContent = raw)
                )
                _statusMessage.value = "Imported \"$name\" (${parsed.size} channels)"
            }
            _isLoadingLiveTv.value = false
        }
    }

    fun refreshLivePlaylists() {
        viewModelScope.launch {
            _isLoadingLiveTv.value = true
            val all = dao.getAllLivePlaylistsOnce()
            all.filter { it.sourceUrl.startsWith("http") }.forEach { pl ->
                val body = M3uPlaylistParser.fetchRemotePlaylist(pl.sourceUrl, pl.name).getOrNull()
                if (!body.isNullOrBlank()) {
                    dao.upsertLivePlaylist(pl.copy(cachedM3uContent = body, updatedAt = System.currentTimeMillis()))
                }
            }
            _isLoadingLiveTv.value = false
            _statusMessage.value = "Live TV playlists refreshed"
        }
    }

    fun deleteLivePlaylist(id: Int) = viewModelScope.launch {
        dao.deleteLivePlaylist(id)
    }

    fun toggleLiveChannelFavorite(channel: M3uChannel) = viewModelScope.launch {
        val existing = dao.getLiveChannelState(channel.streamUrl)
        dao.upsertLiveChannelState(
            LiveChannelStateEntity(
                streamUrl = channel.streamUrl,
                title = channel.name,
                isFavorite = !(existing?.isFavorite ?: false),
                lastWatchedAt = existing?.lastWatchedAt ?: 0L
            )
        )
    }

    fun playLiveChannel(channel: M3uChannel) {
        viewModelScope.launch {
            val existing = dao.getLiveChannelState(channel.streamUrl)
            dao.upsertLiveChannelState(
                LiveChannelStateEntity(
                    streamUrl = channel.streamUrl,
                    title = channel.name,
                    isFavorite = existing?.isFavorite ?: false,
                    lastWatchedAt = System.currentTimeMillis()
                )
            )
        }
        playStreamUrl(channel.streamUrl, channel.name)
    }

    // Watch Together (Local Wi-Fi Sync)
    fun hostWatchTogether() {
        val res = watchTogetherManager.startHost {
            val st = playbackState.value
            st.currentPositionMs to st.isPlaying
        }
        res.onFailure { _statusMessage.value = "Watch Party failed: ${it.localizedMessage}" }
    }

    fun joinWatchTogether(ip: String, port: Int, code: String) {
        watchTogetherManager.joinParty(ip, port, code)
            .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to join party" }
    }

    fun leaveWatchTogether() = watchTogetherManager.stop()

    // Storyboard & Scene Bookmarks
    fun loadStoryboardForCurrentVideo() {
        val st = playbackState.value
        val uriStr = st.mediaUri ?: return
        if (st.durationMs <= 1000L) return
        viewModelScope.launch {
            _isGeneratingStoryboard.value = true
            _storyboardFrames.value = FrameTools.generateStoryboardThumbnails(
                app,
                Uri.parse(uriStr),
                st.durationMs,
                count = 12
            )
            _isGeneratingStoryboard.value = false
        }
    }

    fun addSceneBookmark(note: String) {
        val st = playbackState.value
        val uriStr = st.mediaUri ?: return
        val pos = st.currentPositionMs
        viewModelScope.launch {
            val thumb = FrameTools.saveBookmarkThumbnail(app, Uri.parse(uriStr), pos)
            dao.insertSceneBookmark(
                SceneBookmarkEntity(
                    mediaUri = uriStr,
                    positionMs = pos,
                    note = note.trim().ifBlank { "Favorite scene" },
                    thumbnailPath = thumb
                )
            )
            _statusMessage.value = "Scene bookmark saved!"
        }
    }

    fun deleteSceneBookmark(id: Int) = viewModelScope.launch {
        dao.deleteSceneBookmark(id)
    }

    // Lossless Clip & Extract
    fun clipCurrentAbRange() {
        val st = playbackState.value
        val uriStr = st.mediaUri ?: return
        val a = st.abStartMs ?: 0L
        val b = st.abEndMs ?: (a + 15_000L).coerceAtMost(st.durationMs)
        viewModelScope.launch {
            _statusMessage.value = "Clipping lossless MP4…"
            val res = MediaClipper.clipVideoRange(app, Uri.parse(uriStr), a, b, st.title)
            _statusMessage.value = res.getOrElse { "Clip failed: ${it.localizedMessage}" }
        }
    }

    fun extractCurrentAudio() {
        val st = playbackState.value
        val uriStr = st.mediaUri ?: return
        val a = st.abStartMs ?: 0L
        val b = st.abEndMs ?: st.durationMs
        viewModelScope.launch {
            _statusMessage.value = "Extracting lossless M4A audio…"
            val res = MediaClipper.extractAudioTrack(app, Uri.parse(uriStr), a, b, st.title)
            _statusMessage.value = res.getOrElse { "Extract failed: ${it.localizedMessage}" }
        }
    }

    // Silk DSP & Bluetooth Calibration
    fun selectAudioPreset(preset: AudioPreset) {
        val current = dspConfig.value
        val next = SilkDspCurveCalculator.presetDefaults(preset).copy(
            audioDelayMs = current.audioDelayMs,
            btAutoSwitchEnabled = current.btAutoSwitchEnabled,
            btPreferredPreset = current.btPreferredPreset
        )
        playbackManager.updateDspConfig(next)
    }

    fun updateDspConfig(transform: (SilkDspConfig) -> SilkDspConfig) {
        playbackManager.updateDspConfig(transform(dspConfig.value))
    }

    fun saveBluetoothLatencyOffset(deviceName: String, offsetMs: Int) {
        viewModelScope.launch {
            val updatedMap = BluetoothLatencyStore.putOffsetForDevice(
                playerPrefs.value.btLatencyMapJson,
                deviceName,
                offsetMs
            )
            prefs.saveBtLatencyMapJson(updatedMap)
            updateDspConfig { it.copy(audioDelayMs = offsetMs.coerceIn(-500, 500)) }
            _statusMessage.value = "Saved ${if (offsetMs >= 0) "+" else ""}${offsetMs} ms for $deviceName"
        }
    }

    fun saveCustomEqPreset(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val cfg = dspConfig.value
        viewModelScope.launch {
            dao.insertCustomPreset(
                CustomEqPresetEntity(
                    name = clean,
                    voiceClarity = cfg.voiceClarity,
                    noiseReduction = cfg.noiseAndBoomReduction,
                    earbudsSoftness = cfg.earbudsSoftness,
                    volumeBoostPercent = cfg.volumeBoostPercent,
                    bandsCsv = cfg.eqBandsDb.joinToString(",")
                )
            )
            _statusMessage.value = "Saved preset \"$clean\""
        }
    }

    fun applyCustomEqPreset(preset: CustomEqPresetEntity) {
        val bands = preset.bandsCsv.split(",").mapNotNull { it.toFloatOrNull() }.take(10)
            .let { if (it.size == 10) it else List(10) { 0f } }
        playbackManager.updateDspConfig(
            dspConfig.value.copy(
                preset = AudioPreset.CUSTOM_PRO,
                voiceClarity = preset.voiceClarity,
                noiseAndBoomReduction = preset.noiseReduction,
                earbudsSoftness = preset.earbudsSoftness,
                volumeBoostPercent = preset.volumeBoostPercent,
                eqBandsDb = bands
            )
        )
        _statusMessage.value = "Applied \"${preset.name}\""
    }

    fun deleteCustomEqPreset(id: Int) = viewModelScope.launch {
        dao.deleteCustomPreset(id)
    }

    // Visual, Aspect, Next-Gen & Subtitle preferences
    fun setVisualProfile(profile: VisualProfile) = viewModelScope.launch { prefs.saveVisualProfile(profile) }
    fun setAspectRatio(mode: AspectRatioMode) = viewModelScope.launch { prefs.saveAspectRatio(mode) }
    fun setDoubleTapSeconds(seconds: Int) = viewModelScope.launch { prefs.saveDoubleTapSeconds(seconds) }
    fun setAutoNextEpisode(enabled: Boolean) = viewModelScope.launch { prefs.saveAutoNextEpisode(enabled) }
    fun updateSubtitleStyle(style: SubtitleStyleConfig) = viewModelScope.launch { prefs.saveSubtitleStyle(style) }
    fun setAmbilightEnabled(enabled: Boolean) = viewModelScope.launch { prefs.saveAmbilightEnabled(enabled) }
    fun setSpatializerEnabled(enabled: Boolean) = viewModelScope.launch { prefs.saveSpatializerEnabled(enabled) }
    fun setAmbientKnockAlertEnabled(enabled: Boolean) = viewModelScope.launch { prefs.saveAmbientKnockAlertEnabled(enabled) }
    fun setMatchFrameRateEnabled(enabled: Boolean) = viewModelScope.launch { prefs.saveMatchFrameRateEnabled(enabled) }
    fun setCustomGithubRepo(repo: String) = viewModelScope.launch { prefs.saveCustomGithubRepo(repo) }
    fun setAdaptSoundEnabled(enabled: Boolean) = viewModelScope.launch { prefs.saveAdaptSoundEnabled(enabled) }
    fun saveHearingProfile(profile: HearingProfile) = viewModelScope.launch {
        val map = HearingCurveCalculator.decodeMap(playerPrefs.value.adaptSoundProfilesEncoded).toMutableMap()
        map[profile.deviceName] = profile
        prefs.saveAdaptSoundProfilesEncoded(HearingCurveCalculator.encodeMap(map))
        prefs.saveAdaptSoundEnabled(true)
        _statusMessage.value = "Saved Adapt Sound profile for ${profile.deviceName}"
    }
    fun setBassHapticsIntensity(intensity: BassHapticsIntensity) = viewModelScope.launch {
        prefs.saveBassHapticsIntensity(intensity)
    }
    fun setSkipSilenceEnabled(enabled: Boolean) = viewModelScope.launch { prefs.saveSkipSilenceEnabled(enabled) }
    fun setCrossfadeSeconds(seconds: Int) = viewModelScope.launch { prefs.saveCrossfadeSeconds(seconds) }
    fun setLoudnessNormalizationEnabled(enabled: Boolean) = viewModelScope.launch {
        prefs.saveLoudnessNormalizationEnabled(enabled)
    }
    fun setAutoMatchSubtitles(enabled: Boolean) = viewModelScope.launch { prefs.saveAutoMatchSubtitles(enabled) }
    fun setPictureGradingCsv(csv: String) = viewModelScope.launch { prefs.savePictureGradingCsv(csv) }
    fun setHoldSpeedMultiplier(speed: Float) = viewModelScope.launch { prefs.saveHoldSpeedMultiplier(speed) }

    // Backup Export / Import
    fun exportBackup(targetUri: Uri) {
        viewModelScope.launch {
            val res = backupManager.exportToUri(targetUri)
            _statusMessage.value = res.getOrElse { "Backup export failed: ${it.localizedMessage}" }
        }
    }

    fun importBackup(sourceUri: Uri) {
        viewModelScope.launch {
            val res = backupManager.importFromUri(sourceUri)
            _statusMessage.value = res.getOrElse { "Backup import failed: ${it.localizedMessage}" }
        }
    }

    // In-App GitHub Releases Auto-Updater
    fun checkForUpdates(silent: Boolean = false) {
        viewModelScope.launch {
            updateManager.checkForUpdates(playerPrefs.value.customGithubRepo, silentIfNoRepo = silent)
        }
    }

    fun downloadUpdate(release: RemoteReleaseInfo) {
        viewModelScope.launch {
            updateManager.downloadAndInstall(release)
        }
    }

    fun openInstallPermissionSettings() = updateManager.openInstallPermissionSettings()
    fun retryPendingUpdateInstall() = updateManager.retryPendingInstallIfAllowed()
    fun dismissUpdateState() = updateManager.dismiss()

    // Private Vault
    fun unlockVault() { _vaultUnlocked.value = true }
    fun lockVault() { _vaultUnlocked.value = false }
    fun verifyVaultPin(pin: String): Boolean {
        val expected = playerPrefs.value.vaultPinHash ?: return false
        val ok = VaultManager.hashPin(pin) == expected
        if (ok) _vaultUnlocked.value = true
        return ok
    }
    fun setVaultPin(pin: String) {
        if (pin.length < 4) return
        viewModelScope.launch {
            prefs.saveVaultPinHash(VaultManager.hashPin(pin))
            _vaultUnlocked.value = true
            _statusMessage.value = "Vault PIN saved"
        }
    }
    fun setVaultFlagSecure(enabled: Boolean) = viewModelScope.launch { prefs.saveVaultFlagSecure(enabled) }
    fun importToVault(uri: Uri, fallbackTitle: String = "Hidden Video", durationMs: Long = 0L, isVideo: Boolean? = null) {
        viewModelScope.launch {
            val result = vaultManager.importIntoVault(uri, fallbackTitle, durationMs, isVideo)
            _statusMessage.value = if (result.isSuccess) {
                "Added securely to Private Vault (.nomedia hidden)"
            } else {
                "Failed to add file to vault: ${result.exceptionOrNull()?.localizedMessage}"
            }
        }
    }
    fun restoreFromVault(item: VaultItemEntity) {
        viewModelScope.launch {
            val result = vaultManager.restoreFromVault(item)
            _statusMessage.value = if (result.isSuccess) {
                "Restored \"${item.displayName}\" to library"
            } else {
                "Restore failed: ${result.exceptionOrNull()?.localizedMessage}"
            }
            if (result.isSuccess) scanLibrary()
        }
    }
    fun deleteVaultItem(item: VaultItemEntity) {
        viewModelScope.launch {
            vaultManager.deleteVaultItem(item)
            _statusMessage.value = "Deleted permanently from Vault"
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Throwable) {
            null
        }
    }
}
