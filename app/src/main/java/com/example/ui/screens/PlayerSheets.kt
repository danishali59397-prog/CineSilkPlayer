package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.player.PictureGradingConfig
import com.example.player.PictureGradingLabPanel
import com.example.player.SleepTimerOption
import com.example.player.SubtitleStyleConfig
import com.example.player.TrackOption
import com.example.player.VisualProfile
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.OnAuroraCyan
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioTracksBottomSheet(
    tracks: List<TrackOption>,
    onSelect: (TrackOption) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Audiotrack, contentDescription = null, tint = AuroraCyan)
                Text("Audio Tracks", style = MaterialTheme.typography.headlineMedium)
            }
            if (tracks.isEmpty()) {
                Text(
                    "Default single audio stream active.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                tracks.forEach { track ->
                    SelectableSheetRow(
                        title = track.label,
                        subtitle = if (track.language.isNotBlank()) "Language: ${track.language}" else "Audio Track",
                        selected = track.isSelected,
                        onClick = {
                            onSelect(track)
                            onDismiss()
                        }
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitlesBottomSheet(
    tracks: List<TrackOption>,
    externalSubtitleName: String?,
    secondarySubtitleName: String? = null,
    style: SubtitleStyleConfig,
    onSelectTrack: (TrackOption) -> Unit,
    onPickExternalSubtitle: () -> Unit,
    onPickSecondarySubtitle: () -> Unit = {},
    onClearSecondarySubtitle: () -> Unit = {},
    onOpenDialogueFinder: () -> Unit = {},
    onUpdateStyle: (SubtitleStyleConfig) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceElevated
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.ClosedCaption, contentDescription = null, tint = ChampagneGold)
                            Text("Subtitles Pro", style = MaterialTheme.typography.headlineMedium)
                        }
                        FilledTonalButton(
                            onClick = onPickExternalSubtitle,
                            modifier = Modifier.testTag("pick_external_subtitle_button")
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Load .SRT")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(
                            onClick = onPickSecondarySubtitle,
                            modifier = Modifier.weight(1f).testTag("pick_secondary_subtitle_button")
                        ) {
                            Text(if (secondarySubtitleName != null) "Replace 2nd Sub" else "Dual Sub (Top)")
                        }
                        FilledTonalButton(
                            onClick = {
                                onDismiss()
                                onOpenDialogueFinder()
                            },
                            modifier = Modifier.weight(1f).testTag("open_dialogue_finder_button")
                        ) {
                            Text("Find Dialogue")
                        }
                    }
                    if (!secondarySubtitleName.isNullOrBlank()) {
                        Surface(
                            onClick = onClearSecondarySubtitle,
                            shape = RoundedCornerShape(12.dp),
                            color = AuroraCyan.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Top dual sub: $secondarySubtitleName  (Tap to clear)",
                                style = MaterialTheme.typography.bodySmall,
                                color = AuroraCyan,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
            if (!externalSubtitleName.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ChampagneGold.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "External active: $externalSubtitleName",
                            style = MaterialTheme.typography.bodySmall,
                            color = ChampagneGold,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
            items(tracks) { track ->
                SelectableSheetRow(
                    title = track.label,
                    subtitle = if (track.isOffOption) "Hide subtitles" else track.language.ifBlank { "Embedded Subtitle" },
                    selected = track.isSelected && externalSubtitleName == null,
                    onClick = {
                        onSelectTrack(track)
                        onDismiss()
                    }
                )
            }
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceHigh,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Subtitle Appearance & Sync", style = MaterialTheme.typography.titleMedium)

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Font Size", style = MaterialTheme.typography.bodyMedium)
                            Text("${style.fontSizeSp.roundToInt()} sp", style = MaterialTheme.typography.labelMedium, color = AuroraCyan)
                        }
                        Slider(
                            value = style.fontSizeSp,
                            onValueChange = { onUpdateStyle(style.copy(fontSizeSp = it)) },
                            valueRange = 12f..32f,
                            colors = SliderDefaults.colors(thumbColor = AuroraCyan, activeTrackColor = AuroraCyan)
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Background Opacity", style = MaterialTheme.typography.bodyMedium)
                            Text("${(style.bgOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = AuroraCyan)
                        }
                        Slider(
                            value = style.bgOpacity,
                            onValueChange = { onUpdateStyle(style.copy(bgOpacity = it)) },
                            valueRange = 0f..0.95f,
                            colors = SliderDefaults.colors(thumbColor = AuroraCyan, activeTrackColor = AuroraCyan)
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Subtitle Sync Delay", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${if (style.delayMs > 0) "+" else ""}${style.delayMs} ms",
                                style = MaterialTheme.typography.labelMedium,
                                color = ChampagneGold
                            )
                        }
                        Slider(
                            value = style.delayMs.toFloat(),
                            onValueChange = { onUpdateStyle(style.copy(delayMs = (it / 50f).roundToInt() * 50)) },
                            valueRange = -5000f..5000f,
                            colors = SliderDefaults.colors(thumbColor = ChampagneGold, activeTrackColor = ChampagneGold)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Color", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                listOf(0xFFFFFFFF.toInt(), 0xFFF5C26B.toInt(), 0xFF4CE6D2.toInt(), 0xFFFFF59D.toInt()).forEach { argb ->
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .clickable { onUpdateStyle(style.copy(textColorArgb = argb)) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (style.textColorArgb == argb) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected color", tint = Color.Black, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Drop Shadow", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = style.hasShadow,
                                onCheckedChange = { onUpdateStyle(style.copy(hasShadow = it)) },
                                colors = SwitchDefaults.colors(checkedTrackColor = AuroraCyan, checkedThumbColor = OnAuroraCyan)
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisualAndOptionsSheet(
    currentSpeed: Float,
    currentVisualProfile: VisualProfile,
    sleepTimerRemainingSec: Int?,
    doubleTapSeconds: Int,
    autoNextEpisode: Boolean,
    skipSilenceEnabled: Boolean = false,
    pictureGrading: PictureGradingConfig = PictureGradingConfig(),
    onSelectSpeed: (Float) -> Unit,
    onSelectVisualProfile: (VisualProfile) -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onSetDoubleTapSeconds: (Int) -> Unit,
    onSetAutoNextEpisode: (Boolean) -> Unit,
    onToggleSkipSilence: (Boolean) -> Unit = {},
    onUpdatePictureGrading: (PictureGradingConfig) -> Unit = {},
    onSavePictureGrading: (PictureGradingConfig) -> Unit = {},
    onDismiss: () -> Unit
) {
    val speeds = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
    var showGradingLab by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceElevated
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = AuroraCyan)
                        Text("Playback Speed", style = MaterialTheme.typography.titleMedium)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(speeds) { speed ->
                            val selected = currentSpeed == speed
                            Surface(
                                onClick = { onSelectSpeed(speed) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) AuroraCyan else SurfaceHigh,
                                border = BorderStroke(1.dp, if (selected) AuroraCyan else GlassBorder)
                            ) {
                                Text(
                                    text = "${speed}x",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) OnAuroraCyan else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = ChampagneGold)
                        Text("Cinema Picture Mode", style = MaterialTheme.typography.titleMedium)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(VisualProfile.entries) { profile ->
                            val selected = currentVisualProfile == profile
                            Surface(
                                onClick = { onSelectVisualProfile(profile) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) ChampagneGold.copy(alpha = 0.18f) else SurfaceHigh,
                                border = BorderStroke(1.dp, if (selected) ChampagneGold else GlassBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (profile == VisualProfile.WARM_EYE_CARE) {
                                        Icon(Icons.Rounded.Nightlight, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(16.dp))
                                    }
                                    Text(
                                        text = profile.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = currentVisualProfile.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = { showGradingLab = !showGradingLab },
                        modifier = Modifier.fillMaxWidth().testTag("toggle_grading_lab_button")
                    ) {
                        Text(if (showGradingLab) "Hide Custom Cinema Look" else "Open Pro Picture Grading Lab")
                    }
                    if (showGradingLab) {
                        PictureGradingLabPanel(
                            config = pictureGrading,
                            onChange = onUpdatePictureGrading,
                            onSave = { onSavePictureGrading(pictureGrading) },
                            onReset = {
                                val reset = PictureGradingConfig()
                                onUpdatePictureGrading(reset)
                                onSavePictureGrading(reset)
                            }
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = AuroraCyan)
                        Text(
                            text = if (sleepTimerRemainingSec != null) {
                                "Sleep Timer (${sleepTimerRemainingSec / 60}m ${sleepTimerRemainingSec % 60}s left)"
                            } else {
                                "Sleep Timer"
                            },
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SleepTimerOption.entries) { opt ->
                            Surface(
                                onClick = { onSelectSleepTimer(opt) },
                                shape = RoundedCornerShape(12.dp),
                                color = SurfaceHigh,
                                border = BorderStroke(1.dp, GlassBorder)
                            ) {
                                Text(
                                    text = opt.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceHigh,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Double-Tap Seek Interval", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5, 10, 15, 30).forEach { sec ->
                                val selected = doubleTapSeconds == sec
                                Surface(
                                    onClick = { onSetDoubleTapSeconds(sec) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) AuroraCyan.copy(alpha = 0.18f) else SurfaceElevated,
                                    border = BorderStroke(1.dp, if (selected) AuroraCyan else GlassBorder)
                                ) {
                                    Text(
                                        text = "${sec}s",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) AuroraCyan else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Auto-Next Episode", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = autoNextEpisode,
                                onCheckedChange = onSetAutoNextEpisode,
                                colors = SwitchDefaults.colors(checkedTrackColor = AuroraCyan, checkedThumbColor = OnAuroraCyan)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text("Skip Silence", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Ideal for lectures, podcasts & slow talks",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = skipSilenceEnabled,
                                onCheckedChange = onToggleSkipSilence,
                                colors = SwitchDefaults.colors(checkedTrackColor = ChampagneGold, checkedThumbColor = OnAuroraCyan),
                                modifier = Modifier.testTag("skip_silence_toggle")
                            )
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Done")
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SelectableSheetRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) AuroraCyan.copy(alpha = 0.14f) else SurfaceHigh,
        border = BorderStroke(1.dp, if (selected) AuroraCyan else GlassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) AuroraCyan else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = AuroraCyan)
            }
        }
    }
}
