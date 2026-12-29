package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.data.media.AudioItem
import com.example.ui.components.GlassCard
import com.example.ui.components.PresetStatusBadge
import com.example.ui.components.SilkWaveRibbon
import com.example.ui.components.formatTimeMs
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.OnAuroraCyan
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh

@Composable
fun MusicScreen(
    tracks: List<AudioItem>,
    currentMediaUri: String?,
    isPlaying: Boolean,
    hasPermission: Boolean,
    activePreset: AudioPreset,
    audioRoute: AudioOutputRoute,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onPlayTrack: (AudioItem) -> Unit,
    onOpenAudioFile: () -> Unit,
    onToggleEarbudsSilk: () -> Unit,
    onOpenAudioTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewVinyl = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_music_placeholder)
    } else null

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.music_library_title),
                        style = MaterialTheme.typography.headlineLarge
                    )
                    Text(
                        text = "${tracks.size} tracks • ${audioRoute.deviceName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PresetStatusBadge(
                        preset = activePreset,
                        isBluetooth = audioRoute.isWirelessOrHeadphones,
                        onClick = onOpenAudioTab
                    )
                    IconButton(onClick = onRefresh) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Refresh music",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Silk Music Header Card
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (activePreset != AudioPreset.NORMAL) AuroraCyan.copy(alpha = 0.4f) else GlassBorder
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AsyncImage(
                        model = R.drawable.img_music_placeholder,
                        contentDescription = stringResource(R.string.cd_album_art),
                        placeholder = previewVinyl,
                        error = previewVinyl,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (activePreset == AudioPreset.EARBUDS_SILK) "Earbuds Silk Active" else "Velvet Music Mode",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (activePreset == AudioPreset.EARBUDS_SILK) AuroraCyan else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Smooth highs & rich sub-bass for fatigue-free MP3, AAC & FLAC listening.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                onClick = onToggleEarbudsSilk,
                                shape = RoundedCornerShape(50),
                                color = if (activePreset == AudioPreset.EARBUDS_SILK) AuroraCyan else SurfaceHigh,
                                modifier = Modifier.testTag("music_toggle_silk_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Headphones,
                                        contentDescription = null,
                                        tint = if (activePreset == AudioPreset.EARBUDS_SILK) OnAuroraCyan else AuroraCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (activePreset == AudioPreset.EARBUDS_SILK) "Silk On" else "Enable Silk",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (activePreset == AudioPreset.EARBUDS_SILK) OnAuroraCyan else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            IconButton(
                                onClick = onOpenAudioFile,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(SurfaceHigh)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = "Open audio file")
                            }
                        }
                    }
                }
            }
        }

        if (!hasPermission && tracks.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(36.dp))
                        Text("Allow Local Music Access", style = MaterialTheme.typography.titleLarge)
                        Text(
                            stringResource(R.string.permission_rationale_audio),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onRequestPermission,
                                colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan),
                                modifier = Modifier.testTag("grant_audio_permission_button")
                            ) {
                                Text(stringResource(R.string.action_grant_access))
                            }
                            FilledTonalButton(onClick = onOpenAudioFile) {
                                Text("Pick Audio")
                            }
                        }
                    }
                }
            }
        } else if (tracks.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = AuroraCyan, modifier = Modifier.size(38.dp))
                        Text(stringResource(R.string.music_empty_title), style = MaterialTheme.typography.titleLarge)
                        Text(
                            stringResource(R.string.music_empty_tip),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onOpenAudioFile,
                            colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan)
                        ) {
                            Text("Open Audio File")
                        }
                    }
                }
            }
        } else {
            items(tracks, key = { it.id }) { track ->
                val active = currentMediaUri == track.uri.toString()
                Surface(
                    onClick = { onPlayTrack(track) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("music_track_${track.id}"),
                    shape = RoundedCornerShape(16.dp),
                    color = if (active) AuroraCyan.copy(alpha = 0.12f) else SurfaceElevated,
                    border = BorderStroke(1.dp, if (active) AuroraCyan.copy(alpha = 0.45f) else GlassBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = track.albumArtUri ?: R.drawable.img_music_placeholder,
                                contentDescription = stringResource(R.string.cd_album_art),
                                placeholder = previewVinyl,
                                error = previewVinyl,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (active) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SilkWaveRibbon(
                                        active = isPlaying,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(22.dp)
                                            .padding(horizontal = 6.dp)
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (active) AuroraCyan else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${track.artist} • ${track.album}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = formatTimeMs(track.durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play",
                            tint = if (active) AuroraCyan else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(100.dp)) }
    }
}
