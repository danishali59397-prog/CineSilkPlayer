package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.prefs.PlayerPreferences
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.OnAuroraCyan
import com.example.ui.theme.PeriwinkleGlow
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import com.example.update.RemoteReleaseInfo
import com.example.update.UpdateUiState

@Composable
fun UpdateAvailableBanner(
    updateState: UpdateUiState,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val release = when (updateState) {
        is UpdateUiState.UpdateAvailable -> updateState.release
        is UpdateUiState.Downloading -> updateState.release
        is UpdateUiState.NeedsInstallPermission -> updateState.release
        is UpdateUiState.ReadyToInstall -> updateState.release
        else -> return
    }

    Surface(
        onClick = onActionClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("update_available_banner"),
        shape = RoundedCornerShape(18.dp),
        color = AuroraCyan.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = AuroraCyan)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (updateState) {
                            is UpdateUiState.Downloading -> "Downloading v${release.versionName} (${updateState.progressPercent}%)"
                            is UpdateUiState.NeedsInstallPermission -> "Allow Install to finish v${release.versionName}"
                            is UpdateUiState.ReadyToInstall -> "Ready to install v${release.versionName}"
                            else -> "Update Available • v${release.versionName}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = AuroraCyan
                    )
                    Text(
                        text = "Updates in-place — keeps vault, presets & resume history.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (updateState is UpdateUiState.Downloading) {
                LinearProgressIndicator(
                    progress = { updateState.progressPercent / 100f },
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    color = AuroraCyan
                )
            }
        }
    }
}

@Composable
fun UpdateDetailsDialog(
    updateState: UpdateUiState,
    onUpdateNow: (RemoteReleaseInfo) -> Unit,
    onAllowInstall: () -> Unit,
    onRetryInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    val release = when (updateState) {
        is UpdateUiState.UpdateAvailable -> updateState.release
        is UpdateUiState.Downloading -> updateState.release
        is UpdateUiState.NeedsInstallPermission -> updateState.release
        is UpdateUiState.ReadyToInstall -> updateState.release
        else -> return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        icon = { Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = AuroraCyan) },
        title = { Text("CineSilk v${release.versionName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Current: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) → New: v${release.versionName} (build ${release.versionCode})",
                    style = MaterialTheme.typography.labelMedium,
                    color = ChampagneGold
                )
                Text(
                    text = release.releaseNotes.ifBlank { "Latest improvements and fixes from GitHub Releases." },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                when (updateState) {
                    is UpdateUiState.Downloading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                progress = { updateState.progressPercent / 100f },
                                modifier = Modifier.fillMaxWidth(),
                                color = AuroraCyan
                            )
                            Text("Downloading… ${updateState.progressPercent}%", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    is UpdateUiState.NeedsInstallPermission -> {
                        Text(
                            "Grant \"Install unknown apps\" permission for CineSilk Player, then return and tap Install.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ChampagneGold
                        )
                    }
                    else -> Unit
                }
            }
        },
        confirmButton = {
            when (updateState) {
                is UpdateUiState.UpdateAvailable -> Button(
                    onClick = { onUpdateNow(release) },
                    colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan),
                    modifier = Modifier.testTag("update_now_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Update Now")
                }
                is UpdateUiState.NeedsInstallPermission -> Button(
                    onClick = onAllowInstall,
                    colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = OnAuroraCyan)
                ) { Text("Allow Install") }
                is UpdateUiState.ReadyToInstall -> Button(
                    onClick = onRetryInstall,
                    colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan)
                ) { Text("Install APK") }
                is UpdateUiState.Downloading -> CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = AuroraCyan,
                    strokeWidth = 2.5.dp
                )
                UpdateUiState.Idle,
                UpdateUiState.Checking,
                is UpdateUiState.UpToDate,
                is UpdateUiState.Error -> Unit
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Later") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    playerPrefs: PlayerPreferences,
    updateState: UpdateUiState,
    onCheckUpdates: () -> Unit,
    onSaveCustomRepo: (String) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onToggleAmbilight: (Boolean) -> Unit,
    onToggleSpatializer: (Boolean) -> Unit,
    onToggleMatchFrameRate: (Boolean) -> Unit,
    onToggleKnockAlert: (Boolean) -> Unit,
    onToggleAutoMatchSubtitles: (Boolean) -> Unit = {},
    onToggleLoudnessNorm: (Boolean) -> Unit = {},
    onSelectCrossfadeSeconds: (Int) -> Unit = {},
    onSetDoubleTapSeconds: (Int) -> Unit = {},
    onSetHoldSpeedMultiplier: (Float) -> Unit = {},
    onDismiss: () -> Unit
) {
    var repoInput by remember(playerPrefs.customGithubRepo) {
        mutableStateOf(playerPrefs.customGithubRepo.ifBlank { BuildConfig.GITHUB_REPO })
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceElevated
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = AuroraCyan)
                    Column {
                        Text("Settings & Updates", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "CineSilk Player v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // GitHub Releases Auto-Updater
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("In-App GitHub Updater", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = repoInput,
                            onValueChange = { repoInput = it },
                            label = { Text("GitHub Repo (owner/repo)") },
                            placeholder = { Text(if (BuildConfig.GITHUB_REPO.isBlank()) "e.g. username/cinesilk" else BuildConfig.GITHUB_REPO) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("settings_github_repo_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onSaveCustomRepo(repoInput)
                                    onCheckUpdates()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan),
                                modifier = Modifier.weight(1f).testTag("settings_check_updates_button")
                            ) {
                                Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Check for Updates")
                            }
                        }
                        when (updateState) {
                            is UpdateUiState.Checking -> Text("Checking GitHub Releases…", style = MaterialTheme.typography.bodySmall, color = AuroraCyan)
                            is UpdateUiState.UpToDate -> Text("You're on the latest build (v${updateState.currentVersionName}).", style = MaterialTheme.typography.bodySmall, color = AuroraCyan)
                            is UpdateUiState.Error -> Text(updateState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            else -> Unit
                        }
                    }
                }
            }

            // Next-Gen Cinema & Earbuds Toggles
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Next-Gen Cinema & Audio", style = MaterialTheme.typography.titleMedium)

                        SettingsToggleRow(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "OLED Ambilight Edge Glow",
                            subtitle = "Subtle radial glow behind letterbox bars sampled at ~5 FPS",
                            checked = playerPrefs.ambilightEnabled,
                            accent = AuroraCyan,
                            onCheckedChange = onToggleAmbilight
                        )
                        SettingsToggleRow(
                            icon = Icons.Rounded.SurroundSound,
                            title = "3D Cinema Spatializer / Crossfeed",
                            subtitle = "Wider, non-fatiguing theater soundstage on wireless earbuds",
                            checked = playerPrefs.spatializerEnabled,
                            accent = PeriwinkleGlow,
                            onCheckedChange = onToggleSpatializer
                        )
                        SettingsToggleRow(
                            icon = Icons.Rounded.HighQuality,
                            title = "Match Cinema Frame Rate",
                            subtitle = "Aligns display refresh rate to 24/25/30/60fps videos (API 30+)",
                            checked = playerPrefs.matchFrameRateEnabled,
                            accent = ChampagneGold,
                            onCheckedChange = onToggleMatchFrameRate
                        )
                        SettingsToggleRow(
                            icon = Icons.Rounded.Hearing,
                            title = "Ambient Knock / Call Alert",
                            subtitle = "Opt-in offline mic spike detector ducks audio on sudden loud knocks",
                            checked = playerPrefs.ambientKnockAlertEnabled,
                            accent = ChampagneGold,
                            onCheckedChange = onToggleKnockAlert
                        )
                        SettingsToggleRow(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "Smart Subtitle Auto-Match",
                            subtitle = "Auto-loads matching .srt/.vtt beside video or in Download/Subtitles",
                            checked = playerPrefs.autoMatchSubtitles,
                            accent = AuroraCyan,
                            onCheckedChange = onToggleAutoMatchSubtitles
                        )
                        SettingsToggleRow(
                            icon = Icons.Rounded.SurroundSound,
                            title = "Music Loudness Normalization",
                            subtitle = "Levels quiet & loud songs smoothly via DynamicsProcessing limiter",
                            checked = playerPrefs.loudnessNormalizationEnabled,
                            accent = PeriwinkleGlow,
                            onCheckedChange = onToggleLoudnessNorm
                        )
                    }
                }
            }

            // Gestures & Music Crossfade
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Gestures & Music Crossfade", style = MaterialTheme.typography.titleMedium)

                        Text("Double-Tap Skip Interval", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(5, 10, 15, 30).forEach { sec ->
                                val selected = playerPrefs.doubleTapSeekSeconds == sec
                                Surface(
                                    onClick = { onSetDoubleTapSeconds(sec) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) AuroraCyan.copy(alpha = 0.2f) else SurfaceHigh,
                                    border = BorderStroke(1.dp, if (selected) AuroraCyan else GlassBorder),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "${sec}s",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) AuroraCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp)
                                    )
                                }
                            }
                        }

                        Text("Long-Press Hold Speed", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(1.5f, 2.0f, 2.5f, 3.0f).forEach { spd ->
                                val selected = playerPrefs.holdSpeedMultiplier == spd
                                Surface(
                                    onClick = { onSetHoldSpeedMultiplier(spd) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) ChampagneGold.copy(alpha = 0.2f) else SurfaceHigh,
                                    border = BorderStroke(1.dp, if (selected) ChampagneGold else GlassBorder),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "${spd}x",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp)
                                    )
                                }
                            }
                        }

                        Text("Music Crossfade", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(0, 2, 4, 6, 8).forEach { sec ->
                                val selected = playerPrefs.crossfadeSeconds == sec
                                Surface(
                                    onClick = { onSelectCrossfadeSeconds(sec) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) PeriwinkleGlow.copy(alpha = 0.22f) else SurfaceHigh,
                                    border = BorderStroke(1.dp, if (selected) PeriwinkleGlow else GlassBorder),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = if (sec == 0) "Off" else "${sec}s",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) PeriwinkleGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Offline JSON Backup & Restore
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Offline Settings & Resume Backup", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Export or restore all custom EQ presets, audio settings, bookmarks, and watch resume history as a single local JSON file.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            FilledTonalButton(
                                onClick = onExportBackup,
                                modifier = Modifier.weight(1f).testTag("settings_export_backup_button")
                            ) {
                                Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export")
                            }
                            FilledTonalButton(
                                onClick = onImportBackup,
                                modifier = Modifier.weight(1f).testTag("settings_import_backup_button")
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import")
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = OnAuroraCyan)
        )
    }
}
