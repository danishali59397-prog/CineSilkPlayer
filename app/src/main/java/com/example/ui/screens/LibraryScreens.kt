package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.audio.AudioOutputRoute
import com.example.audio.AudioPreset
import com.example.data.db.PlaybackProgressEntity
import com.example.data.media.MediaFolder
import com.example.data.media.VideoItem
import com.example.data.media.VideoSortMode
import com.example.ui.components.GlassCard
import com.example.ui.components.PresetStatusBadge
import com.example.ui.components.UpdateAvailableBanner
import com.example.ui.components.formatFileSize
import com.example.ui.components.formatTimeMs
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnAuroraCyan
import com.example.ui.theme.PeriwinkleGlow
import com.example.ui.theme.SilkError
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import com.example.update.UpdateUiState

@Composable
fun VideosLibraryScreen(
    videos: List<VideoItem>,
    folders: List<MediaFolder>,
    continueWatching: List<PlaybackProgressEntity>,
    selectedFolder: String?,
    sortMode: VideoSortMode,
    hasPermission: Boolean,
    isScanning: Boolean,
    activePreset: AudioPreset,
    audioRoute: AudioOutputRoute,
    updateState: UpdateUiState,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onSelectFolder: (String?) -> Unit,
    onSelectSortMode: (VideoSortMode) -> Unit,
    onPlayVideo: (VideoItem, List<VideoItem>?) -> Unit,
    onResumeProgress: (PlaybackProgressEntity) -> Unit,
    onOpenFilePicker: () -> Unit,
    onOpenStreamDialog: () -> Unit,
    onOpenAudioTab: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onMoveToVault: (VideoItem) -> Unit,
    onShareVideo: (VideoItem) -> Unit,
    onRenameVideo: (VideoItem, String) -> Unit,
    onDeleteVideo: (VideoItem) -> Unit,
    onBeamVideo: (VideoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var renameTarget by remember { mutableStateOf<VideoItem?>(null) }

    if (selectedFolder != null) {
        BackHandler { onSelectFolder(null) }
        val folder = folders.firstOrNull { it.name == selectedFolder }
        val items = folder?.videos.orEmpty()
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = { onSelectFolder(null) },
                        modifier = Modifier.testTag("folder_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(selectedFolder, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${items.size} episodes • ${formatTimeMs(folder?.totalDurationMs ?: 0L)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            items(items, key = { it.id }) { video ->
                VideoRowCard(
                    video = video,
                    onClick = { onPlayVideo(video, items) },
                    onMoveToVault = { onMoveToVault(video) },
                    onShare = { onShareVideo(video) },
                    onRename = { renameTarget = video },
                    onDelete = { onDeleteVideo(video) },
                    onBeam = { onBeamVideo(video) }
                )
            }
            item { Spacer(Modifier.height(96.dp)) }
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Top Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.tagline),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        PresetStatusBadge(
                            preset = activePreset,
                            isBluetooth = audioRoute.isWirelessOrHeadphones,
                            onClick = onOpenAudioTab
                        )
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("refresh_library_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Scan library",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("open_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Settings & Updates",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // In-App GitHub Update Available Banner
            if (updateState is UpdateUiState.UpdateAvailable ||
                updateState is UpdateUiState.Downloading ||
                updateState is UpdateUiState.NeedsInstallPermission ||
                updateState is UpdateUiState.ReadyToInstall
            ) {
                item {
                    UpdateAvailableBanner(
                        updateState = updateState,
                        onActionClick = onOpenUpdateDialog
                    )
                }
            }

            // Netflix-style Cinema Aurora Hero Card
            item {
                CinemaHeroCard(
                    hasRecent = continueWatching.isNotEmpty(),
                    recentTitle = continueWatching.firstOrNull()?.title,
                    onPrimaryClick = {
                        val first = continueWatching.firstOrNull()
                        if (first != null) onResumeProgress(first) else onOpenFilePicker()
                    },
                    onStreamClick = onOpenStreamDialog,
                    onOpenFileClick = onOpenFilePicker
                )
            }

            // Continue Watching row
            if (continueWatching.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.continue_watching),
                            style = MaterialTheme.typography.titleLarge
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(continueWatching, key = { it.mediaUri }) { entry ->
                                ContinueWatchingCard(
                                    item = entry,
                                    onClick = { onResumeProgress(entry) }
                                )
                            }
                        }
                    }
                }
            }

            // Permission Prompt / Empty States
            if (!hasPermission && videos.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(AuroraCyan.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.VideoLibrary,
                                    contentDescription = null,
                                    tint = AuroraCyan,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text("Browse Local Movies & Shows", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = stringResource(R.string.permission_rationale_video),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = onRequestPermission,
                                    colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan),
                                    modifier = Modifier.weight(1f).testTag("grant_video_permission_button")
                                ) {
                                    Text(stringResource(R.string.action_grant_access))
                                }
                                FilledTonalButton(
                                    onClick = onOpenFilePicker,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Pick File")
                                }
                            }
                        }
                    }
                }
            } else if (videos.isEmpty() && !isScanning) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Movie, contentDescription = null, tint = AuroraCyan, modifier = Modifier.size(40.dp))
                            Text(stringResource(R.string.videos_empty_title), style = MaterialTheme.typography.titleLarge)
                            Text(
                                stringResource(R.string.videos_empty_tip),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onOpenFilePicker,
                                    colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan)
                                ) {
                                    Text(stringResource(R.string.action_open_file))
                                }
                                FilledTonalButton(onClick = onOpenStreamDialog) {
                                    Text("Stream URL")
                                }
                            }
                        }
                    }
                }
            }

            // Folders / Series Grouping
            if (folders.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.folders_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(folders, key = { it.name }) { folder ->
                                Surface(
                                    onClick = { onSelectFolder(folder.name) },
                                    modifier = Modifier.width(168.dp).testTag("folder_card_${folder.name}"),
                                    shape = RoundedCornerShape(18.dp),
                                    color = SurfaceElevated,
                                    border = BorderStroke(1.dp, GlassBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(PeriwinkleGlow.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = PeriwinkleGlow)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = folder.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${folder.videos.size} items",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // All Videos Header + Sort Chips
            if (videos.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "${stringResource(R.string.all_videos_title)} (${videos.size})",
                            style = MaterialTheme.typography.titleLarge
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(VideoSortMode.entries) { mode ->
                                val selected = sortMode == mode
                                Surface(
                                    onClick = { onSelectSortMode(mode) },
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) AuroraCyan.copy(alpha = 0.18f) else SurfaceElevated,
                                    border = BorderStroke(1.dp, if (selected) AuroraCyan else GlassBorder),
                                    modifier = Modifier.testTag("sort_chip_${mode.id}")
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) AuroraCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                items(videos, key = { it.id }) { video ->
                    VideoRowCard(
                        video = video,
                        onClick = { onPlayVideo(video, null) },
                        onMoveToVault = { onMoveToVault(video) },
                        onShare = { onShareVideo(video) },
                        onRename = { renameTarget = video },
                        onDelete = { onDeleteVideo(video) },
                        onBeam = { onBeamVideo(video) }
                    )
                }
            }

            item { Spacer(Modifier.height(100.dp)) }
        }
    }

    renameTarget?.let { target ->
        var nameInput by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = SurfaceElevated,
            title = { Text("Rename Video") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("New Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameVideo(target, nameInput)
                        renameTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan)
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CinemaHeroCard(
    hasRecent: Boolean,
    recentTitle: String?,
    onPrimaryClick: () -> Unit,
    onStreamClick: () -> Unit,
    onOpenFileClick: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_cinema_hero)
    } else null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(24.dp))
    ) {
        AsyncImage(
            model = R.drawable.img_cinema_hero,
            contentDescription = stringResource(R.string.cd_hero_banner),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.35f), ObsidianBlack.copy(alpha = 0.92f))
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(15.dp))
                    Text(
                        text = "SILK DSP • MEDIA3 • ZERO ADS",
                        style = MaterialTheme.typography.labelSmall,
                        color = ChampagneGold
                    )
                }
                Text(
                    text = if (hasRecent && !recentTitle.isNullOrBlank()) recentTitle else "Velvet Sound. Pure Cinema.",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onPrimaryClick,
                    colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("hero_primary_play_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (hasRecent) "Resume" else "Open File")
                }
                FilledTonalButton(
                    onClick = onStreamClick,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("hero_stream_url_button")
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Stream URL")
                }
                IconButton(
                    onClick = onOpenFileClick,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(SurfaceHigh.copy(alpha = 0.85f))
                        .testTag("hero_open_file_icon")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = "Open file", tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    item: PlaybackProgressEntity,
    onClick: () -> Unit
) {
    val progress = if (item.durationMs > 0L) (item.positionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    Surface(
        onClick = onClick,
        modifier = Modifier.width(196.dp).testTag("continue_card_${item.title}"),
        shape = RoundedCornerShape(18.dp),
        color = SurfaceElevated,
        border = BorderStroke(1.dp, GlassBorder)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(106.dp)
                    .background(SurfaceHigh),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = item.mediaUri,
                    contentDescription = stringResource(R.string.cd_video_thumbnail),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(modifier = Modifier.fillMaxSize().background(ObsidianBlack.copy(alpha = 0.25f)))
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ObsidianBlack.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = AuroraCyan)
                }
                Text(
                    text = formatTimeMs(item.positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(ObsidianBlack.copy(alpha = 0.78f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = AuroraCyan,
                trackColor = Color.White.copy(alpha = 0.1f)
            )
            Column(modifier = Modifier.padding(10.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${formatTimeMs(item.durationMs)} total", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun VideoRowCard(
    video: VideoItem,
    onClick: () -> Unit,
    onMoveToVault: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onBeam: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("video_card_${video.id}"),
        shape = RoundedCornerShape(18.dp),
        color = SurfaceElevated,
        border = BorderStroke(1.dp, GlassBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(124.dp)
                    .height(74.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceHigh),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = video.uri,
                    contentDescription = stringResource(R.string.cd_video_thumbnail),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = ObsidianBlack.copy(alpha = 0.8f),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp)
                ) {
                    Text(
                        text = formatTimeMs(video.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                if (video.width > 0) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = AuroraCyan.copy(alpha = 0.88f),
                        modifier = Modifier.align(Alignment.TopStart).padding(5.dp)
                    ) {
                        Text(
                            text = video.resolutionBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = OnAuroraCyan,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
                if (video.progressFraction > 0.02f) {
                    LinearProgressIndicator(
                        progress = { video.progressFraction },
                        modifier = Modifier.fillMaxWidth().height(3.dp).align(Alignment.BottomCenter),
                        color = AuroraCyan,
                        trackColor = Color.White.copy(alpha = 0.2f)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${video.folderName} • ${formatFileSize(video.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Play Now") },
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                        onClick = { menuOpen = false; onClick() }
                    )
                    DropdownMenuItem(
                        text = { Text("Beam to PC / TV") },
                        leadingIcon = { Icon(Icons.Rounded.CastConnected, contentDescription = null) },
                        onClick = { menuOpen = false; onBeam() }
                    )
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
                        onClick = { menuOpen = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text("Share") },
                        leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                        onClick = { menuOpen = false; onShare() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_move_to_vault)) },
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                        onClick = { menuOpen = false; onMoveToVault() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = SilkError) },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = SilkError) },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
        }
    }
}
