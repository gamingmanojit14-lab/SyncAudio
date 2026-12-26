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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsBluetooth
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.syncaudio.app.core.BackendType
import com.syncaudio.app.core.MAX_RECEIVER_SLOTS
import com.syncaudio.app.core.ReceiverConnectionState
import com.syncaudio.app.core.ReceiverDevice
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
import com.syncaudio.app.ui.theme.StudioSurfaceHigh

@Composable
fun DeviceManagementScreen(
    receivers: List<ReceiverDevice>,
    onOpenScanner: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onRenameDevice: (String, String) -> Unit,
    onAssignSlot: (String, Int?) -> Unit,
    onVolumeChange: (ReceiverDevice, Float) -> Unit,
    onToggleMute: (ReceiverDevice) -> Unit,
    onDisconnect: (ReceiverDevice) -> Unit,
    onForget: (String) -> Unit,
    onProbeBattery: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var renameTarget by remember { mutableStateOf<ReceiverDevice?>(null) }
    var renameInput by remember { mutableStateOf("") }

    val connectedCount = receivers.count {
        it.connectionState == ReceiverConnectionState.CONNECTED ||
            it.connectionState == ReceiverConnectionState.STREAMING
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Device Management", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "$connectedCount connected • ${receivers.size}/$MAX_RECEIVER_SLOTS slots tracked",
                        style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan)
                    )
                }
                IconButton(
                    onClick = onOpenBluetoothSettings,
                    modifier = Modifier.testTag("devices_system_bt_button")
                ) {
                    Icon(Icons.Rounded.SettingsBluetooth, contentDescription = "System Bluetooth settings")
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onOpenScanner,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("devices_scan_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = OnCyan)
                ) {
                    Icon(Icons.Rounded.BluetoothSearching, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Scan Bluetooth")
                }
                OutlinedButton(
                    onClick = onOpenBluetoothSettings,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Text("System Pair")
                }
            }
        }

        item {
            LimitationBanner(
                text = "Per-receiver digital volume and mute are supported for Wi-Fi SyncAudio Receiver phones. Classic A2DP and Auracast receivers must adjust individual volume on the headset hardware."
            )
        }

        if (receivers.isEmpty()) {
            item {
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(24.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Bluetooth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(40.dp)
                        )
                        Text("No Receivers Tracked", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Scan for real Bluetooth audio devices or connect another Android phone running SyncAudio Receiver Mode over Wi-Fi.",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        } else {
            items(receivers, key = { it.id }) { device ->
                ManagedReceiverCard(
                    device = device,
                    onRenameClick = {
                        renameTarget = device
                        renameInput = device.displayName
                    },
                    onAssignSlot = { slot -> onAssignSlot(device.id, slot) },
                    onVolumeChange = { vol -> onVolumeChange(device, vol) },
                    onToggleMute = { onToggleMute(device) },
                    onDisconnect = { onDisconnect(device) },
                    onForget = { onForget(device.id) },
                    onProbeBattery = {
                        device.addressOrHost?.let(onProbeBattery)
                    }
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Receiver Locally") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("Custom label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("rename_receiver_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameDevice(target.id, renameInput)
                        renameTarget = null
                    }
                ) {
                    Text("Save", color = ElectricCyan)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ManagedReceiverCard(
    device: ReceiverDevice,
    onRenameClick: () -> Unit,
    onAssignSlot: (Int?) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onDisconnect: () -> Unit,
    onForget: () -> Unit,
    onProbeBattery: () -> Unit
) {
    var slotMenuExpanded by remember { mutableStateOf(false) }
    val isLive = device.connectionState == ReceiverConnectionState.CONNECTED ||
        device.connectionState == ReceiverConnectionState.STREAMING
    val stateColor = when (device.connectionState) {
        ReceiverConnectionState.STREAMING, ReceiverConnectionState.CONNECTED -> SignalEmerald
        ReceiverConnectionState.UNSUPPORTED, ReceiverConnectionState.ERROR -> SignalCoral
        else -> SignalAmber
    }

    StudioCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (isLive) SignalEmerald.copy(alpha = 0.45f) else StudioBorder
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (device.backend == BackendType.WIFI_NETWORK) Icons.Rounded.Wifi else Icons.Rounded.Bluetooth,
                        contentDescription = null,
                        tint = if (isLive) SignalEmerald else ElectricCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = device.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        device.addressOrHost?.let { addr ->
                            Text(
                                text = addr,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
                StatusPill(
                    text = device.connectionState.name,
                    accentColor = stateColor,
                    pulsing = isLive
                )
            }

            // Slot selector + backend + battery row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { slotMenuExpanded = true },
                    shape = RoundedCornerShape(10.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.height(48.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = device.slotNumber?.let { "Slot #$it" } ?: "Assign Slot",
                            style = MaterialTheme.typography.labelMedium.copy(color = ElectricCyan)
                        )
                    }
                    DropdownMenu(
                        expanded = slotMenuExpanded,
                        onDismissRequest = { slotMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("No slot") },
                            onClick = {
                                onAssignSlot(null)
                                slotMenuExpanded = false
                            }
                        )
                        (1..MAX_RECEIVER_SLOTS).forEach { slot ->
                            DropdownMenuItem(
                                text = { Text("Slot #$slot") },
                                onClick = {
                                    onAssignSlot(slot)
                                    slotMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                Text(
                    text = device.backend.shortLabel,
                    style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                )

                Spacer(Modifier.weight(1f))

                if (device.batteryPercent != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.BatteryStd, contentDescription = "Battery level", tint = SignalEmerald, modifier = Modifier.size(16.dp))
                        Text("${device.batteryPercent}%", style = MaterialTheme.typography.labelSmall)
                    }
                } else if (device.backend == BackendType.BLUETOOTH_CLASSIC && device.addressOrHost != null) {
                    TextButton(onClick = onProbeBattery) {
                        Text("Battery?", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                    }
                }
            }

            if (device.supportsVolumeControl) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = onToggleMute) {
                        Icon(
                            imageVector = if (device.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (device.isMuted) "Unmute receiver" else "Mute receiver",
                            tint = if (device.isMuted) SignalCoral else ElectricCyan
                        )
                    }
                    Slider(
                        value = if (device.isMuted) 0f else device.volume,
                        onValueChange = onVolumeChange,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = ElectricCyan,
                            activeTrackColor = ElectricCyan
                        )
                    )
                    Text(
                        text = if (device.isMuted) "MUTE" else "${(device.volume * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (device.isMuted) SignalCoral else ElectricCyan
                        ),
                        modifier = Modifier.width(38.dp)
                    )
                }
            } else {
                Text(
                    text = device.compatibilityNote ?: "Volume must be adjusted directly on this receiver hardware.",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }

            if (device.rttMs != null) {
                Text(
                    text = "RTT %.1f ms • Offset %.1f ms • Jitter %.1f ms • Loss %.1f%%".format(
                        device.rttMs,
                        device.clockOffsetMs ?: 0.0,
                        device.jitterMs ?: 0.0,
                        device.packetLossPercent ?: 0.0
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(color = SignalEmerald)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onRenameClick) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Rename device")
                }
                if (isLive) {
                    IconButton(onClick = onDisconnect) {
                        Icon(Icons.Rounded.LinkOff, contentDescription = "Disconnect device", tint = SignalAmber)
                    }
                }
                IconButton(onClick = onForget) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove remembered device", tint = SignalCoral)
                }
            }
        }
    }
}

@Composable
fun BluetoothScannerScreen(
    devices: List<ReceiverDevice>,
    isScanning: Boolean,
    scanError: String?,
    onBack: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onRememberDevice: (ReceiverDevice) -> Unit,
    onOpenSystemBluetooth: () -> Unit,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("scanner_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text("Bluetooth Scanner", style = MaterialTheme.typography.titleLarge)
                }
                if (isScanning) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = ElectricCyan)
                } else {
                    IconButton(onClick = onStartScan, modifier = Modifier.testTag("scanner_refresh_button")) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh scan", tint = ElectricCyan)
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = if (isScanning) onStopScan else onStartScan,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("scanner_toggle_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isScanning) SignalCoral.copy(alpha = 0.2f) else ElectricCyan,
                        contentColor = if (isScanning) SignalCoral else OnCyan
                    )
                ) {
                    Text(if (isScanning) "Stop Scan" else "Start Discovery")
                }
                OutlinedButton(
                    onClick = onOpenSystemBluetooth,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Text("OS Pairing")
                }
            }
        }

        scanError?.let { err ->
            item {
                LimitationBanner(text = err, isWarning = true)
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onOpenPermissions,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Review Bluetooth Permissions")
                }
            }
        }

        item {
            StudioSectionHeader(title = "Discovered & Paired Devices (${devices.size})")
        }

        if (devices.isEmpty()) {
            item {
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("No real Bluetooth devices reported yet.", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "SyncAudio only displays hardware devices returned by Android's BluetoothAdapter.",
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                        )
                    }
                }
            }
        } else {
            items(devices, key = { it.id }) { dev ->
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(14.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(dev.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            dev.addressOrHost?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill(
                                    text = dev.connectionState.name,
                                    accentColor = if (dev.connectionState == ReceiverConnectionState.UNSUPPORTED) SignalCoral else ElectricCyan
                                )
                                dev.rssiDbm?.let { rssi ->
                                    Text("$rssi dBm", style = MaterialTheme.typography.labelSmall.copy(color = SignalEmerald), modifier = Modifier.align(Alignment.CenterVertically))
                                }
                            }
                            dev.compatibilityNote?.let { note ->
                                Text(note, style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                            }
                        }
                        IconButton(
                            onClick = { onRememberDevice(dev) },
                            modifier = Modifier.testTag("scanner_add_${dev.id}")
                        ) {
                            Icon(Icons.Rounded.AddCircleOutline, contentDescription = "Save receiver to slot", tint = ElectricCyan)
                        }
                    }
                }
            }
        }
    }
}
