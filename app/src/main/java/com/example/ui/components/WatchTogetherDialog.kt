package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.player.QrCodeGenerator
import com.example.player.WatchTogetherState
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.OnAuroraCyan
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh

@Composable
fun WatchTogetherDialog(
    state: WatchTogetherState,
    onHostParty: () -> Unit,
    onJoinParty: (ip: String, port: Int, code: String) -> Unit,
    onLeaveParty: () -> Unit,
    onDismiss: () -> Unit
) {
    var joinIp by remember { mutableStateOf("") }
    var joinCode by remember { mutableStateOf("") }
    var joinMode by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        icon = { Icon(Icons.Rounded.Group, contentDescription = null, tint = AuroraCyan) },
        title = { Text("Watch Together (Local Wi-Fi)") },
        text = {
            if (state.active && state.isHost) {
                val matrix = remember(state.joinUrl) { QrCodeGenerator.encode(state.joinUrl) }
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.statusText,
                        style = MaterialTheme.typography.titleMedium,
                        color = AuroraCyan
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        modifier = Modifier.size(164.dp)
                    ) {
                        Canvas(modifier = Modifier.padding(10.dp)) {
                            val n = matrix.size
                            val cell = minOf(size.width, size.height) / n
                            for (r in 0 until n) {
                                for (c in 0 until n) {
                                    if (matrix[r][c]) {
                                        drawRect(
                                            color = Color.Black,
                                            topLeft = Offset(c * cell, r * cell),
                                            size = Size(cell + 0.5f, cell + 0.5f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceHigh,
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "${state.hostIp}:${state.port}",
                                style = MaterialTheme.typography.labelLarge,
                                color = ChampagneGold
                            )
                            Text(
                                text = "Room Code: ${state.roomCode}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = AuroraCyan
                            )
                        }
                    }
                    Text(
                        text = "Both devices stay synced on play, pause, seek & >400ms drift over local Wi-Fi or Hotspot.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (state.active) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(state.statusText, style = MaterialTheme.typography.titleMedium, color = AuroraCyan)
                    Text(
                        "Connected to ${state.hostIp}:${state.port} • Room ${state.roomCode}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (joinMode) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = joinIp,
                        onValueChange = { joinIp = it },
                        label = { Text("Host IP Address") },
                        placeholder = { Text("e.g. 192.168.1.24") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("watch_join_ip_input")
                    )
                    OutlinedTextField(
                        value = joinCode,
                        onValueChange = { if (it.length <= 4) joinCode = it.filter(Char::isDigit) },
                        label = { Text("4-Digit Room Code") },
                        placeholder = { Text("1234") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("watch_join_code_input")
                    )
                    TextButton(onClick = { joinMode = false }) { Text("← Back to Host / Join") }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Watch movies in perfect sync with friends on the same Wi-Fi or phone hotspot—zero internet or servers needed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onHostParty,
                        colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan),
                        modifier = Modifier.fillMaxWidth().testTag("watch_host_button")
                    ) {
                        Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Host Watch Party")
                    }
                    FilledTonalButton(
                        onClick = { joinMode = true },
                        modifier = Modifier.fillMaxWidth().testTag("watch_open_join_button")
                    ) {
                        Text("Join Watch Party")
                    }
                }
            }
        },
        confirmButton = {
            when {
                state.active -> Button(
                    onClick = {
                        onLeaveParty()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = OnAuroraCyan)
                ) { Text("Leave Party") }
                joinMode -> Button(
                    onClick = {
                        if (joinIp.isNotBlank() && joinCode.length == 4) {
                            onJoinParty(joinIp, WatchTogetherState.DEFAULT_PORT, joinCode)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan)
                ) { Text("Connect") }
                else -> Unit
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
