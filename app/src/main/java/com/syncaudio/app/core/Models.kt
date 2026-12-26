package com.syncaudio.app.core

import android.net.Uri

const val MAX_RECEIVER_SLOTS = 10
const val DEFAULT_SAMPLE_RATE = 48_000
const val DEFAULT_CHANNELS = 2
const val NSD_SERVICE_TYPE = "_syncaudio._tcp."
const val DEFAULT_CONTROL_PORT = 48720
const val DEFAULT_AUDIO_PORT = 48721

enum class BackendType(val label: String, val shortLabel: String) {
    AUTO("Auto Detect", "AUTO"),
    AURACAST("LE Audio / Auracast", "AURACAST"),
    BLUETOOTH_CLASSIC("Bluetooth Classic A2DP", "A2DP"),
    WIFI_NETWORK("Wi-Fi Local Sync", "WI-FI")
}

enum class AudioSourceType(
    val title: String,
    val subtitle: String,
    val isUniversal: Boolean
) {
    BUILT_IN_PLAYER(
        title = "Built-in SyncAudio Player",
        subtitle = "Local audio files & calibration tone via Media3 ExoPlayer",
        isUniversal = true
    ),
    APP_PLAYBACK_CAPTURE(
        title = "Eligible Third-Party App Audio",
        subtitle = "Requires MediaProjection consent; only apps allowing capture",
        isUniversal = false
    ),
    UNSUPPORTED_SYSTEM_AUDIO(
        title = "DRM / Protected System Audio",
        subtitle = "Blocked by Android policy and app capture restrictions",
        isUniversal = false
    )
}

enum class ReceiverConnectionState {
    DISCONNECTED,
    DISCOVERED,
    CONNECTING,
    CONNECTED,
    STREAMING,
    UNSUPPORTED,
    ERROR
}

data class ReceiverDevice(
    val id: String,
    val originalName: String,
    val customAlias: String? = null,
    val addressOrHost: String? = null,
    val backend: BackendType,
    val connectionState: ReceiverConnectionState,
    val slotNumber: Int? = null,
    val batteryPercent: Int? = null,
    val rssiDbm: Int? = null,
    val supportsVolumeControl: Boolean = false,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val isPairedOrRemembered: Boolean = false,
    val compatibilityNote: String? = null,
    val rttMs: Double? = null,
    val clockOffsetMs: Double? = null,
    val jitterMs: Double? = null,
    val packetLossPercent: Double? = null,
    val bufferFillMs: Double? = null,
    val lastSeenMs: Long = System.currentTimeMillis()
) {
    val displayName: String
        get() = customAlias?.takeIf { it.isNotBlank() } ?: originalName
}

data class TransmissionStatus(
    val activeBackend: BackendType = BackendType.WIFI_NETWORK,
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val connectedCount: Int = 0,
    val supportedDetectedCount: Int = 0,
    val activeRouteLabel: String = "No external receiver connected",
    val signalRmsDbfs: Float = -96f,
    val statusDetail: String = "Ready",
    val limitationNotice: String? = null
)

data class CapabilityReport(
    val androidApiLevel: Int,
    val androidVersionName: String,
    val hasBluetoothHardware: Boolean,
    val isBluetoothEnabled: Boolean,
    val isLeSupported: Boolean,
    val isLeAudioSupported: Boolean,
    val isLeAudioBroadcastSourceSupported: Boolean,
    val isLeAudioBroadcastAssistantSupported: Boolean,
    val isPublicAuracastControlAvailable: Boolean,
    val isA2dpHardwareAvailable: Boolean,
    val isAudioPlaybackCaptureSupported: Boolean,
    val isWifiAvailable: Boolean,
    val recommendedBackend: BackendType,
    val limitationSummary: List<String>
)

data class TrackItem(
    val id: String,
    val title: String,
    val artist: String,
    val uriString: String,
    val durationMs: Long = 0L,
    val isCalibrationTone: Boolean = false,
    val addedAtMs: Long = System.currentTimeMillis()
)

data class SyncTelemetryPoint(
    val timestampMs: Long,
    val rttMs: Float,
    val offsetMs: Float,
    val jitterMs: Float,
    val packetLossPercent: Float
)

data class SyncSnapshot(
    val isMonitoring: Boolean = false,
    val activeBackend: BackendType = BackendType.WIFI_NETWORK,
    val clockSourceLabel: String = "Monotonic ElapsedRealtimeNanos",
    val activeReceiverCount: Int = 0,
    val averageRttMs: Double? = null,
    val averageJitterMs: Double? = null,
    val averageOffsetMs: Double? = null,
    val packetLossPercent: Double? = null,
    val targetBufferMs: Int = 80,
    val currentBufferMs: Double? = null,
    val estimatedEndToEndLatencyMs: Double? = null,
    val qualityLabel: String = "Idle — No active synced receivers",
    val history: List<SyncTelemetryPoint> = emptyList(),
    val statusNote: String = "Connect a Wi-Fi receiver phone or LE Audio device to measure live telemetry."
)

data class PairingInfo(
    val masterName: String,
    val hostIp: String,
    val controlPort: Int,
    val audioPort: Int,
    val pin: String,
    val isServerRunning: Boolean
) {
    fun toQrUri(): String {
        val safeName = java.net.URLEncoder.encode(masterName, "UTF-8")
        return "syncaudio://pair?host=$hostIp&port=$controlPort&audioPort=$audioPort&pin=$pin&name=$safeName"
    }

    companion object {
        fun parseQrUri(raw: String): PairingInfo? {
            return runCatching {
                val uri = java.net.URI(raw.trim())
                if (uri.scheme != "syncaudio" || uri.host != "pair") return null
                val params = uri.rawQuery
                    ?.split("&")
                    ?.mapNotNull { entry ->
                        val idx = entry.indexOf('=')
                        if (idx <= 0) return@mapNotNull null
                        val key = java.net.URLDecoder.decode(entry.substring(0, idx), "UTF-8")
                        val value = java.net.URLDecoder.decode(entry.substring(idx + 1), "UTF-8")
                        key to value
                    }
                    ?.toMap() ?: return null
                val host = params["host"]?.takeIf { it.isNotBlank() } ?: return null
                val port = params["port"]?.toIntOrNull() ?: DEFAULT_CONTROL_PORT
                val audioPort = params["audioPort"]?.toIntOrNull() ?: DEFAULT_AUDIO_PORT
                val pin = params["pin"]?.takeIf { it.length in 4..8 } ?: return null
                val name = params["name"]?.takeIf { it.isNotBlank() } ?: "SyncAudio Master"
                PairingInfo(
                    masterName = name,
                    hostIp = host,
                    controlPort = port,
                    audioPort = audioPort,
                    pin = pin,
                    isServerRunning = true
                )
            }.getOrNull()
        }
    }
}

data class PermissionStatusItem(
    val permission: String,
    val title: String,
    val rationale: String,
    val isGranted: Boolean,
    val isRequiredForCurrentApi: Boolean,
    val featureGroup: String
)

data class HardwareChecklistItem(
    val id: String,
    val title: String,
    val requirement: String,
    val statusLabel: String,
    val isHardwareVerified: Boolean = false
)
