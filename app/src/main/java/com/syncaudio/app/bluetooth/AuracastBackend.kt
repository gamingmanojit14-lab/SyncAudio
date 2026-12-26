package com.syncaudio.app.bluetooth

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import com.syncaudio.app.core.AudioTransmissionEngine
import com.syncaudio.app.core.BackendType
import com.syncaudio.app.core.ReceiverConnectionState
import com.syncaudio.app.core.ReceiverDevice
import com.syncaudio.app.core.TransmissionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Auracast / Bluetooth LE Audio Broadcast backend.
 * Detects real hardware & Android version support using public APIs and safely launches
 * system Audio Sharing / Bluetooth settings where @SystemApi prevents direct app control.
 */
class AuracastBackend(
    private val context: Context,
    private val capabilityInspector: BluetoothCapabilityInspector
) : AudioTransmissionEngine {

    override val backendType: BackendType = BackendType.AURACAST

    private val audioManager = context.getSystemService(AudioManager::class.java)

    private val _status = MutableStateFlow(
        TransmissionStatus(
            activeBackend = BackendType.AURACAST,
            activeRouteLabel = "Inspecting Auracast support..."
        )
    )
    override val status: StateFlow<TransmissionStatus> = _status.asStateFlow()

    private val _connectedDevices = MutableStateFlow<List<ReceiverDevice>>(emptyList())
    override val connectedDevices: StateFlow<List<ReceiverDevice>> = _connectedDevices.asStateFlow()

    init {
        refreshState()
    }

    fun refreshState() {
        val caps = capabilityInspector.inspect()
        val hasActiveBroadcastRoute = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.any {
                it.type == AudioDeviceInfo.TYPE_BLE_BROADCAST
            } == true
        } else {
            false
        }

        val detail = when {
            !caps.hasBluetoothHardware -> "No Bluetooth radio present."
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ->
                "Requires Android 13 (API 33) or newer for LE Audio / Auracast."
            !caps.isLeAudioBroadcastSourceSupported ->
                "Hardware does not support LE Audio Broadcast Source (Auracast TX)."
            hasActiveBroadcastRoute ->
                "System Auracast Broadcast route is currently active."
            else ->
                "Hardware supports Auracast TX — start Audio Sharing in Android Bluetooth Settings."
        }

        val limitation = when {
            !caps.isLeAudioBroadcastSourceSupported ->
                "Your device reports Broadcast Source = UNSUPPORTED. Use Wi-Fi Local Sync for multi-device sharing."
            else ->
                "Android restricts programmatic BluetoothLeBroadcast start/stop to @SystemApi (BLUETOOTH_PRIVILEGED). SyncAudio monitors broadcast routing state and launches system Audio Sharing."
        }

        _status.value = TransmissionStatus(
            activeBackend = BackendType.AURACAST,
            isActive = hasActiveBroadcastRoute,
            connectedCount = if (hasActiveBroadcastRoute) 1 else 0,
            supportedDetectedCount = if (caps.isLeAudioBroadcastSourceSupported) 1 else 0,
            activeRouteLabel = if (hasActiveBroadcastRoute) "Auracast Broadcast Active" else "System Auracast Standby",
            statusDetail = detail,
            limitationNotice = limitation
        )

        _connectedDevices.value = if (hasActiveBroadcastRoute) {
            listOf(
                ReceiverDevice(
                    id = "system_auracast_broadcast",
                    originalName = "System Auracast Broadcast Stream",
                    backend = BackendType.AURACAST,
                    connectionState = ReceiverConnectionState.STREAMING,
                    supportsVolumeControl = false,
                    compatibilityNote = "Individual receiver count and volume are controlled directly on Auracast receivers (one-to-many broadcast)."
                )
            )
        } else {
            emptyList()
        }
    }

    /**
     * Safely opens Android Audio Sharing / LE Audio Broadcast Settings if present on the OEM ROM,
     * falling back to standard Bluetooth Settings.
     */
    fun openSystemAudioSharingSettings(): Boolean {
        val candidateIntents = listOf(
            Intent("android.settings.LE_AUDIO_BROADCAST_SETTINGS"),
            Intent("com.android.settings.action.AUDIO_SHARING"),
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        )
        for (intent in candidateIntents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) != null) {
                return runCatching {
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
            }
        }
        return false
    }

    override suspend fun startTransmission(sampleRate: Int, channels: Int) {
        refreshState()
    }

    override suspend fun stopTransmission() {
        refreshState()
    }

    override suspend fun pauseAll() {
        _status.value = _status.value.copy(isPaused = true)
    }

    override suspend fun resumeAll() {
        _status.value = _status.value.copy(isPaused = false)
    }

    override suspend fun setMasterVolume(volume: Float) {
        val manager = audioManager ?: return
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        runCatching { manager.setStreamVolume(AudioManager.STREAM_MUSIC, (volume.coerceIn(0f, 1f) * max).toInt(), 0) }
    }

    override suspend fun setReceiverVolume(deviceId: String, volume: Float): Boolean = false

    override suspend fun setReceiverMuted(deviceId: String, muted: Boolean): Boolean = false

    override suspend fun disconnectReceiver(deviceId: String) {
        refreshState()
    }

    override fun pushPcmFrame(
        pcmData: ByteArray,
        length: Int,
        sampleRate: Int,
        channels: Int,
        presentationTimeNs: Long
    ) {
        // Auracast encodes inside the Bluetooth controller stack when system Audio Sharing is active.
    }
}
