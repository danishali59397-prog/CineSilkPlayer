package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.audio.AudioOutputRoute
import com.example.audio.AudioPreset
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.GlassBorder
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun NerdStatsOverlay(
    player: ExoPlayer?,
    audioRoute: AudioOutputRoute,
    activePreset: AudioPreset,
    dspBackend: String,
    bassHapticsStatus: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var lines by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    LaunchedEffect(player, audioRoute, activePreset, dspBackend, bassHapticsStatus) {
        while (true) {
            try {
                val vf = player?.videoFormat
                val af = player?.audioFormat
                val dropped = player?.videoDecoderCounters?.droppedBufferCount ?: 0

                val videoCodec = vf?.sampleMimeType?.substringAfterLast('/')?.uppercase() ?: "N/A"
                val resolution = if (vf != null && vf.width > 0 && vf.height > 0) "${vf.width}×${vf.height}" else "N/A"
                val fps = if (vf != null && vf.frameRate > 0f) "%.2f fps".format(vf.frameRate) else "—"
                val audioCodec = af?.sampleMimeType?.substringAfterLast('/')?.uppercase() ?: "N/A"
                val sampleRate = if (af != null && af.sampleRate > 0) "${af.sampleRate / 1000f} kHz" else "—"
                val bitrate = if (af != null && af.bitrate > 0) "${af.bitrate / 1000} kbps" else "—"
                val channels = if (af != null && af.channelCount > 0) "${af.channelCount}ch" else "—"

                val batteryPct = readBatteryPercent(context)
                val thermal = readThermalStatus(context)

                lines = listOf(
                    "Video" to "$videoCodec • $resolution • $fps",
                    "Dropped" to "$dropped frames",
                    "Audio" to "$audioCodec • $channels • $sampleRate • $bitrate",
                    "Output" to audioRoute.deviceName,
                    "DSP" to "${activePreset.shortName} ($dspBackend)",
                    "4D Haptics" to bassHapticsStatus,
                    "System" to "Battery $batteryPct • Thermal $thermal"
                )
            } catch (_: kotlinx.coroutines.CancellationException) {
                break
            } catch (_: Throwable) {
            }
            delay(1000L)
        }
    }

    Surface(
        modifier = modifier
            .widthIn(min = 250.dp, max = 340.dp)
            .testTag("nerd_stats_overlay"),
        shape = RoundedCornerShape(14.dp),
        color = Color.Black.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, GlassBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "STATS FOR NERDS",
                    style = MaterialTheme.typography.labelMedium,
                    color = AuroraCyan,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close stats", tint = Color.White)
                }
            }
            lines.forEach { (k, v) ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(k, style = MaterialTheme.typography.labelSmall, color = ChampagneGold, modifier = Modifier.widthIn(min = 66.dp))
                    Text(v, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.92f))
                }
            }
        }
    }
}

private fun readBatteryPercent(context: Context): String {
    return try {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level >= 0 && scale > 0) "${(level * 100) / scale}%" else "—"
    } catch (_: Throwable) {
        "—"
    }
}

private fun readThermalStatus(context: Context): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "OK"
    return try {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return "OK"
        when (pm.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "Cool"
            PowerManager.THERMAL_STATUS_LIGHT -> "Light"
            PowerManager.THERMAL_STATUS_MODERATE -> "Warm"
            PowerManager.THERMAL_STATUS_SEVERE -> "Hot"
            else -> "High"
        }
    } catch (_: Throwable) {
        "OK"
    }
}
