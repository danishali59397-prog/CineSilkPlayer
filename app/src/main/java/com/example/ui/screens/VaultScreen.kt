package com.example.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import coil.compose.AsyncImage
import com.example.R
import com.example.data.db.VaultItemEntity
import com.example.ui.components.GlassCard
import com.example.ui.components.formatFileSize
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.OnAuroraCyan
import com.example.ui.theme.SilkError
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh

@Composable
fun VaultScreen(
    isUnlocked: Boolean,
    hasPinConfigured: Boolean,
    flagSecureEnabled: Boolean,
    items: List<VaultItemEntity>,
    onUnlockSuccess: () -> Unit,
    onVerifyPin: (String) -> Boolean,
    onSetPin: (String) -> Unit,
    onLockVault: () -> Unit,
    onToggleFlagSecure: (Boolean) -> Unit,
    onImportToVault: () -> Unit,
    onPlayItem: (VaultItemEntity) -> Unit,
    onRestoreItem: (VaultItemEntity) -> Unit,
    onDeleteItem: (VaultItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity

    // Apply FLAG_SECURE ONLY while inside unlocked Private Vault if user explicitly enables it.
    // On all normal screens FLAG_SECURE stays OFF so screenshots always work.
    DisposableEffect(isUnlocked, flagSecureEnabled, activity) {
        if (isUnlocked && flagSecureEnabled && activity != null) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    val previewShield = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_vault_shield)
    } else null

    if (!isUnlocked) {
        var pinInput by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf<String?>(null) }

        val canUseBiometric = remember(context) {
            BiometricManager.from(context)
                .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }

        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AsyncImage(
                model = R.drawable.img_vault_shield,
                contentDescription = stringResource(R.string.cd_vault_illustration),
                placeholder = previewShield,
                error = previewShield,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(24.dp))
            )
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.vault_title),
                style = MaterialTheme.typography.headlineLarge
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (hasPinConfigured) "Enter your Vault PIN or use Biometrics to view hidden files." else "Create a 4+ digit PIN to protect your .nomedia hidden vault.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(18.dp))
            OutlinedTextField(
                value = pinInput,
                onValueChange = {
                    if (it.length <= 8 && it.all { ch -> ch.isDigit() }) {
                        pinInput = it
                        pinError = null
                    }
                },
                label = { Text(if (hasPinConfigured) "Enter PIN" else "Create PIN (4–8 digits)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                isError = pinError != null,
                supportingText = pinError?.let { msg -> { Text(msg) } },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_pin_input")
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (hasPinConfigured) {
                            if (!onVerifyPin(pinInput)) {
                                pinError = "Incorrect PIN"
                            } else {
                                pinInput = ""
                            }
                        } else {
                            if (pinInput.length < 4) {
                                pinError = "PIN must be at least 4 digits"
                            } else {
                                onSetPin(pinInput)
                                pinInput = ""
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vault_unlock_button")
                ) {
                    Icon(if (hasPinConfigured) Icons.Rounded.LockOpen else Icons.Rounded.Lock, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (hasPinConfigured) "Unlock" else "Set PIN & Enter")
                }

                if (canUseBiometric && hasPinConfigured && context is FragmentActivity) {
                    FilledTonalButton(
                        onClick = {
                            val executor = ContextCompat.getMainExecutor(context)
                            val prompt = BiometricPrompt(
                                context,
                                executor,
                                object : BiometricPrompt.AuthenticationCallback() {
                                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                        onUnlockSuccess()
                                    }
                                }
                            )
                            val info = BiometricPrompt.PromptInfo.Builder()
                                .setTitle("Unlock CineSilk Vault")
                                .setSubtitle("Verify your identity to access hidden media")
                                .setAllowedAuthenticators(
                                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                                )
                                .build()
                            prompt.authenticate(info)
                        },
                        modifier = Modifier.testTag("vault_biometric_button")
                    ) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = "Biometric unlock")
                    }
                }
            }
        }
        return
    }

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
                    Text(stringResource(R.string.vault_title), style = MaterialTheme.typography.headlineLarge)
                    Text(
                        "${items.size} hidden files • .nomedia active",
                        style = MaterialTheme.typography.bodySmall,
                        color = AuroraCyan
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = onImportToVault,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("vault_import_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import")
                    }
                    IconButton(
                        onClick = onLockVault,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(SurfaceHigh)
                            .testTag("vault_lock_button")
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Lock vault", tint = ChampagneGold)
                    }
                }
            }
        }

        // Optional Screenshot Block inside Vault ONLY
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = ChampagneGold)
                        Column {
                            Text("Block Screenshots in Vault", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Optional FLAG_SECURE protection only inside this unlocked screen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = flagSecureEnabled,
                        onCheckedChange = onToggleFlagSecure,
                        colors = SwitchDefaults.colors(checkedTrackColor = AuroraCyan, checkedThumbColor = OnAuroraCyan),
                        modifier = Modifier.testTag("vault_flag_secure_switch")
                    )
                }
            }
        }

        if (items.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = AuroraCyan, modifier = Modifier.size(40.dp))
                        Text(stringResource(R.string.vault_empty), style = MaterialTheme.typography.titleLarge)
                        Text(
                            stringResource(R.string.vault_empty_tip),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onImportToVault,
                            colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan)
                        ) {
                            Text("Import Media")
                        }
                    }
                }
            }
        } else {
            items(items, key = { it.id }) { item ->
                Surface(
                    onClick = { onPlayItem(item) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceElevated,
                    border = BorderStroke(1.dp, GlassBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (item.isVideo) Icons.Rounded.Movie else Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = AuroraCyan
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${if (item.isVideo) "Video" else "Audio"} • ${formatFileSize(item.sizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onPlayItem(item) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = AuroraCyan)
                        }
                        IconButton(onClick = { onRestoreItem(item) }) {
                            Icon(Icons.Rounded.Restore, contentDescription = "Restore to library")
                        }
                        IconButton(onClick = { onDeleteItem(item) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete permanently", tint = SilkError)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(100.dp)) }
    }
}
