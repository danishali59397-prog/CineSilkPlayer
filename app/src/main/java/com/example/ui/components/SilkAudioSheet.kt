package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.audio.BassHapticsIntensity
import com.example.audio.SILK_EQ_LABELS
import com.example.audio.SilkDspConfig
import com.example.audio.SilkDspCurveCalculator
import com.example.audio.SilkEngineStatus
import com.example.data.db.CustomEqPresetEntity
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnAuroraCyan
import com.example.ui.theme.PeriwinkleGlow
import com.example.ui.theme.SilkError
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import kotlin.math.roundToInt

/**
 * Full Silk DSP Audio Engine control panel — reusable in both the dedicated Silk DSP tab
 * and the in-player bottom sheet for real-time tuning while watching movies or listening to music.
 */
@Composable
fun SilkAudioPanel(
    config: SilkDspConfig,
    engineStatus: SilkEngineStatus,
    audioRoute: AudioOutputRoute,
    customPresets: List<CustomEqPresetEntity>,
    onSelectPreset: (AudioPreset) -> Unit,
    onUpdateConfig: ((SilkDspConfig) -> SilkDspConfig) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onApplyCustomPreset: (CustomEqPresetEntity) -> Unit,
    onDeleteCustomPreset: (Int) -> Unit,
    spatializerEnabled: Boolean = false,
    spatialBackendLabel: String = "Off",
    onToggleSpatializer: ((Boolean) -> Unit)? = null,
    onOpenBtSyncWizard: (() -> Unit)? = null,
    ambientKnockEnabled: Boolean = false,
    onToggleAmbientKnock: ((Boolean) -> Unit)? = null,
    adaptSoundEnabled: Boolean = false,
    onToggleAdaptSound: ((Boolean) -> Unit)? = null,
    onOpenHearingWizard: (() -> Unit)? = null,
    bassHapticsIntensity: BassHapticsIntensity = BassHapticsIntensity.OFF,
    bassHapticsStatus: String = "Off",
    onSelectBassHaptics: ((BassHapticsIntensity) -> Unit)? = null,
    showHeroBanner: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    modifier: Modifier = Modifier
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    val computed = remember(config) { SilkDspCurveCalculator.compute(config) }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (showHeroBanner) {
            item {
                SilkHeroHeader(audioRoute = audioRoute, config = config, engineStatus = engineStatus)
            }
        } else {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Silk Audio Engine",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${audioRoute.deviceName} • ${if (computed.bypass) "Untouched Bypass" else engineStatus.backend}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (computed.bypass) MaterialTheme.colorScheme.onSurfaceVariant else AuroraCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { onSelectPreset(AudioPreset.NORMAL) },
                        modifier = Modifier.testTag("dsp_reset_normal_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = "Reset to Normal",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 1-Tap Smart Audio Presets
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Smart Audio Presets",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(AudioPreset.entries) { preset ->
                        PresetCard(
                            preset = preset,
                            selected = config.preset == preset,
                            onClick = { onSelectPreset(preset) }
                        )
                    }
                }
                Text(
                    text = config.preset.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
            }
        }

        // Live Frequency Response Curve + 10-Band EQ
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "10-Band Visual Equalizer",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (computed.bypass) "Flat bypass (0.0 dB)" else "Soft-knee limiter active",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (computed.bypass) MaterialTheme.colorScheme.onSurfaceVariant else AuroraCyan
                            )
                        }
                        FilledTonalButton(
                            onClick = { showSaveDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("save_custom_eq_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Save")
                        }
                    }

                    FrequencyCurveVisualizer(
                        gainsDb = computed.bandGainsDb,
                        bypass = computed.bypass,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianBlack.copy(alpha = 0.7f))
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        for (i in 0 until 10) {
                            VerticalEqBandSlider(
                                label = SILK_EQ_LABELS[i],
                                valueDb = config.eqBandsDb.getOrElse(i) { 0f },
                                onValueChange = { newVal ->
                                    onUpdateConfig { current ->
                                        val updated = current.eqBandsDb.toMutableList()
                                        while (updated.size < 10) updated.add(0f)
                                        updated[i] = newVal
                                        current.copy(
                                            preset = AudioPreset.CUSTOM_PRO,
                                            eqBandsDb = updated
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Manual Fine-Tuning Sliders
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Fine-Tuning Controls",
                        style = MaterialTheme.typography.titleMedium
                    )
                    DspSliderRow(
                        label = "Voice Clarity",
                        valueText = "${config.voiceClarity}%",
                        value = config.voiceClarity.toFloat(),
                        range = 0f..100f,
                        accent = ChampagneGold,
                        icon = Icons.Rounded.RecordVoiceOver,
                        testTag = "slider_voice_clarity"
                    ) { v ->
                        onUpdateConfig {
                            it.copy(
                                preset = if (it.preset == AudioPreset.NORMAL && v > 0) AudioPreset.CRYSTAL_DIALOGUE else it.preset,
                                voiceClarity = v.roundToInt()
                            )
                        }
                    }
                    DspSliderRow(
                        label = "Noise & Boom Reduction",
                        valueText = "${config.noiseAndBoomReduction}%",
                        value = config.noiseAndBoomReduction.toFloat(),
                        range = 0f..100f,
                        accent = PeriwinkleGlow,
                        icon = Icons.Rounded.Shield,
                        testTag = "slider_noise_reduction"
                    ) { v ->
                        onUpdateConfig {
                            it.copy(
                                preset = if (it.preset == AudioPreset.NORMAL && v > 0) AudioPreset.CRYSTAL_DIALOGUE else it.preset,
                                noiseAndBoomReduction = v.roundToInt()
                            )
                        }
                    }
                    DspSliderRow(
                        label = "Earbuds Softness / Warmth",
                        valueText = "${config.earbudsSoftness}%",
                        value = config.earbudsSoftness.toFloat(),
                        range = 0f..100f,
                        accent = AuroraCyan,
                        icon = Icons.Rounded.Headphones,
                        testTag = "slider_earbuds_softness"
                    ) { v ->
                        onUpdateConfig {
                            it.copy(
                                preset = if (it.preset == AudioPreset.NORMAL && v > 0) AudioPreset.EARBUDS_SILK else it.preset,
                                earbudsSoftness = v.roundToInt()
                            )
                        }
                    }
                    DspSliderRow(
                        label = "Safe Volume Boost",
                        valueText = "${config.volumeBoostPercent}%",
                        value = config.volumeBoostPercent.toFloat(),
                        range = 100f..200f,
                        accent = if (config.volumeBoostPercent > 150) ChampagneGold else AuroraCyan,
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        testTag = "slider_volume_boost"
                    ) { v ->
                        onUpdateConfig {
                            it.copy(
                                preset = if (it.preset == AudioPreset.NORMAL && v > 100) AudioPreset.CUSTOM_PRO else it.preset,
                                volumeBoostPercent = v.roundToInt()
                            )
                        }
                    }
                    DspSliderRow(
                        label = "Audio Delay / Lip-Sync",
                        valueText = "${if (config.audioDelayMs > 0) "+" else ""}${config.audioDelayMs} ms",
                        value = config.audioDelayMs.toFloat(),
                        range = -500f..500f,
                        accent = PeriwinkleGlow,
                        icon = Icons.Rounded.Tune,
                        testTag = "slider_audio_delay"
                    ) { v ->
                        onUpdateConfig { it.copy(audioDelayMs = (v / 10f).roundToInt() * 10) }
                    }
                }
            }
        }

        // Bluetooth Earbuds Auto-Profile Toggle (OFF by default)
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = stringResource(R.string.bt_auto_profile),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.bt_auto_profile_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.btAutoSwitchEnabled,
                            onCheckedChange = { checked ->
                                onUpdateConfig { it.copy(btAutoSwitchEnabled = checked) }
                            },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = AuroraCyan,
                                checkedThumbColor = OnAuroraCyan
                            ),
                            modifier = Modifier.testTag("bt_auto_switch_toggle")
                        )
                    }
                    if (config.btAutoSwitchEnabled) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(
                                AudioPreset.EARBUDS_SILK,
                                AudioPreset.CRYSTAL_DIALOGUE,
                                AudioPreset.MUSIC_STUDIO
                            ).forEach { target ->
                                val selected = config.btPreferredPreset == target
                                Surface(
                                    onClick = { onUpdateConfig { it.copy(btPreferredPreset = target) } },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) AuroraCyan.copy(alpha = 0.16f) else SurfaceHigh,
                                    border = BorderStroke(1.dp, if (selected) AuroraCyan else GlassBorder)
                                ) {
                                    Text(
                                        text = target.shortName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) AuroraCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Spatial Cinema Stage, Bluetooth Sync Wizard & Earbuds Quick-Hear Awareness
        if (onToggleSpatializer != null || onOpenBtSyncWizard != null || onToggleAmbientKnock != null) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Spatial Stage & Earbuds Tools",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (onToggleSpatializer != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text("3D Cinema Spatializer", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (spatializerEnabled) spatialBackendLabel else "Wider theater crossfeed on earbuds",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (spatializerEnabled) AuroraCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = spatializerEnabled,
                                    onCheckedChange = onToggleSpatializer,
                                    colors = SwitchDefaults.colors(
                                        checkedTrackColor = AuroraCyan,
                                        checkedThumbColor = OnAuroraCyan
                                    ),
                                    modifier = Modifier.testTag("spatializer_toggle")
                                )
                            }
                        }
                        if (onToggleAmbientKnock != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text("Ambient Knock / Call Alert", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Offline mic spike monitor ducks audio if someone knocks or calls (opt-in)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = ambientKnockEnabled,
                                    onCheckedChange = onToggleAmbientKnock,
                                    colors = SwitchDefaults.colors(
                                        checkedTrackColor = ChampagneGold,
                                        checkedThumbColor = OnAuroraCyan
                                    ),
                                    modifier = Modifier.testTag("ambient_knock_toggle")
                                )
                            }
                        }
                        if (onOpenBtSyncWizard != null) {
                            FilledTonalButton(
                                onClick = onOpenBtSyncWizard,
                                modifier = Modifier.fillMaxWidth().testTag("open_bt_sync_wizard_button")
                            ) {
                                Icon(Icons.Rounded.Headphones, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Bluetooth Lip-Sync Wizard (${audioRoute.deviceName})")
                            }
                        }
                    }
                }
            }
        }

        // Adapt Sound Personal Hearing Calibration & 4D Cinema Bass Haptics
        if (onToggleAdaptSound != null || onOpenHearingWizard != null || onSelectBassHaptics != null) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Adapt Sound & 4D Bass Haptics", style = MaterialTheme.typography.titleMedium)

                        if (onToggleAdaptSound != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text("Adapt Sound (Personal Ear EQ)", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Applies your calibrated Left/Right hearing profile per Bluetooth device",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = adaptSoundEnabled,
                                    onCheckedChange = onToggleAdaptSound,
                                    colors = SwitchDefaults.colors(checkedTrackColor = AuroraCyan, checkedThumbColor = OnAuroraCyan),
                                    modifier = Modifier.testTag("adapt_sound_toggle")
                                )
                            }
                        }

                        if (onOpenHearingWizard != null) {
                            FilledTonalButton(
                                onClick = onOpenHearingWizard,
                                modifier = Modifier.fillMaxWidth().testTag("open_hearing_wizard_button")
                            ) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Run 30s Hearing Calibration Wizard")
                            }
                        }

                        if (onSelectBassHaptics != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("4D Cinema Bass Haptics", style = MaterialTheme.typography.titleSmall)
                                    Text(bassHapticsStatus, style = MaterialTheme.typography.labelSmall, color = ChampagneGold)
                                }
                                Text(
                                    "Pulses gently on heavy sub-bass drops (20–100 Hz); silent on dialogue.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                    BassHapticsIntensity.entries.forEach { level ->
                                        val selected = bassHapticsIntensity == level
                                        Surface(
                                            onClick = { onSelectBassHaptics(level) },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) ChampagneGold.copy(alpha = 0.2f) else SurfaceHigh,
                                            border = BorderStroke(1.dp, if (selected) ChampagneGold else GlassBorder),
                                            modifier = Modifier.weight(1f).testTag("bass_haptics_${level.id}")
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = level.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Saved Custom EQ Presets
        if (customPresets.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Saved Custom Presets",
                        style = MaterialTheme.typography.titleMedium
                    )
                    customPresets.forEach { preset ->
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Voice ${preset.voiceClarity}% • Soft ${preset.earbudsSoftness}% • Boost ${preset.volumeBoostPercent}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { onApplyCustomPreset(preset) }) {
                                    Text("Apply", color = AuroraCyan)
                                }
                                IconButton(onClick = { onDeleteCustomPreset(preset.id) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete preset",
                                        tint = SilkError
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showSaveDialog) {
        var presetName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = SurfaceElevated,
            title = { Text("Save Custom EQ Preset") },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Preset Name") },
                    placeholder = { Text("e.g. Late Night Earbuds") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (presetName.isNotBlank()) {
                            onSaveCustomPreset(presetName)
                            showSaveDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SilkHeroHeader(
    audioRoute: AudioOutputRoute,
    config: SilkDspConfig,
    engineStatus: SilkEngineStatus
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_earbuds_silk)
    } else null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(24.dp))
    ) {
        AsyncImage(
            model = R.drawable.img_earbuds_silk,
            contentDescription = stringResource(R.string.cd_earbuds_banner),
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
                        listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.45f), ObsidianBlack.copy(alpha = 0.92f))
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = AuroraCyan.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = audioRoute.deviceName,
                        style = MaterialTheme.typography.labelMedium,
                        color = AuroraCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = SurfaceElevated.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, GlassBorder)
                ) {
                    Text(
                        text = config.preset.shortName,
                        style = MaterialTheme.typography.labelMedium,
                        color = ChampagneGold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.silk_engine_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = engineStatus.backend,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PresetCard(
    preset: AudioPreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val icon = when (preset) {
        AudioPreset.NORMAL -> Icons.Rounded.GraphicEq
        AudioPreset.EARBUDS_SILK -> Icons.Rounded.Headphones
        AudioPreset.CRYSTAL_DIALOGUE -> Icons.Rounded.RecordVoiceOver
        AudioPreset.NIGHT_CINEMA -> Icons.Rounded.NightlightRound
        AudioPreset.MUSIC_STUDIO -> Icons.Rounded.AutoAwesome
        AudioPreset.CUSTOM_PRO -> Icons.Rounded.Tune
    }
    val accent = when (preset) {
        AudioPreset.CRYSTAL_DIALOGUE -> ChampagneGold
        AudioPreset.NIGHT_CINEMA -> PeriwinkleGlow
        else -> AuroraCyan
    }
    Surface(
        onClick = onClick,
        modifier = Modifier
            .width(126.dp)
            .testTag("preset_card_${preset.id}"),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else SurfaceHigh,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else GlassBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (selected) accent.copy(alpha = 0.24f) else ObsidianBlack.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = preset.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FrequencyCurveVisualizer(
    gainsDb: FloatArray,
    bypass: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val padX = 16.dp.toPx()
        val padY = 14.dp.toPx()
        val midY = h / 2f
        val usableW = (w - padX * 2).coerceAtLeast(1f)
        val usableHalfH = ((h - padY * 2) / 2f).coerceAtLeast(1f)

        // Zero dB reference line
        drawLine(
            color = Color.White.copy(alpha = 0.12f),
            start = Offset(padX, midY),
            end = Offset(w - padX, midY),
            strokeWidth = 1.5f
        )

        val points = gainsDb.mapIndexed { index, db ->
            val x = padX + (index / 9f) * usableW
            val norm = (db / 12f).coerceIn(-1f, 1f)
            val y = midY - norm * usableHalfH
            Offset(x, y)
        }

        val curve = Path()
        val fillPath = Path()
        if (points.isNotEmpty()) {
            curve.moveTo(points.first().x, points.first().y)
            fillPath.moveTo(points.first().x, midY)
            fillPath.lineTo(points.first().x, points.first().y)

            for (i in 0 until points.lastIndex) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val cx = (p0.x + p1.x) / 2f
                curve.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                fillPath.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
            }
            fillPath.lineTo(points.last().x, midY)
            fillPath.close()
        }

        val lineBrush = if (bypass) {
            Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.35f)))
        } else {
            Brush.horizontalGradient(listOf(PeriwinkleGlow, AuroraCyan, ChampagneGold))
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(
                    (if (bypass) Color.White else AuroraCyan).copy(alpha = 0.24f),
                    Color.Transparent
                )
            )
        )
        drawPath(
            path = curve,
            brush = lineBrush,
            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
        )

        points.forEach { pt ->
            drawCircle(
                color = if (bypass) Color.White.copy(alpha = 0.5f) else AuroraCyan,
                radius = 4.5f,
                center = pt
            )
        }
    }
}

@Composable
private fun VerticalEqBandSlider(
    label: String,
    valueDb: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = SilkDspCurveCalculator.formatGainDb(valueDb),
            style = MaterialTheme.typography.labelSmall,
            color = if (valueDb != 0f) AuroraCyan else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .height(104.dp)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Slider(
                value = valueDb,
                onValueChange = onValueChange,
                valueRange = -12f..12f,
                colors = SliderDefaults.colors(
                    thumbColor = AuroraCyan,
                    activeTrackColor = AuroraCyan,
                    inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                ),
                modifier = Modifier
                    .width(96.dp)
                    .graphicsLayer {
                        rotationZ = -90f
                    }
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun DspSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text(label, style = MaterialTheme.typography.titleSmall)
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = Color.White.copy(alpha = 0.14f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}
