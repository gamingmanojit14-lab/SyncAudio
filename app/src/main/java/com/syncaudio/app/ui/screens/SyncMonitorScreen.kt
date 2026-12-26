package com.syncaudio.app.ui.screens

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
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.syncaudio.app.core.ReceiverConnectionState
import com.syncaudio.app.core.ReceiverDevice
import com.syncaudio.app.core.SyncSnapshot
import com.syncaudio.app.data.SyncLogEntity
import com.syncaudio.app.ui.components.LimitationBanner
import com.syncaudio.app.ui.components.MetricTile
import com.syncaudio.app.ui.components.StatusPill
import com.syncaudio.app.ui.components.StudioCard
import com.syncaudio.app.ui.components.StudioSectionHeader
import com.syncaudio.app.ui.components.TelemetryGraphCanvas
import com.syncaudio.app.ui.theme.ElectricCyan
import com.syncaudio.app.ui.theme.OnCyan
import com.syncaudio.app.ui.theme.SignalAmber
import com.syncaudio.app.ui.theme.SignalCoral
import com.syncaudio.app.ui.theme.SignalEmerald
import com.syncaudio.app.ui.theme.StudioObsidian
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SynchronizationMonitorScreen(
    snapshot: SyncSnapshot,
    receivers: List<ReceiverDevice>,
    logs: List<SyncLogEntity>,
    onSaveSnapshot: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val liveReceivers = receivers.filter {
        it.connectionState == ReceiverConnectionState.CONNECTED ||
            it.connectionState == ReceiverConnectionState.STREAMING
    }
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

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
                Column(modifier = Modifier.weight(1f)) {
                    Text("Sync Monitor", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = snapshot.clockSourceLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan)
                    )
                }
                StatusPill(
                    text = if (snapshot.isMonitoring) "MONITORING" else "IDLE",
                    accentColor = if (snapshot.isMonitoring) SignalEmerald else SignalAmber,
                    pulsing = snapshot.isMonitoring
                )
            }
        }

        // Live Graph
        item {
            TelemetryGraphCanvas(history = snapshot.history)
        }

        // Quality + Key Metrics
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Avg RTT",
                    value = snapshot.averageRttMs?.let { "%.1f".format(it) } ?: "—",
                    unit = "ms",
                    accentColor = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Clock Offset",
                    value = snapshot.averageOffsetMs?.let { "%.1f".format(it) } ?: "—",
                    unit = "ms",
                    accentColor = SignalEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Jitter",
                    value = snapshot.averageJitterMs?.let { "%.1f".format(it) } ?: "—",
                    unit = "ms",
                    accentColor = SignalAmber,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Packet Loss",
                    value = snapshot.packetLossPercent?.let { "%.1f".format(it) } ?: "—",
                    unit = "%",
                    accentColor = if ((snapshot.packetLossPercent ?: 0.0) > 2.0) SignalCoral else SignalEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Est. E2E Latency",
                    value = snapshot.estimatedEndToEndLatencyMs?.let { "%.0f".format(it) } ?: "—",
                    unit = "ms",
                    accentColor = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Target Buffer",
                    value = "${snapshot.targetBufferMs}",
                    unit = "ms",
                    accentColor = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            LimitationBanner(text = snapshot.statusNote, isWarning = false)
        }

        item {
            Button(
                onClick = onSaveSnapshot,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sync_save_snapshot_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = OnCyan)
            ) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Record Telemetry Snapshot")
            }
        }

        if (liveReceivers.isNotEmpty()) {
            item {
                StudioSectionHeader(title = "Per-Receiver Measured Timing (${liveReceivers.size})")
            }
            items(liveReceivers, key = { it.id }) { rx ->
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(rx.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Backend: ${rx.backend.label} • Slot #${rx.slotNumber ?: "-"}",
                            style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan)
                        )
                        Text(
                            text = if (rx.rttMs != null) {
                                "RTT %.1f ms | Offset %.1f ms | Jitter %.1f ms | Loss %.1f%% | Buffer %.0f ms".format(
                                    rx.rttMs, rx.clockOffsetMs ?: 0.0, rx.jitterMs ?: 0.0,
                                    rx.packetLossPercent ?: 0.0, rx.bufferFillMs ?: 0.0
                                )
                            } else {
                                "Timing managed in hardware / OS audio stack (no app-level RTT telemetry)."
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                        )
                    }
                }
            }
        }

        item {
            StudioSectionHeader(
                title = "Saved Telemetry History (${logs.size})",
                trailing = {
                    if (logs.isNotEmpty()) {
                        IconButton(onClick = onClearLogs) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear history", tint = SignalCoral)
                        }
                    }
                }
            )
        }

        if (logs.isEmpty()) {
            item {
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No saved telemetry snapshots yet.",
                        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(logs, key = { it.id }) { log ->
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${log.backendName} • ${log.connectedCount} rx", style = MaterialTheme.typography.labelLarge)
                            Text(formatter.format(Date(log.timestampMs)), style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan))
                        }
                        Text(
                            text = "${log.note} | RTT: ${log.avgRttMs?.let { "%.1f ms".format(it) } ?: "—"} | Loss: ${log.packetLossPercent?.let { "%.1f%%".format(it) } ?: "—"}",
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
