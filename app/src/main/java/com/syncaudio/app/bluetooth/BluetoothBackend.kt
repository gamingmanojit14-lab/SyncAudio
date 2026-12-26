package com.syncaudio.app.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.syncaudio.app.core.AudioTransmissionEngine
import com.syncaudio.app.core.BackendType
import com.syncaudio.app.core.PermissionHelper
import com.syncaudio.app.core.ReceiverConnectionState
import com.syncaudio.app.core.ReceiverDevice
import com.syncaudio.app.core.TransmissionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Real Bluetooth Classic A2DP / LE Audio monitor & device scanner.
 * Strictly reads real Android Bluetooth state and never fabricates connections or battery values.
 */
class BluetoothBackend(
    private val context: Context,
    private val capabilityInspector: BluetoothCapabilityInspector
) : AudioTransmissionEngine {

    override val backendType: BackendType = BackendType.BLUETOOTH_CLASSIC

    private val btManager = context.getSystemService(BluetoothManager::class.java)
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val adapter: BluetoothAdapter? get() = btManager?.adapter

    private val _status = MutableStateFlow(
        TransmissionStatus(
            activeBackend = BackendType.BLUETOOTH_CLASSIC,
            activeRouteLabel = "Checking Bluetooth route...",
            limitationNotice = "Classic A2DP supports 1 active audio stream per phone (or vendor Dual Audio where built in). Use Wi-Fi Local Sync for up to 10 phones."
        )
    )
    override val status: StateFlow<TransmissionStatus> = _status.asStateFlow()

    private val _connectedDevices = MutableStateFlow<List<ReceiverDevice>>(emptyList())
    override val connectedDevices: StateFlow<List<ReceiverDevice>> = _connectedDevices.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<ReceiverDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<ReceiverDevice>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanError = MutableStateFlow<String?>(null)
    val scanError: StateFlow<String?> = _scanError.asStateFlow()

    private val batteryCache = mutableMapOf<String, Int>()
    private var a2dpProxy: BluetoothProfile? = null
    private var receiverRegistered = false

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile == BluetoothProfile.A2DP) {
                a2dpProxy = proxy
                refreshConnectedAndPaired()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.A2DP) {
                a2dpProxy = null
                refreshConnectedAndPaired()
            }
        }
    }

    private val discoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    if (!PermissionHelper.hasBluetoothConnectPermission(context)) return
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                        .takeIf { it != Short.MIN_VALUE }?.toInt()
                    device?.let { recordDiscoveredDevice(it, rssi) }
                }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    _isScanning.value = true
                    _scanError.value = null
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _isScanning.value = false
                }
                BluetoothDevice.ACTION_ACL_CONNECTED,
                BluetoothDevice.ACTION_ACL_DISCONNECTED,
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    refreshConnectedAndPaired()
                }
            }
        }
    }

    init {
        registerReceiver()
        bindA2dpProfileProxy()
        refreshConnectedAndPaired()
    }

    private fun registerReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        runCatching {
            ContextCompat.registerReceiver(context, discoveryReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
    }

    @SuppressLint("MissingPermission")
    private fun bindA2dpProfileProxy() {
        val currentAdapter = adapter ?: return
        if (!PermissionHelper.hasBluetoothConnectPermission(context)) return
        runCatching {
            currentAdapter.getProfileProxy(context, profileListener, BluetoothProfile.A2DP)
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshConnectedAndPaired() {
        val caps = capabilityInspector.inspect()
        val routeLabel = detectActiveAudioRoute()

        if (!caps.hasBluetoothHardware) {
            _connectedDevices.value = emptyList()
            _discoveredDevices.value = emptyList()
            _status.value = _status.value.copy(
                connectedCount = 0,
                supportedDetectedCount = 0,
                activeRouteLabel = routeLabel,
                statusDetail = "No Bluetooth radio on this device"
            )
            return
        }

        if (!PermissionHelper.hasBluetoothConnectPermission(context)) {
            _connectedDevices.value = emptyList()
            _status.value = _status.value.copy(
                connectedCount = 0,
                activeRouteLabel = routeLabel,
                statusDetail = "Grant BLUETOOTH_CONNECT permission to inspect devices"
            )
            return
        }

        if (!caps.isBluetoothEnabled) {
            _connectedDevices.value = emptyList()
            _status.value = _status.value.copy(
                connectedCount = 0,
                activeRouteLabel = routeLabel,
                statusDetail = "Bluetooth is turned off"
            )
            return
        }

        val currentAdapter = adapter ?: return
        val connectedA2dpAddresses = runCatching {
            a2dpProxy?.connectedDevices?.mapNotNull { it.address }?.toSet() ?: emptySet()
        }.getOrDefault(emptySet())

        val bonded = runCatching { currentAdapter.bondedDevices?.toList() ?: emptyList() }
            .getOrDefault(emptyList())

        val mapped = bonded.map { device ->
            val addr = runCatching { device.address }.getOrNull()
            val name = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: "Bluetooth Device"
            val isAudio = isAudioDeviceClass(device)
            val isConnected = addr != null && addr in connectedA2dpAddresses
            val id = addr ?: "bt_${name.hashCode()}"
            val compatNote = when {
                !isAudio -> "Not classified as an audio receiver (HID/phone/other profile)."
                caps.isLeAudioSupported -> "Dual-mode / Classic A2DP compatible. LE Audio depends on headset firmware."
                else -> "Classic A2DP receiver. One active A2DP stream per phone on stock Android."
            }
            ReceiverDevice(
                id = id,
                originalName = name,
                addressOrHost = addr,
                backend = BackendType.BLUETOOTH_CLASSIC,
                connectionState = when {
                    !isAudio -> ReceiverConnectionState.UNSUPPORTED
                    isConnected -> ReceiverConnectionState.CONNECTED
                    else -> ReceiverConnectionState.DISCONNECTED
                },
                batteryPercent = batteryCache[id],
                supportsVolumeControl = isConnected,
                isPairedOrRemembered = true,
                compatibilityNote = compatNote
            )
        }

        val connectedList = mapped.filter { it.connectionState == ReceiverConnectionState.CONNECTED }
        _connectedDevices.value = connectedList

        // Merge bonded devices into discovered list without duplicates.
        val existingIds = mapped.map { it.id }.toSet()
        val extraDiscovered = _discoveredDevices.value.filter { it.id !in existingIds }
        _discoveredDevices.value = mapped + extraDiscovered

        val supportedCount = mapped.count { it.connectionState != ReceiverConnectionState.UNSUPPORTED }
        _status.value = _status.value.copy(
            isActive = connectedList.isNotEmpty(),
            connectedCount = connectedList.size,
            supportedDetectedCount = supportedCount,
            activeRouteLabel = routeLabel,
            statusDetail = when {
                connectedList.isNotEmpty() -> "Connected via OS Bluetooth routing (${connectedList.size})"
                mapped.isNotEmpty() -> "${mapped.size} paired device(s), none actively streaming A2DP"
                else -> "No paired Bluetooth audio devices found"
            }
        )
    }

    @SuppressLint("MissingPermission")
    fun startScan(): Boolean {
        _scanError.value = null
        val caps = capabilityInspector.inspect()
        if (!caps.hasBluetoothHardware) {
            _scanError.value = "No Bluetooth hardware is available on this device."
            return false
        }
        if (!caps.isBluetoothEnabled) {
            _scanError.value = "Please enable Bluetooth in Android settings first."
            return false
        }
        if (!PermissionHelper.hasBluetoothScanPermission(context)) {
            _scanError.value = "Bluetooth scan permission is required."
            return false
        }
        val currentAdapter = adapter ?: return false
        return runCatching {
            if (currentAdapter.isDiscovering) {
                currentAdapter.cancelDiscovery()
            }
            val started = currentAdapter.startDiscovery()
            _isScanning.value = started
            if (!started) {
                _scanError.value = "Android refused to start Bluetooth discovery. Check permissions and Bluetooth state."
            }
            started
        }.getOrElse { error ->
            _scanError.value = "Scan error: ${error.localizedMessage ?: "Permission denied"}"
            _isScanning.value = false
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        val currentAdapter = adapter ?: return
        if (!PermissionHelper.hasBluetoothScanPermission(context)) return
        runCatching {
            if (currentAdapter.isDiscovering) {
                currentAdapter.cancelDiscovery()
            }
        }
        _isScanning.value = false
    }

    @SuppressLint("MissingPermission")
    private fun recordDiscoveredDevice(device: BluetoothDevice, rssi: Int?) {
        val addr = runCatching { device.address }.getOrNull()
        val name = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: "Unknown BT Device"
        val isAudio = isAudioDeviceClass(device)
        val id = addr ?: "bt_${name.hashCode()}"
        val entry = ReceiverDevice(
            id = id,
            originalName = name,
            addressOrHost = addr,
            backend = BackendType.BLUETOOTH_CLASSIC,
            connectionState = if (isAudio) ReceiverConnectionState.DISCOVERED else ReceiverConnectionState.UNSUPPORTED,
            batteryPercent = batteryCache[id],
            rssiDbm = rssi,
            isPairedOrRemembered = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false),
            compatibilityNote = if (isAudio) {
                "Audio-class device discovered. Pair in System Bluetooth Settings to route A2DP audio."
            } else {
                "Non-audio Bluetooth device class."
            }
        )
        val current = _discoveredDevices.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.id == id }
        if (existingIdx >= 0) {
            current[existingIdx] = current[existingIdx].copy(
                rssiDbm = rssi ?: current[existingIdx].rssiDbm,
                lastSeenMs = System.currentTimeMillis()
            )
        } else {
            current.add(entry)
        }
        _discoveredDevices.value = current
    }

    /**
     * Reads standard GATT Battery Service (0x180F / 0x2A19) if available.
     * Does not use hidden reflection APIs.
     */
    @SuppressLint("MissingPermission")
    fun probeGattBattery(address: String) {
        if (!PermissionHelper.hasBluetoothConnectPermission(context)) return
        val remote = runCatching { adapter?.getRemoteDevice(address) }.getOrNull() ?: return
        val batteryServiceUuid = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
        val batteryLevelUuid = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

        runCatching {
            remote.connectGatt(context, false, object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        gatt.discoverServices()
                    } else {
                        gatt.close()
                    }
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    val char: BluetoothGattCharacteristic? =
                        gatt.getService(batteryServiceUuid)?.getCharacteristic(batteryLevelUuid)
                    if (char != null) {
                        @Suppress("DEPRECATION")
                        gatt.readCharacteristic(char)
                    } else {
                        gatt.disconnect()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onCharacteristicRead(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    status: Int
                ) {
                    if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == batteryLevelUuid) {
                        @Suppress("DEPRECATION")
                        val level = characteristic.value?.firstOrNull()?.toInt()?.and(0xFF)
                        if (level != null && level in 0..100) {
                            batteryCache[address] = level
                            refreshConnectedAndPaired()
                        }
                    }
                    gatt.disconnect()
                }
            })
        }
    }

    private fun isAudioDeviceClass(device: BluetoothDevice): Boolean {
        if (!PermissionHelper.hasBluetoothConnectPermission(context)) return true
        val major = runCatching { device.bluetoothClass?.majorDeviceClass }.getOrNull() ?: return true
        return major == BluetoothClass.Device.Major.AUDIO_VIDEO ||
            major == BluetoothClass.Device.Major.UNCATEGORIZED
    }

    private fun detectActiveAudioRoute(): String {
        val manager = audioManager ?: return "Unknown audio route"
        val outputs = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val btOutput = outputs.firstOrNull { device ->
            device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && device.type == AudioDeviceInfo.TYPE_BLE_HEADSET) ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && device.type == AudioDeviceInfo.TYPE_BLE_BROADCAST)
        }
        return when {
            btOutput == null -> "Phone Speaker / Wired"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                btOutput.type == AudioDeviceInfo.TYPE_BLE_BROADCAST -> "LE Audio Broadcast (${btOutput.productName})"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                btOutput.type == AudioDeviceInfo.TYPE_BLE_HEADSET -> "LE Audio (${btOutput.productName})"
            else -> "Classic A2DP (${btOutput.productName})"
        }
    }

    override suspend fun startTransmission(sampleRate: Int, channels: Int) {
        refreshConnectedAndPaired()
    }

    override suspend fun stopTransmission() {
        stopScan()
        _status.value = _status.value.copy(isActive = false, statusDetail = "Stopped monitoring")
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
        val target = (volume.coerceIn(0f, 1f) * max).toInt()
        runCatching { manager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
    }

    override suspend fun setReceiverVolume(deviceId: String, volume: Float): Boolean {
        // Android Classic A2DP applies one shared media stream volume; per-earbud volume isn't exposed.
        return false
    }

    override suspend fun setReceiverMuted(deviceId: String, muted: Boolean): Boolean {
        return false
    }

    override suspend fun disconnectReceiver(deviceId: String) {
        // Standard third-party apps cannot force-disconnect A2DP without BLUETOOTH_PRIVILEGED.
        // Callers should open System Bluetooth Settings.
    }

    override fun pushPcmFrame(
        pcmData: ByteArray,
        length: Int,
        sampleRate: Int,
        channels: Int,
        presentationTimeNs: Long
    ) {
        // OS handles audio routing to Classic A2DP / LE Audio sinks directly.
    }

    fun release() {
        stopScan()
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(discoveryReceiver) }
            receiverRegistered = false
        }
        a2dpProxy?.let { proxy ->
            runCatching { adapter?.closeProfileProxy(BluetoothProfile.A2DP, proxy) }
        }
    }
}
