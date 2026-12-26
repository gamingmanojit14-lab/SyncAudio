package com.syncaudio.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syncaudio.app.core.BackendType
import com.syncaudio.app.core.CapabilityReport
import com.syncaudio.app.core.PairingInfo
import com.syncaudio.app.ui.components.LimitationBanner
import com.syncaudio.app.ui.components.StatusPill
import com.syncaudio.app.ui.components.StudioCard
import com.syncaudio.app.ui.components.StudioSectionHeader
import com.syncaudio.app.ui.theme.ElectricCyan
import com.syncaudio.app.ui.theme.MonoFontFamily
import com.syncaudio.app.ui.theme.OnCyan
import com.syncaudio.app.ui.theme.SignalAmber
import com.syncaudio.app.ui.theme.SignalCoral
import com.syncaudio.app.ui.theme.SignalEmerald
import com.syncaudio.app.ui.theme.StudioBorder
import com.syncaudio.app.ui.theme.StudioObsidian
import com.syncaudio.app.ui.util.QrCodeGenerator

@Composable
fun BroadcastSettingsScreen(
    capabilities: CapabilityReport,
    preferredBackend: BackendType,
    pairingInfo: PairingInfo,
    targetBufferMs: Int,
    onBack: () -> Unit,
    onSelectBackend: (BackendType) -> Unit,
    onStartServer: () -> Unit,
    onStopServer: () -> Unit,
    onRegeneratePin: () -> Unit,
    onBufferChange: (Int) -> Unit,
    onOpenAudioSharingSettings: () -> Unit,
    onPostMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val qrUri = remember(pairingInfo) { pairingInfo.toQrUri() }
    val qrBitmap = remember(qrUri) { QrCodeGenerator.generateBitmap(qrUri, 384) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("broadcast_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text("Broadcast Settings", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "TRANSMISSION BACKENDS & PAIRING",
                        style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan)
                    )
                }
            }
        }

        // Backend Selector
        item {
            StudioSectionHeader(title = "Transmission Backend")
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BackendType.entries.forEach { backend ->
                    val selected = preferredBackend == backend
                    StudioCard(
                        modifier = Modifier.fillMaxWidth().clickable { onSelectBackend(backend) },
                        borderColor = if (selected) ElectricCyan.copy(alpha = 0.6f) else StudioBorder
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RadioButton(selected = selected, onClick = { onSelectBackend(backend) })
                            Column(modifier = Modifier.weight(1f)) {
                                Text(backend.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = when (backend) {
                                        BackendType.AUTO -> "Selects the highest-capability real backend (${capabilities.recommendedBackend.label})."
                                        BackendType.WIFI_NETWORK -> "Up to 10 Android phones running SyncAudio Receiver over local Wi-Fi."
                                        BackendType.AURACAST -> "LE Audio Broadcast (hardware + Android 13+ + System Audio Sharing)."
                                        BackendType.BLUETOOTH_CLASSIC -> "Standard single-stream A2DP OS routing."
                                    },
                                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Wi-Fi Pairing QR Code + PIN Card
        item {
            StudioSectionHeader(title = "Wi-Fi Receiver Pairing (QR / PIN)")
            Spacer(Modifier.height(8.dp))
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatusPill(
                        text = if (pairingInfo.isServerRunning) "SERVER LISTENING" else "SERVER STANDBY",
                        accentColor = if (pairingInfo.isServerRunning) SignalEmerald else SignalAmber,
                        pulsing = pairingInfo.isServerRunning
                    )

                    qrBitmap?.let { bmp ->
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.onBackground) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Wi-Fi Receiver QR pairing code",
                                modifier = Modifier.size(180.dp).padding(10.dp)
                            )
                        }
                    }

                    Text(
                        text = "PIN: ${pairingInfo.pin}",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = MonoFontFamily,
                            color = ElectricCyan,
                            letterSpacing = 4.sp
                        )
                    )
                    Text(
                        text = "Host ${pairingInfo.hostIp}:${pairingInfo.controlPort} (UDP Audio :${pairingInfo.audioPort})",
                        style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = if (pairingInfo.isServerRunning) onStopServer else onStartServer,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("broadcast_server_toggle"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (pairingInfo.isServerRunning) SignalCoral.copy(alpha = 0.2f) else ElectricCyan,
                                contentColor = if (pairingInfo.isServerRunning) SignalCoral else OnCyan
                            )
                        ) {
                            Icon(Icons.Rounded.CellTower, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (pairingInfo.isServerRunning) "Stop Server" else "Start Server")
                        }
                        IconButton(onClick = onRegeneratePin) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Regenerate PIN", tint = ElectricCyan)
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(qrUri))
                                onPostMessage("Copied pairing URI to clipboard")
                            }
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy pairing link")
                        }
                    }
                }
            }
        }

        // Jitter Buffer Depth Setting
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Base Jitter Buffer", style = MaterialTheme.typography.titleMedium)
                        Text("$targetBufferMs ms", style = MaterialTheme.typography.labelMedium.copy(color = ElectricCyan))
                    }
                    Slider(
                        value = targetBufferMs.toFloat(),
                        onValueChange = { onBufferChange(it.toInt()) },
                        valueRange = 35f..250f,
                        colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                    )
                    Text(
                        text = "Higher values improve dropout resilience over busy Wi-Fi routers at the cost of extra playback latency.",
                        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                }
            }
        }

        // Auracast Hardware Capability Inspector
        item {
            StudioSectionHeader(title = "Hardware Capability Diagnostics")
            Spacer(Modifier.height(8.dp))
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CapabilityRow("Android OS", "API ${capabilities.androidApiLevel} (${capabilities.androidVersionName})", true)
                    CapabilityRow("Bluetooth Radio", if (capabilities.hasBluetoothHardware) "Present" else "Absent", capabilities.hasBluetoothHardware)
                    CapabilityRow("BLE Audio Support", if (capabilities.isLeAudioSupported) "Supported" else "Unsupported", capabilities.isLeAudioSupported)
                    CapabilityRow("Auracast Broadcast TX", if (capabilities.isLeAudioBroadcastSourceSupported) "Supported" else "Unsupported", capabilities.isLeAudioBroadcastSourceSupported)
                    CapabilityRow("Auracast Assistant", if (capabilities.isLeAudioBroadcastAssistantSupported) "Supported" else "Unsupported", capabilities.isLeAudioBroadcastAssistantSupported)
                    CapabilityRow("Wi-Fi LAN Transport", if (capabilities.isWifiAvailable) "Available" else "Disconnected", capabilities.isWifiAvailable)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onOpenAudioSharingSettings,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_audio_sharing_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp), tint = ElectricCyan)
                        Spacer(Modifier.width(8.dp))
                        Text("Open System Audio Sharing / BT Settings", color = ElectricCyan)
                    }
                }
            }
        }

        item {
            LimitationBanner(
                text = capabilities.limitationSummary.joinToString("\n• ", prefix = "• "),
                isWarning = true
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CapabilityRow(label: String, value: String, positive: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(
                imageVector = if (positive) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (positive) SignalEmerald else SignalAmber,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = if (positive) SignalEmerald else SignalAmber,
                    fontWeight = FontWeight.Medium
                )
            )
        }
    }
}
