package com.syncaudio.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.syncaudio.app.core.DEFAULT_CONTROL_PORT
import com.syncaudio.app.receiver.DiscoveredMaster
import com.syncaudio.app.receiver.ReceiverClientStatus
import com.syncaudio.app.receiver.ReceiverRunState
import com.syncaudio.app.ui.components.LimitationBanner
import com.syncaudio.app.ui.components.MetricTile
import com.syncaudio.app.ui.components.StatusPill
import com.syncaudio.app.ui.components.StudioCard
import com.syncaudio.app.ui.components.StudioSectionHeader
import com.syncaudio.app.ui.theme.ElectricCyan
import com.syncaudio.app.ui.theme.OnCyan
import com.syncaudio.app.ui.theme.SignalAmber
import com.syncaudio.app.ui.theme.SignalCoral
import com.syncaudio.app.ui.theme.SignalEmerald
import com.syncaudio.app.ui.theme.StudioBorder
import com.syncaudio.app.ui.theme.StudioObsidian

@Composable
fun ReceiverModeScreen(
    status: ReceiverClientStatus,
    discoveredMasters: List<DiscoveredMaster>,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onConnect: (host: String, port: Int, pin: String) -> Unit,
    onConnectQr: (String) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    var hostInput by remember { mutableStateOf("") }
    var portInput by remember { mutableStateOf(DEFAULT_CONTROL_PORT.toString()) }
    var pinInput by remember { mutableStateOf("") }
    var qrInput by remember { mutableStateOf("") }

    val isConnected = status.state == ReceiverRunState.CONNECTED
    val isDiscovering = status.state == ReceiverRunState.DISCOVERING

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("Receiver Mode", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "WIFI LAN AUDIO RECEIVER (NOT DIRECT BLUETOOTH EARBUD)",
                    style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan)
                )
            }
        }

        // Connection Status Hero Card
        item {
            StudioCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = when (status.state) {
                    ReceiverRunState.CONNECTED -> SignalEmerald.copy(alpha = 0.55f)
                    ReceiverRunState.ERROR -> SignalCoral.copy(alpha = 0.55f)
                    else -> StudioBorder
                }
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusPill(
                        text = status.state.name,
                        accentColor = when (status.state) {
                            ReceiverRunState.CONNECTED -> SignalEmerald
                            ReceiverRunState.ERROR -> SignalCoral
                            ReceiverRunState.RECONNECTING, ReceiverRunState.CONNECTING, ReceiverRunState.DISCOVERING -> SignalAmber
                            ReceiverRunState.IDLE -> ElectricCyan
                        },
                        pulsing = isConnected || isDiscovering
                    )
                    Text(
                        text = status.connectedMasterName ?: "Not connected to a Master",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = status.statusMessage,
                        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                    status.lastError?.let { err ->
                        LimitationBanner(text = err, isWarning = true)
                    }

                    if (isConnected || status.state == ReceiverRunState.RECONNECTING || status.state == ReceiverRunState.CONNECTING) {
                        Button(
                            onClick = onDisconnect,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("receiver_disconnect_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalCoral.copy(alpha = 0.2f),
                                contentColor = SignalCoral
                            )
                        ) {
                            Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Disconnect Receiver")
                        }
                    }
                }
            }
        }

        // Measured Receiver Telemetry
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "RTT Latency",
                    value = status.rttMs?.let { "%.1f".format(it) } ?: "—",
                    unit = "ms",
                    accentColor = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Clock Offset",
                    value = status.clockOffsetMs?.let { "%.1f".format(it) } ?: "—",
                    unit = "ms",
                    accentColor = SignalEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Jitter",
                    value = status.jitterMs?.let { "%.1f".format(it) } ?: "—",
                    unit = "ms",
                    accentColor = SignalAmber,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Buffer Fill",
                    value = status.bufferFillMs?.let { "%.0f".format(it) } ?: "—",
                    unit = "/${status.targetBufferMs}ms",
                    accentColor = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // NSD Discovery
        item {
            StudioSectionHeader(title = "Discover Master on Local Wi-Fi")
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = if (isDiscovering) onStopDiscovery else onStartDiscovery,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("receiver_discover_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = OnCyan)
            ) {
                Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isDiscovering) "Stop Discovery" else "Scan LAN for Masters (NSD)")
            }
        }

        items(discoveredMasters, key = { "${it.host}:${it.port}" }) { master ->
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(14.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Wifi, contentDescription = null, tint = SignalEmerald)
                        Column {
                            Text(master.serviceName, style = MaterialTheme.typography.titleMedium)
                            Text("${master.host}:${master.port}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            hostInput = master.host
                            portInput = master.port.toString()
                        },
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Select")
                    }
                }
            }
        }

        // Direct IP + PIN Connect
        item {
            StudioSectionHeader(title = "Connect by IP & PIN")
            Spacer(Modifier.height(8.dp))
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = hostInput,
                            onValueChange = { hostInput = it },
                            label = { Text("Master IP") },
                            singleLine = true,
                            modifier = Modifier.weight(1.7f).testTag("receiver_host_input")
                        )
                        OutlinedTextField(
                            value = portInput,
                            onValueChange = { portInput = it.filter(Char::isDigit) },
                            label = { Text("Port") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter(Char::isDigit).take(8) },
                        label = { Text("Pairing PIN (from Master Broadcast Settings)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth().testTag("receiver_pin_input")
                    )
                    Button(
                        onClick = {
                            onConnect(hostInput, portInput.toIntOrNull() ?: DEFAULT_CONTROL_PORT, pinInput)
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("receiver_connect_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SignalEmerald, contentColor = OnCyan)
                    ) {
                        Text("Connect & Synchronize")
                    }
                }
            }
        }

        // QR URI Paste Connect
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = ElectricCyan)
                        Text("Pair via QR URI Link", style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedTextField(
                        value = qrInput,
                        onValueChange = { qrInput = it },
                        label = { Text("syncaudio://pair?host=...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("receiver_qr_input")
                    )
                    OutlinedButton(
                        onClick = { onConnectQr(qrInput) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, StudioBorder)
                    ) {
                        Text("Parse & Connect")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
