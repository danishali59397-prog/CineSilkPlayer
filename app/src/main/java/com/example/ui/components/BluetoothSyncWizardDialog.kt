package com.example.ui.components

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.audio.BluetoothLatencyStore
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.OnAuroraCyan
import com.example.ui.theme.SurfaceElevated
import kotlinx.coroutines.delay

@Composable
fun BluetoothSyncWizardDialog(
    deviceName: String,
    initialOffsetMs: Int,
    onSaveOffset: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var running by remember { mutableStateOf(false) }
    var pulseActive by remember { mutableStateOf(false) }
    var lastPulseTimeMs by remember { mutableLongStateOf(0L) }
    var measuredOffsetMs by remember { mutableIntStateOf(initialOffsetMs) }
    val samples = remember { mutableStateListOf<Long>() }

    val tone = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 70) }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { tone?.release() }
        }
    }

    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        while (running) {
            lastPulseTimeMs = System.currentTimeMillis()
            pulseActive = true
            runCatching { tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 55) }
            delay(140L)
            pulseActive = false
            delay(660L)
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (pulseActive) 1.24f else 1.0f,
        animationSpec = tween(durationMillis = 120),
        label = "bt_sync_pulse"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        icon = { Icon(Icons.Rounded.Headphones, contentDescription = null, tint = AuroraCyan) },
        title = { Text("Bluetooth Sync Wizard") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Device: $deviceName",
                    style = MaterialTheme.typography.labelLarge,
                    color = ChampagneGold
                )
                Text(
                    text = "Tap the circle right when you HEAR each beep in your earbuds (5 taps recommended).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Surface(
                    onClick = {
                        if (!running) {
                            samples.clear()
                            running = true
                        } else if (lastPulseTimeMs > 0L) {
                            val delta = System.currentTimeMillis() - lastPulseTimeMs
                            if (delta in 0L..500L) {
                                samples.add(delta)
                                measuredOffsetMs = BluetoothLatencyStore.computeCalibratedOffsetMs(samples)
                                if (samples.size >= 5) {
                                    running = false
                                }
                            }
                        }
                    },
                    shape = CircleShape,
                    color = if (pulseActive) AuroraCyan else AuroraCyan.copy(alpha = 0.22f),
                    modifier = Modifier
                        .size(116.dp)
                        .scale(scale)
                        .clip(CircleShape)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (!running && samples.isEmpty()) "Start" else if (running) "TAP\n(${samples.size}/5)" else "Done",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (pulseActive) OnAuroraCyan else AuroraCyan,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                Text(
                    text = "Calibrated offset: ${if (measuredOffsetMs >= 0) "+" else ""}${measuredOffsetMs} ms",
                    style = MaterialTheme.typography.titleMedium,
                    color = AuroraCyan
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = { measuredOffsetMs = (measuredOffsetMs - 10).coerceIn(-500, 500) }) { Text("-10 ms") }
                    TextButton(onClick = { measuredOffsetMs = (measuredOffsetMs + 10).coerceIn(-500, 500) }) { Text("+10 ms") }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    running = false
                    onSaveOffset(measuredOffsetMs)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan)
            ) {
                Text("Save for Device")
            }
        },
        dismissButton = {
            TextButton(onClick = {
                running = false
                onDismiss()
            }) { Text("Cancel") }
        }
    )
}
