package com.syncaudio.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.syncaudio.app.core.HardwareChecklistItem
import com.syncaudio.app.core.PermissionStatusItem
import com.syncaudio.app.data.UserPreferences
import com.syncaudio.app.ui.components.LimitationBanner
import com.syncaudio.app.ui.components.StatusPill
import com.syncaudio.app.ui.components.StudioCard
import com.syncaudio.app.ui.components.StudioSectionHeader
import com.syncaudio.app.ui.components.SyncAudioLogoMark
import com.syncaudio.app.ui.theme.ElectricCyan
import com.syncaudio.app.ui.theme.OnCyan
import com.syncaudio.app.ui.theme.SignalAmber
import com.syncaudio.app.ui.theme.SignalEmerald
import com.syncaudio.app.ui.theme.StudioBorder
import com.syncaudio.app.ui.theme.StudioObsidian

@Composable
fun PermissionsScreen(
    permissions: List<PermissionStatusItem>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefresh()
    }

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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("permissions_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text("Permissions", style = MaterialTheme.typography.titleLarge)
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh permission state")
                }
            }
        }

        item {
            LimitationBanner(
                text = "SyncAudio requests least-privilege permissions scoped by Android version. Audio file picking uses Android SAF with zero storage permissions.",
                isWarning = false
            )
        }

        items(permissions, key = { it.permission }) { item ->
            StudioCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (item.isGranted) SignalEmerald.copy(alpha = 0.4f) else StudioBorder
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium)
                            Text(item.featureGroup, style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan))
                        }
                        StatusPill(
                            text = if (item.isGranted) "GRANTED" else "REQUIRED",
                            accentColor = if (item.isGranted) SignalEmerald else SignalAmber
                        )
                    }
                    Text(
                        text = item.rationale,
                        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                    if (!item.isGranted) {
                        Button(
                            onClick = { permissionLauncher.launch(arrayOf(item.permission)) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = OnCyan)
                        ) {
                            Text("Grant Permission")
                        }
                    }
                }
            }
        }

        item {
            val missing = permissions.filter { !it.isGranted }.map { it.permission }.toTypedArray()
            if (missing.isNotEmpty()) {
                Button(
                    onClick = { permissionLauncher.launch(missing) },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("permissions_grant_all_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SignalEmerald, contentColor = OnCyan)
                ) {
                    Text("Request All Pending Permissions")
                }
                Spacer(Modifier.height(8.dp))
            }
            OutlinedButton(
                onClick = onOpenAppSettings,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open Android App Settings")
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    onBack: () -> Unit,
    onBroadcastNameChange: (String) -> Unit,
    onDeviceNameChange: (String) -> Unit,
    onBufferChange: (Int) -> Unit,
    onSampleRateChange: (Int) -> Unit,
    onAutoReconnectChange: (Boolean) -> Unit,
    onAutoNsdChange: (Boolean) -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    var broadcastInput by remember(preferences.broadcastName) { mutableStateOf(preferences.broadcastName) }
    var deviceInput by remember(preferences.deviceDisplayName) { mutableStateOf(preferences.deviceDisplayName) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text("Settings", style = MaterialTheme.typography.titleLarge)
            }
        }

        item {
            StudioSectionHeader(title = "Identity")
            Spacer(Modifier.height(8.dp))
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = broadcastInput,
                        onValueChange = {
                            broadcastInput = it
                            onBroadcastNameChange(it)
                        },
                        label = { Text("Master Broadcast Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = deviceInput,
                        onValueChange = {
                            deviceInput = it
                            onDeviceNameChange(it)
                        },
                        label = { Text("Receiver Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            StudioSectionHeader(title = "Audio & Synchronization")
            Spacer(Modifier.height(8.dp))
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Adaptive Buffer Target", style = MaterialTheme.typography.titleMedium)
                        Text("${preferences.targetBufferMs} ms", style = MaterialTheme.typography.labelMedium.copy(color = ElectricCyan))
                    }
                    Slider(
                        value = preferences.targetBufferMs.toFloat(),
                        onValueChange = { onBufferChange(it.toInt()) },
                        valueRange = 35f..250f,
                        colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(44_100, 48_000).forEach { rate ->
                            val selected = preferences.sampleRate == rate
                            OutlinedButton(
                                onClick = { onSampleRateChange(rate) },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (selected) ElectricCyan else StudioBorder)
                            ) {
                                Text("${rate / 1000.0} kHz", color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }

        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Reconnect Receivers", style = MaterialTheme.typography.titleMedium)
                            Text("Automatically retry after temporary Wi-Fi drops", style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                        }
                        Switch(checked = preferences.autoReconnectReceivers, onCheckedChange = onAutoReconnectChange)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Advertise via NSD", style = MaterialTheme.typography.titleMedium)
                            Text("Publish _syncaudio._tcp. on local Wi-Fi network", style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                        }
                        Switch(checked = preferences.autoStartNsd, onCheckedChange = onAutoNsdChange)
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onClearLogs,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                Text("Clear Sync Telemetry History")
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun AboutScreen(
    checklist: List<HardwareChecklistItem>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val modules = listOf(
        "app" to "Application container, navigation shell & MainActivity",
        "core" to "Domain models, AudioTransmissionEngine contract & permissions",
        "bluetooth" to "Real A2DP/LE Audio inspection, discovery & Auracast diagnostics",
        "audio" to "Media3 ExoPlayer service, PCM tap, calibration tone & Playback Capture",
        "synchronization" to "Monotonic clock, NTP 4-timestamp estimator, RTP framing & jitter buffer",
        "network" to "Wi-Fi LAN server (NSD, PIN auth, UDP PCM streaming up to 10 slots)",
        "receiver" to "Second-phone Wi-Fi receiver engine & background AudioTrack service",
        "data" to "Room database (slots, aliases, tracks, logs) & DataStore preferences",
        "ui" to "12 dark Material 3 studio Compose screens & ZXing QR generator"
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("about_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text("About SyncAudio", style = MaterialTheme.typography.titleLarge)
            }
        }

        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SyncAudioLogoMark(modifier = Modifier.size(48.dp))
                    Column {
                        Text("SyncAudio", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})",
                            style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan)
                        )
                    }
                }
            }
        }

        item {
            LimitationBanner(
                text = "Hardware-dependent features are never marked as passed without testing on real physical Android devices and compatible wireless receivers.",
                isWarning = true
            )
        }

        item {
            StudioSectionHeader(title = "Real Hardware Testing Checklist")
        }

        items(checklist, key = { it.id }) { item ->
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (item.isHardwareVerified) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (item.isHardwareVerified) SignalEmerald else SignalAmber,
                        modifier = Modifier.size(20.dp).padding(top = 2.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium)
                        Text(item.requirement, style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                        Text(item.statusLabel, style = MaterialTheme.typography.labelSmall.copy(color = SignalAmber))
                    }
                }
            }
        }

        item {
            StudioSectionHeader(title = "Architecture Modules")
        }

        items(modules) { (name, desc) ->
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.labelMedium.copy(color = ElectricCyan),
                        modifier = Modifier.width(104.dp)
                    )
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
