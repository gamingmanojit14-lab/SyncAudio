package com.syncaudio.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.syncaudio.app.core.BackendType
import com.syncaudio.app.core.CapabilityReport
import com.syncaudio.app.core.MAX_RECEIVER_SLOTS
import com.syncaudio.app.core.ReceiverConnectionState
import com.syncaudio.app.core.ReceiverDevice
import com.syncaudio.app.core.SyncSnapshot
import com.syncaudio.app.core.TransmissionStatus
import com.syncaudio.app.ui.PlayerUiState
import com.syncaudio.app.ui.components.ConnectedRingGauge
import com.syncaudio.app.ui.components.LimitationBanner
import com.syncaudio.app.ui.components.SignalLevelMeter
import com.syncaudio.app.ui.components.StatusPill
import com.syncaudio.app.ui.components.StudioCard
import com.syncaudio.app.ui.components.StudioSectionHeader
import com.syncaudio.app.ui.components.SyncAudioLogoMark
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
fun DashboardScreen(
    capabilities: CapabilityReport,
    transmission: TransmissionStatus,
    connectedCount: Int,
    managedReceivers: List<ReceiverDevice>,
    playerState: PlayerUiState,
    syncSnapshot: SyncSnapshot,
    masterVolume: Float,
    onTogglePlayPause: () -> Unit,
    onStopAll: () -> Unit,
    onStartBroadcast: () -> Unit,
    onStopBroadcast: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onNavigateScanner: () -> Unit,
    onNavigateDevices: () -> Unit,
    onNavigateBroadcast: () -> Unit,
    onNavigatePermissions: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateAbout: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header with Logo + quick Settings/About actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SyncAudioLogoMark(modifier = Modifier.size(34.dp))
                    Column {
                        Text(
                            text = "SyncAudio",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "MASTER CONTROLLER",
                            style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan)
                        )
                    }
                }
                Row {
                    IconButton(
                        onClick = onNavigateSettings,
                        modifier = Modifier.testTag("dashboard_settings_button")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                    IconButton(
                        onClick = onNavigateAbout,
                        modifier = Modifier.testTag("dashboard_about_button")
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = "About SyncAudio")
                    }
                }
            }
        }

        // Hero Connected Ring + Real Telemetry Overview
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, if (transmission.isActive) ElectricCyan.copy(alpha = 0.45f) else StudioBorder),
                color = Color.Transparent
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF132230), Color(0xFF0E141D))
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            ConnectedRingGauge(
                                connectedCount = connectedCount,
                                maxCount = MAX_RECEIVER_SLOTS,
                                isActive = transmission.isActive
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatusPill(
                                    text = if (transmission.isActive) "TRANSMISSION ACTIVE" else "STANDBY",
                                    accentColor = if (transmission.isActive) SignalEmerald else SignalAmber,
                                    pulsing = transmission.isActive
                                )
                                Text(
                                    text = transmission.activeRouteLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Sync: ${syncSnapshot.qualityLabel}",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Supported detected: ${transmission.supportedDetectedCount}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = ElectricCyan
                                    )
                                )
                            }
                        }

                        SignalLevelMeter(dbfs = transmission.signalRmsDbfs)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = if (transmission.isActive) onStopBroadcast else onStartBroadcast,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dashboard_broadcast_toggle"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (transmission.isActive) SignalCoral.copy(alpha = 0.2f) else ElectricCyan,
                                    contentColor = if (transmission.isActive) SignalCoral else OnCyan
                                )
                            ) {
                                Icon(
                                    imageVector = if (transmission.isActive) Icons.Rounded.Stop else Icons.Rounded.CellTower,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (transmission.isActive) "Stop Wi-Fi Sync" else "Start Wi-Fi Sync",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = onNavigateBroadcast,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("dashboard_broadcast_settings_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, StudioBorder)
                            ) {
                                Icon(Icons.Rounded.Tune, contentDescription = "Broadcast settings", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // System Status Badges Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickStatusCard(
                    label = "Bluetooth",
                    value = when {
                        !capabilities.hasBluetoothHardware -> "No Radio"
                        capabilities.isBluetoothEnabled -> "Enabled"
                        else -> "Disabled"
                    },
                    accent = if (capabilities.isBluetoothEnabled) SignalEmerald else SignalAmber,
                    icon = Icons.Rounded.Bluetooth,
                    modifier = Modifier.weight(1f)
                )
                QuickStatusCard(
                    label = "Auracast TX",
                    value = if (capabilities.isLeAudioBroadcastSourceSupported) "HW Ready" else "Unsupported",
                    accent = if (capabilities.isLeAudioBroadcastSourceSupported) ElectricCyan else SignalAmber,
                    icon = Icons.Rounded.Radar,
                    modifier = Modifier.weight(1f)
                )
                QuickStatusCard(
                    label = "Backend",
                    value = transmission.activeBackend.shortLabel,
                    accent = ElectricCyan,
                    icon = Icons.Rounded.GraphicEq,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Master Playback & Volume Controls
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "MASTER PLAYBACK",
                                style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = playerState.currentTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = playerState.currentArtist,
                                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalIconButton(
                                onClick = onTogglePlayPause,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = OnCyan
                                ),
                                modifier = Modifier.testTag("dashboard_play_pause_button")
                            ) {
                                Icon(
                                    imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playerState.isPlaying) "Pause master playback" else "Play master playback"
                                )
                            }
                            FilledTonalIconButton(
                                onClick = onStopAll,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = StudioSurfaceHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.testTag("dashboard_stop_all_button")
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = "Stop broadcast and playback")
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Master volume",
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Slider(
                            value = masterVolume,
                            onValueChange = onVolumeChange,
                            modifier = Modifier.weight(1f).testTag("dashboard_master_volume_slider"),
                            colors = SliderDefaults.colors(
                                thumbColor = ElectricCyan,
                                activeTrackColor = ElectricCyan,
                                inactiveTrackColor = StudioSurfaceHigh
                            )
                        )
                        Text(
                            text = "${(masterVolume * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = MonoFontFamily,
                                color = ElectricCyan
                            ),
                            modifier = Modifier.width(40.dp)
                        )
                    }
                }
            }
        }

        // Receiver Slots Strip (1..10)
        item {
            StudioSectionHeader(
                title = "Receiver Slots ($connectedCount/$MAX_RECEIVER_SLOTS Live)",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onNavigateScanner,
                            modifier = Modifier.testTag("dashboard_add_receiver_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Scan & add receiver", tint = ElectricCyan)
                        }
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items((1..MAX_RECEIVER_SLOTS).toList()) { slot ->
                    val occupant = managedReceivers.firstOrNull { it.slotNumber == slot }
                    val isLive = occupant?.connectionState == ReceiverConnectionState.CONNECTED ||
                        occupant?.connectionState == ReceiverConnectionState.STREAMING
                    Surface(
                        modifier = Modifier
                            .width(116.dp)
                            .clickable(onClick = onNavigateDevices),
                        shape = RoundedCornerShape(16.dp),
                        color = if (isLive) SignalEmerald.copy(alpha = 0.1f) else Color(0xFF11161F),
                        border = BorderStroke(
                            1.dp,
                            if (isLive) SignalEmerald.copy(alpha = 0.5f) else StudioBorder
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "CH ${slot.toString().padStart(2, '0')}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (isLive) SignalEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (isLive) SignalEmerald else Color(0xFF334155))
                                )
                            }
                            Text(
                                text = occupant?.displayName ?: "Empty Slot",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (occupant != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = when {
                                    isLive -> occupant?.backend?.shortLabel ?: "LIVE"
                                    occupant != null -> "OFFLINE"
                                    else -> "OPEN"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (isLive) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            )
                        }
                    }
                }
            }
        }

        // Quick Action Shortcuts
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onNavigateScanner,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("dashboard_scan_bt_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp), tint = ElectricCyan)
                    Spacer(Modifier.width(6.dp))
                    Text("Scan BT", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onNavigatePermissions,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("dashboard_permissions_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp), tint = SignalAmber)
                    Spacer(Modifier.width(6.dp))
                    Text("Permissions", maxLines = 1)
                }
            }
        }

        // Honest hardware limitation note
        item {
            LimitationBanner(
                text = transmission.limitationNotice
                    ?: "Standard Android phones cannot send independent A2DP streams to 10 Bluetooth earbuds. Use Auracast (where hardware/OS permits) or Wi-Fi Local Sync with SyncAudio Receiver phones.",
                isWarning = transmission.activeBackend != BackendType.WIFI_NETWORK
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun QuickStatusCard(
    label: String,
    value: String,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    StudioCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(color = accent),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
