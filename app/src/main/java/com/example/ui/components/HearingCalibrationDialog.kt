package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.audio.HEARING_TEST_FREQUENCIES_HZ
import com.example.audio.HearingChannel
import com.example.audio.HearingCurveCalculator
import com.example.audio.HearingProfile
import com.example.audio.HearingResponse
import com.example.audio.HearingToneSynthesizer
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.OnAuroraCyan
import com.example.ui.theme.PeriwinkleGlow
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import kotlinx.coroutines.launch

@Composable
fun HearingCalibrationDialog(
    deviceName: String,
    onSaveProfile: (HearingProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val totalSteps = HEARING_TEST_FREQUENCIES_HZ.size * 2 // 6 Left + 6 Right
    var stepIndex by remember { mutableIntStateOf(0) }
    var isPlayingTone by remember { mutableStateOf(false) }
    var completedProfile by remember { mutableStateOf<HearingProfile?>(null) }

    val leftResponses = remember { mutableStateListOf<HearingResponse>() }
    val rightResponses = remember { mutableStateListOf<HearingResponse>() }

    val channel = if (stepIndex < HEARING_TEST_FREQUENCIES_HZ.size) HearingChannel.LEFT else HearingChannel.RIGHT
    val freqIdx = stepIndex % HEARING_TEST_FREQUENCIES_HZ.size
    val currentFreqHz = HEARING_TEST_FREQUENCIES_HZ[freqIdx]

    val playCurrentTone: () -> Unit = {
        if (!isPlayingTone && completedProfile == null) {
            scope.launch {
                isPlayingTone = true
                HearingToneSynthesizer.playTestTone(currentFreqHz, channel)
                isPlayingTone = false
            }
        }
    }

    LaunchedEffect(stepIndex) {
        if (stepIndex < totalSteps) {
            HearingToneSynthesizer.playTestTone(currentFreqHz, channel)
        }
    }

    val pulse by rememberInfiniteTransition(label = "tonePulse").animateFloat(
        initialValue = 0.9f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "scale"
    )

    val submitResponse: (HearingResponse) -> Unit = { resp ->
        if (channel == HearingChannel.LEFT) {
            leftResponses.add(resp)
        } else {
            rightResponses.add(resp)
        }
        val next = stepIndex + 1
        if (next >= totalSteps) {
            completedProfile = HearingCurveCalculator.computeProfile(
                deviceName = deviceName,
                leftResponses = leftResponses.toList(),
                rightResponses = rightResponses.toList()
            )
        } else {
            stepIndex = next
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        icon = { Icon(Icons.Rounded.Headphones, contentDescription = null, tint = AuroraCyan) },
        title = {
            Text(if (completedProfile == null) "Adapt Sound Calibration" else "Calibration Complete")
        },
        text = {
            val done = completedProfile
            if (done == null) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Put on your earbuds. Tell us if you hear each gentle sine tone in your ${channel.label}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LinearProgressIndicator(
                        progress = { (stepIndex + 1f) / totalSteps.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
                        color = if (channel == HearingChannel.LEFT) AuroraCyan else PeriwinkleGlow
                    )
                    Box(
                        modifier = Modifier
                            .size(86.dp)
                            .scale(if (isPlayingTone) pulse else 1f)
                            .clip(CircleShape)
                            .background(
                                (if (channel == HearingChannel.LEFT) AuroraCyan else PeriwinkleGlow).copy(alpha = 0.16f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = if (channel == HearingChannel.LEFT) AuroraCyan else PeriwinkleGlow
                            )
                            Text(
                                text = if (currentFreqHz >= 1000) "${currentFreqHz / 1000} kHz" else "$currentFreqHz Hz",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = channel.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FilledTonalButton(onClick = playCurrentTone, enabled = !isPlayingTone) {
                        Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Play Tone Again")
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        HearingResponse.entries.forEach { resp ->
                            val accent = when (resp) {
                                HearingResponse.HEAR_CLEARLY -> AuroraCyan
                                HearingResponse.BARELY -> ChampagneGold
                                HearingResponse.NO -> PeriwinkleGlow
                            }
                            Surface(
                                onClick = { submitResponse(resp) },
                                shape = RoundedCornerShape(12.dp),
                                color = accent.copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("hearing_resp_${resp.name.lowercase()}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = resp.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accent
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Personalized profile ready for ${done.deviceName}.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceHigh,
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val avgL = done.leftBandsDb.average()
                            val avgR = done.rightBandsDb.average()
                            Text(
                                text = "Left Avg Compensation: +%.1f dB".format(avgL),
                                style = MaterialTheme.typography.labelMedium,
                                color = AuroraCyan
                            )
                            Text(
                                text = "Right Avg Compensation: +%.1f dB".format(avgR),
                                style = MaterialTheme.typography.labelMedium,
                                color = PeriwinkleGlow
                            )
                            Text(
                                text = when {
                                    done.balanceOffset > 0.03f -> "Balance shifted +${(done.balanceOffset * 100).toInt()}% Right"
                                    done.balanceOffset < -0.03f -> "Balance shifted +${(-done.balanceOffset * 100).toInt()}% Left"
                                    else -> "Stereo Balance: Centered"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = ChampagneGold
                            )
                        }
                    }
                    Text(
                        text = "Applies gentle per-ear compensation inside DynamicsProcessing / EQ with anti-clipping headroom.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            completedProfile?.let { done ->
                Button(
                    onClick = {
                        onSaveProfile(done)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan),
                    modifier = Modifier.testTag("save_hearing_profile_button")
                ) {
                    Text("Save & Enable")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
