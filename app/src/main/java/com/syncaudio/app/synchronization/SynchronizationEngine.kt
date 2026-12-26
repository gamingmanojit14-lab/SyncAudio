package com.syncaudio.app.synchronization

import com.syncaudio.app.core.BackendType
import com.syncaudio.app.core.ReceiverDevice
import com.syncaudio.app.core.SyncSnapshot
import com.syncaudio.app.core.SyncTelemetryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Aggregates real measured synchronization metrics across connected receivers.
 * Never fabricates synchronization percentages or fake latency numbers.
 */
class SynchronizationEngine(
    private val maxHistoryPoints: Int = 60
) {
    private val _snapshot = MutableStateFlow(SyncSnapshot())
    val snapshot: StateFlow<SyncSnapshot> = _snapshot.asStateFlow()

    private val history = ArrayDeque<SyncTelemetryPoint>()

    @Synchronized
    fun updateFromReceivers(
        activeBackend: BackendType,
        connectedDevices: List<ReceiverDevice>,
        targetBufferMs: Int,
        isTransmitting: Boolean
    ) {
        val withMetrics = connectedDevices.filter {
            it.rttMs != null || it.jitterMs != null || it.clockOffsetMs != null
        }

        if (withMetrics.isEmpty()) {
            val statusNote = when {
                connectedDevices.isEmpty() ->
                    "No receivers connected. Connect a Wi-Fi receiver phone or compatible Bluetooth device to monitor."
                activeBackend == BackendType.BLUETOOTH_CLASSIC ->
                    "Classic A2DP does not expose per-earbud clock offset or jitter telemetry to Android apps."
                activeBackend == BackendType.AURACAST ->
                    "Auracast timing is controlled in Bluetooth controller firmware; app-level RTT telemetry is unavailable."
                else ->
                    "Waiting for initial NTP-style clock exchange from connected receiver(s)."
            }
            _snapshot.value = SyncSnapshot(
                isMonitoring = isTransmitting,
                activeBackend = activeBackend,
                activeReceiverCount = connectedDevices.size,
                targetBufferMs = targetBufferMs,
                qualityLabel = if (connectedDevices.isEmpty()) "Idle" else "Hardware-managed timing",
                history = history.toList(),
                statusNote = statusNote
            )
            return
        }

        val avgRtt = withMetrics.mapNotNull { it.rttMs }.takeIf { it.isNotEmpty() }?.average()
        val avgJitter = withMetrics.mapNotNull { it.jitterMs }.takeIf { it.isNotEmpty() }?.average()
        val avgOffset = withMetrics.mapNotNull { it.clockOffsetMs }.takeIf { it.isNotEmpty() }?.average()
        val avgLoss = withMetrics.mapNotNull { it.packetLossPercent }.takeIf { it.isNotEmpty() }?.average()
        val avgBuffer = withMetrics.mapNotNull { it.bufferFillMs }.takeIf { it.isNotEmpty() }?.average()
        val estLatency = if (avgRtt != null) {
            (avgRtt / 2.0) + (avgBuffer ?: targetBufferMs.toDouble())
        } else {
            null
        }

        val point = SyncTelemetryPoint(
            timestampMs = System.currentTimeMillis(),
            rttMs = (avgRtt ?: 0.0).toFloat(),
            offsetMs = (avgOffset ?: 0.0).toFloat(),
            jitterMs = (avgJitter ?: 0.0).toFloat(),
            packetLossPercent = (avgLoss ?: 0.0).toFloat()
        )
        if (history.size >= maxHistoryPoints) {
            history.removeFirst()
        }
        history.addLast(point)

        val qualityLabel = when {
            (avgLoss ?: 0.0) > 5.0 || (avgJitter ?: 0.0) > 30.0 -> "Degraded — High jitter/loss"
            (avgLoss ?: 0.0) > 1.0 || (avgJitter ?: 0.0) > 12.0 -> "Fair — Adaptive buffer compensating"
            (avgRtt ?: 999.0) <= 25.0 -> "Tight Lock (LAN)"
            else -> "Synced — Monitoring"
        }

        _snapshot.value = SyncSnapshot(
            isMonitoring = true,
            activeBackend = activeBackend,
            activeReceiverCount = connectedDevices.size,
            averageRttMs = avgRtt,
            averageJitterMs = avgJitter,
            averageOffsetMs = avgOffset,
            packetLossPercent = avgLoss,
            targetBufferMs = targetBufferMs,
            currentBufferMs = avgBuffer,
            estimatedEndToEndLatencyMs = estLatency,
            qualityLabel = qualityLabel,
            history = history.toList(),
            statusNote = "Measured from live NTP-style 4-timestamp exchanges & RTP packet headers."
        )
    }

    @Synchronized
    fun clearHistory() {
        history.clear()
        _snapshot.value = _snapshot.value.copy(history = emptyList())
    }
}
