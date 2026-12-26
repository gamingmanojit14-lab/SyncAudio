package com.syncaudio.app.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.syncaudio.app.SyncAudioApplication
import com.syncaudio.app.audio.AudioCaptureService
import com.syncaudio.app.audio.CalibrationToneGenerator
import com.syncaudio.app.audio.PlaybackCaptureStatus
import com.syncaudio.app.audio.SyncAudioPlaybackService
import com.syncaudio.app.core.AudioSourceType
import com.syncaudio.app.core.AudioTransmissionEngine
import com.syncaudio.app.core.BackendType
import com.syncaudio.app.core.CapabilityReport
import com.syncaudio.app.core.HardwareChecklistItem
import com.syncaudio.app.core.MAX_RECEIVER_SLOTS
import com.syncaudio.app.core.PairingInfo
import com.syncaudio.app.core.PermissionHelper
import com.syncaudio.app.core.PermissionStatusItem
import com.syncaudio.app.core.ReceiverConnectionState
import com.syncaudio.app.core.ReceiverDevice
import com.syncaudio.app.core.SyncSnapshot
import com.syncaudio.app.core.TrackItem
import com.syncaudio.app.core.TransmissionStatus
import com.syncaudio.app.data.SavedReceiverEntity
import com.syncaudio.app.data.SyncLogEntity
import com.syncaudio.app.data.UserPreferences
import com.syncaudio.app.receiver.DiscoveredMaster
import com.syncaudio.app.receiver.ReceiverClientStatus
import com.syncaudio.app.receiver.WifiReceiverService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class PlayerUiState(
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val currentTitle: String = "No track loaded",
    val currentArtist: String = "SyncAudio Library",
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val activeSource: AudioSourceType = AudioSourceType.BUILT_IN_PLAYER,
    val errorMessage: String? = null
)

class SyncAudioViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val container = (application as SyncAudioApplication).container

    private val _capabilities = MutableStateFlow(container.capabilityInspector.inspect())
    val capabilities: StateFlow<CapabilityReport> = _capabilities.asStateFlow()

    val preferences: StateFlow<UserPreferences> = container.preferences.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    private val _selectedBackend = MutableStateFlow(BackendType.WIFI_NETWORK)
    val selectedBackend: StateFlow<BackendType> = _selectedBackend.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionHelper.buildChecklist(appContext))
    val permissions: StateFlow<List<PermissionStatusItem>> = _permissions.asStateFlow()

    private val _playerState = MutableStateFlow(PlayerUiState())
    val playerState: StateFlow<PlayerUiState> = _playerState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val playlist: StateFlow<List<TrackItem>> = container.repository.playlistTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSyncLogs: StateFlow<List<SyncLogEntity>> = container.repository.recentSyncLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val discoveredBtDevices: StateFlow<List<ReceiverDevice>> = container.bluetoothBackend.discoveredDevices
    val isBtScanning: StateFlow<Boolean> = container.bluetoothBackend.isScanning
    val btScanError: StateFlow<String?> = container.bluetoothBackend.scanError

    val pairingInfo: StateFlow<PairingInfo> = container.networkAudioBackend.pairingInfo
    val captureStatus: StateFlow<PlaybackCaptureStatus> = AudioCaptureService.captureStatus
    val receiverStatus: StateFlow<ReceiverClientStatus> = container.wifiReceiverEngine.status
    val discoveredMasters: StateFlow<List<DiscoveredMaster>> = container.wifiReceiverEngine.discoveredMasters
    val syncSnapshot: StateFlow<SyncSnapshot> = container.synchronizationEngine.snapshot

    val transmissionStatus: StateFlow<TransmissionStatus> = combine(
        _selectedBackend,
        container.networkAudioBackend.status,
        container.bluetoothBackend.status,
        container.auracastBackend.status
    ) { selected, wifi, bt, auracast ->
        when (selected) {
            BackendType.AURACAST -> auracast
            BackendType.BLUETOOTH_CLASSIC -> bt
            BackendType.WIFI_NETWORK -> wifi
            BackendType.AUTO -> {
                if (wifi.isActive || wifi.connectedCount > 0) wifi
                else if (auracast.isActive) auracast
                else if (bt.connectedCount > 0) bt
                else wifi.copy(activeBackend = BackendType.AUTO)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, TransmissionStatus())

    val savedReceivers: StateFlow<List<SavedReceiverEntity>> = container.repository.savedReceivers
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Unified real device list merging live Bluetooth A2DP/LE Audio, live Wi-Fi sessions,
     * and remembered Room entries without ever fabricating connected status.
     */
    val managedReceivers: StateFlow<List<ReceiverDevice>> = combine(
        container.networkAudioBackend.connectedDevices,
        container.bluetoothBackend.connectedDevices,
        container.auracastBackend.connectedDevices,
        savedReceivers
    ) { wifiLive, btLive, auracastLive, remembered ->
        val savedMap = remembered.associateBy { it.id }
        val liveById = (wifiLive + btLive + auracastLive).associateBy { it.id }

        val merged = mutableListOf<ReceiverDevice>()
        liveById.values.forEach { live ->
            val saved = savedMap[live.id]
            merged.add(
                live.copy(
                    customAlias = saved?.customAlias ?: live.customAlias,
                    slotNumber = saved?.slotNumber ?: live.slotNumber,
                    isPairedOrRemembered = saved != null || live.isPairedOrRemembered
                )
            )
        }
        remembered.forEach { saved ->
            if (!liveById.containsKey(saved.id)) {
                val backend = BackendType.entries.firstOrNull { it.name == saved.backendName }
                    ?: BackendType.BLUETOOTH_CLASSIC
                merged.add(
                    ReceiverDevice(
                        id = saved.id,
                        originalName = saved.originalName,
                        customAlias = saved.customAlias,
                        addressOrHost = saved.addressOrHost,
                        backend = backend,
                        connectionState = ReceiverConnectionState.DISCONNECTED,
                        slotNumber = saved.slotNumber,
                        volume = saved.savedVolume,
                        isMuted = saved.isMuted,
                        isPairedOrRemembered = true,
                        lastSeenMs = saved.lastSeenMs,
                        compatibilityNote = "Remembered device — currently offline."
                    )
                )
            }
        }
        merged.sortedWith(
            compareBy<ReceiverDevice> { it.connectionState == ReceiverConnectionState.DISCONNECTED }
                .thenBy { it.slotNumber ?: 999 }
                .thenByDescending { it.lastSeenMs }
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val connectedReceiverCount: StateFlow<Int> = combine(
        container.networkAudioBackend.connectedDevices,
        container.bluetoothBackend.connectedDevices,
        container.auracastBackend.connectedDevices
    ) { wifi, bt, aura ->
        wifi.size + bt.size + aura.size
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val hardwareChecklist: StateFlow<List<HardwareChecklistItem>> = MutableStateFlow(
        listOf(
            HardwareChecklistItem("hw_bt_scan", "Bluetooth Discovery & Permissions", "Physical Android 8–16 phone with nearby audio device", "Pending Hardware Test"),
            HardwareChecklistItem("hw_a2dp", "Classic A2DP Audio Routing", "1 paired Bluetooth earbud/speaker confirming real route", "Pending Hardware Test"),
            HardwareChecklistItem("hw_auracast", "Auracast LE Audio Broadcast", "Android 13+ phone with Broadcast Source chip + LE Audio buds", "Pending Hardware Test"),
            HardwareChecklistItem("hw_wifi_2", "Wi-Fi Sync (2 Phones)", "Master + 1 Receiver phone on same 5 GHz LAN, verify alignment", "Pending Hardware Test"),
            HardwareChecklistItem("hw_wifi_10", "Wi-Fi Scale Test (Up to 10 Phones)", "10 Receiver phones, measure RTT, jitter & packet loss", "Pending Hardware Test"),
            HardwareChecklistItem("hw_capture", "AudioPlaybackCapture Consent", "Android 10+ phone playing an opt-in audio app", "Pending Hardware Test"),
            HardwareChecklistItem("hw_bg", "Background & Lock-Screen Controls", "Turn screen off during Media3 playback & verify stability", "Pending Hardware Test")
        )
    )

    private var mediaControllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    init {
        viewModelScope.launch {
            preferences.collect { prefs ->
                _selectedBackend.value = resolvePreferredBackend(prefs.preferredBackend)
                container.networkAudioBackend.setMasterVolume(prefs.masterVolume)
                container.networkAudioBackend.updateMasterName(prefs.broadcastName)
                if (prefs.lastPairingPin.length in 4..8) {
                    container.networkAudioBackend.setPin(prefs.lastPairingPin)
                }
                container.wifiReceiverEngine.setBaseBufferMs(prefs.targetBufferMs)
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            seedCalibrationTrackIfMissing()
        }

        connectMediaController()
        startTelemetryTicker()
    }

    private suspend fun seedCalibrationTrackIfMissing() {
        val uri = CalibrationToneGenerator.ensureCalibrationWav(appContext)
        container.repository.addTrack(
            TrackItem(
                id = "calibration_tone_48k",
                title = "Sync Calibration Pulse (48 kHz)",
                artist = "SyncAudio Diagnostics • 1 kHz Alignment Click",
                uriString = uri.toString(),
                durationMs = 12_000L,
                isCalibrationTone = true
            )
        )
    }

    private fun connectMediaController() {
        val token = SessionToken(appContext, ComponentName(appContext, SyncAudioPlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        mediaControllerFuture = future
        future.addListener({
            runCatching {
                val controller = future.get()
                mediaController = controller
                controller.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        syncPlayerState(controller)
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        syncPlayerState(controller)
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        syncPlayerState(controller)
                    }
                })
                _playerState.value = _playerState.value.copy(isReady = true)
                syncPlayerState(controller)
            }.onFailure { err ->
                _playerState.value = _playerState.value.copy(
                    errorMessage = "Media session unavailable: ${err.localizedMessage}"
                )
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    private fun syncPlayerState(controller: MediaController) {
        val meta = controller.mediaMetadata
        _playerState.value = _playerState.value.copy(
            isReady = true,
            isPlaying = controller.isPlaying,
            currentTitle = meta.title?.toString()?.takeIf { it.isNotBlank() } ?: "No track loaded",
            currentArtist = meta.artist?.toString()?.takeIf { it.isNotBlank() } ?: "SyncAudio Library",
            currentIndex = controller.currentMediaItemIndex,
            positionMs = controller.currentPosition.coerceAtLeast(0L),
            durationMs = controller.duration.coerceAtLeast(0L)
        )
    }

    private fun startTelemetryTicker() {
        viewModelScope.launch {
            while (isActive) {
                mediaController?.let { controller ->
                    if (controller.isPlaying) {
                        _playerState.value = _playerState.value.copy(
                            positionMs = controller.currentPosition.coerceAtLeast(0L),
                            durationMs = controller.duration.coerceAtLeast(0L)
                        )
                    }
                }
                val activeBackend = _selectedBackend.value
                val wifiConnected = container.networkAudioBackend.connectedDevices.value
                val btConnected = container.bluetoothBackend.connectedDevices.value
                val live = if (wifiConnected.isNotEmpty()) wifiConnected else btConnected
                container.synchronizationEngine.updateFromReceivers(
                    activeBackend = if (wifiConnected.isNotEmpty()) BackendType.WIFI_NETWORK else activeBackend,
                    connectedDevices = live,
                    targetBufferMs = preferences.value.targetBufferMs,
                    isTransmitting = container.networkAudioBackend.status.value.isActive || btConnected.isNotEmpty()
                )
                delay(500L)
            }
        }
    }

    private fun resolvePreferredBackend(preferred: BackendType): BackendType {
        return if (preferred == BackendType.AUTO) {
            _capabilities.value.recommendedBackend
        } else {
            preferred
        }
    }

    private fun activeEngine(): AudioTransmissionEngine {
        return when (_selectedBackend.value) {
            BackendType.AURACAST -> container.auracastBackend
            BackendType.BLUETOOTH_CLASSIC -> container.bluetoothBackend
            BackendType.WIFI_NETWORK, BackendType.AUTO -> container.networkAudioBackend
        }
    }

    fun refreshDiagnostics() {
        _capabilities.value = container.capabilityInspector.inspect()
        _permissions.value = PermissionHelper.buildChecklist(appContext)
        container.bluetoothBackend.refreshConnectedAndPaired()
        container.auracastBackend.refreshState()
    }

    fun completeOnboarding() {
        viewModelScope.launch { container.preferences.setOnboardingComplete(true) }
    }

    fun selectBackend(backend: BackendType) {
        viewModelScope.launch {
            container.preferences.setPreferredBackend(backend)
            _selectedBackend.value = resolvePreferredBackend(backend)
            container.auracastBackend.refreshState()
            container.bluetoothBackend.refreshConnectedAndPaired()
        }
    }

    // Master transmission controls
    fun startBroadcastServer() {
        viewModelScope.launch {
            val prefs = preferences.value
            container.networkAudioBackend.startTransmission(prefs.sampleRate, 2)
            container.preferences.setLastPin(container.networkAudioBackend.pairingInfo.value.pin)
            postMessage("Wi-Fi Sync server started on TCP:${pairingInfo.value.controlPort}")
        }
    }

    fun stopBroadcastServer() {
        viewModelScope.launch {
            container.networkAudioBackend.stopTransmission()
            postMessage("Wi-Fi Sync server stopped")
        }
    }

    fun regeneratePin() {
        viewModelScope.launch {
            val pin = container.networkAudioBackend.regeneratePin()
            container.preferences.setLastPin(pin)
            postMessage("Generated new pairing PIN: $pin")
        }
    }

    fun toggleMasterPlayPause() {
        val controller = mediaController
        if (controller == null) {
            postMessage("Audio player is initializing...")
            return
        }
        if (controller.mediaItemCount == 0) {
            val tracks = playlist.value
            if (tracks.isNotEmpty()) {
                loadAndPlayTrack(tracks.first())
            } else {
                postMessage("Add an audio file or load the calibration tone first.")
            }
            return
        }
        if (controller.isPlaying) {
            controller.pause()
            viewModelScope.launch { activeEngine().pauseAll() }
        } else {
            controller.play()
            viewModelScope.launch { activeEngine().resumeAll() }
        }
    }

    fun pauseAll() {
        mediaController?.pause()
        viewModelScope.launch {
            container.networkAudioBackend.pauseAll()
            container.bluetoothBackend.pauseAll()
            container.auracastBackend.pauseAll()
        }
    }

    fun resumeAll() {
        mediaController?.play()
        viewModelScope.launch {
            container.networkAudioBackend.resumeAll()
            container.bluetoothBackend.resumeAll()
            container.auracastBackend.resumeAll()
        }
    }

    fun stopAll() {
        mediaController?.stop()
        AudioCaptureService.stop(appContext)
        viewModelScope.launch {
            container.networkAudioBackend.stopTransmission()
        }
    }

    fun setMasterVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        viewModelScope.launch {
            container.preferences.setMasterVolume(clamped)
            container.networkAudioBackend.setMasterVolume(clamped)
            container.bluetoothBackend.setMasterVolume(clamped)
        }
    }

    // Player controls
    fun loadAndPlayTrack(track: TrackItem) {
        val controller = mediaController ?: return
        val item = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(Uri.parse(track.uriString))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .build()
            )
            .build()
        controller.setMediaItem(item)
        controller.prepare()
        controller.play()
        _playerState.value = _playerState.value.copy(
            currentTitle = track.title,
            currentArtist = track.artist,
            activeSource = AudioSourceType.BUILT_IN_PLAYER
        )
    }

    fun loadPlaylistAndPlay(startIndex: Int = 0) {
        val tracks = playlist.value
        val controller = mediaController ?: return
        if (tracks.isEmpty()) return
        val items = tracks.map { track ->
            MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(Uri.parse(track.uriString))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .build()
                )
                .build()
        }
        controller.setMediaItems(items, startIndex.coerceIn(0, items.lastIndex), 0L)
        controller.prepare()
        controller.play()
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun nextTrack() {
        val controller = mediaController ?: return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else if (playlist.value.size > 1) {
            loadPlaylistAndPlay((playerState.value.currentIndex + 1) % playlist.value.size)
        }
    }

    fun previousTrack() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3000L) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else if (playlist.value.isNotEmpty()) {
            val prev = (playerState.value.currentIndex - 1 + playlist.value.size) % playlist.value.size
            loadPlaylistAndPlay(prev)
        }
    }

    fun stopPlayback() {
        mediaController?.stop()
    }

    fun addAudioUris(uris: List<Uri>) {
        viewModelScope.launch(Dispatchers.IO) {
            uris.forEach { uri ->
                runCatching {
                    appContext.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val title = queryDisplayName(uri) ?: "Imported Audio"
                container.repository.addTrack(
                    TrackItem(
                        id = UUID.randomUUID().toString(),
                        title = title.substringBeforeLast('.'),
                        artist = "Local File (SAF)",
                        uriString = uri.toString()
                    )
                )
            }
            postMessage("Added ${uris.size} audio file(s) to playlist.")
        }
    }

    fun removeTrack(trackId: String) {
        viewModelScope.launch { container.repository.removeTrack(trackId) }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    // Playback capture
    fun setAudioSource(source: AudioSourceType) {
        _playerState.value = _playerState.value.copy(activeSource = source)
    }

    fun stopPlaybackCapture() {
        AudioCaptureService.stop(appContext)
    }

    // Bluetooth & Device management
    fun startBluetoothScan() {
        container.bluetoothBackend.startScan()
    }

    fun stopBluetoothScan() {
        container.bluetoothBackend.stopScan()
    }

    fun rememberDevice(device: ReceiverDevice) {
        viewModelScope.launch {
            val slot = container.repository.rememberReceiver(device)
            if (slot != null) {
                postMessage("Assigned ${device.displayName} to Slot #$slot")
            } else {
                postMessage("All $MAX_RECEIVER_SLOTS receiver slots are occupied.")
            }
        }
    }

    fun assignDeviceSlot(deviceId: String, slotNumber: Int?) {
        viewModelScope.launch {
            val ok = container.repository.assignSlot(deviceId, slotNumber)
            if (ok) {
                postMessage(slotNumber?.let { "Moved receiver to Slot #$it" } ?: "Cleared receiver slot")
            }
        }
    }

    fun renameDevice(deviceId: String, newAlias: String) {
        viewModelScope.launch {
            container.repository.renameReceiver(deviceId, newAlias)
            postMessage("Updated local receiver name")
        }
    }

    fun setReceiverVolume(device: ReceiverDevice, volume: Float) {
        viewModelScope.launch {
            if (device.backend == BackendType.WIFI_NETWORK) {
                container.networkAudioBackend.setReceiverVolume(device.id, volume)
            }
            container.repository.updateReceiverVolume(device.id, volume)
        }
    }

    fun toggleReceiverMuted(device: ReceiverDevice) {
        val next = !device.isMuted
        viewModelScope.launch {
            if (device.backend == BackendType.WIFI_NETWORK) {
                container.networkAudioBackend.setReceiverMuted(device.id, next)
            }
            container.repository.updateReceiverMuted(device.id, next)
        }
    }

    fun disconnectReceiver(device: ReceiverDevice) {
        viewModelScope.launch {
            when (device.backend) {
                BackendType.WIFI_NETWORK -> container.networkAudioBackend.disconnectReceiver(device.id)
                BackendType.BLUETOOTH_CLASSIC -> openBluetoothSettings()
                BackendType.AURACAST -> container.auracastBackend.openSystemAudioSharingSettings()
                BackendType.AUTO -> {}
            }
        }
    }

    fun forgetReceiver(deviceId: String) {
        viewModelScope.launch {
            container.repository.removeReceiver(deviceId)
            postMessage("Removed remembered receiver")
        }
    }

    fun probeBattery(address: String) {
        container.bluetoothBackend.probeGattBattery(address)
        postMessage("Querying BLE Battery Service (0x180F)...")
    }

    fun openAudioSharingSettings() {
        val ok = container.auracastBackend.openSystemAudioSharingSettings()
        if (!ok) {
            postMessage("Bluetooth settings activity unavailable on this device.")
        }
    }

    fun openBluetoothSettings() {
        val intent = Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { appContext.startActivity(intent) }
    }

    fun openAppSettings() {
        val intent = Intent(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", appContext.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { appContext.startActivity(intent) }
    }

    // Receiver Mode actions
    fun startMasterDiscovery() {
        container.wifiReceiverEngine.startDiscovery()
    }

    fun stopMasterDiscovery() {
        container.wifiReceiverEngine.stopDiscovery()
    }

    fun connectToMaster(host: String, port: Int, pin: String) {
        if (host.isBlank() || pin.length < 4) {
            postMessage("Enter a valid Master IP address and 4–8 digit PIN.")
            return
        }
        WifiReceiverService.start(appContext, host)
        container.wifiReceiverEngine.connect(
            host = host,
            controlPort = port,
            pin = pin,
            localDeviceName = preferences.value.deviceDisplayName,
            autoReconnect = preferences.value.autoReconnectReceivers
        )
    }

    fun connectViaQrString(rawQr: String) {
        val parsed = PairingInfo.parseQrUri(rawQr)
        if (parsed == null) {
            postMessage("Invalid SyncAudio QR pairing link.")
            return
        }
        connectToMaster(parsed.hostIp, parsed.controlPort, parsed.pin)
    }

    fun disconnectFromMaster() {
        container.wifiReceiverEngine.disconnect()
        WifiReceiverService.stop(appContext)
    }

    // Preferences & Logs
    fun updateTargetBufferMs(bufferMs: Int) {
        viewModelScope.launch { container.preferences.setTargetBufferMs(bufferMs) }
    }

    fun updateSampleRate(sampleRate: Int) {
        viewModelScope.launch { container.preferences.setSampleRate(sampleRate) }
    }

    fun updateBroadcastName(name: String) {
        viewModelScope.launch { container.preferences.setBroadcastName(name) }
    }

    fun updateDeviceDisplayName(name: String) {
        viewModelScope.launch { container.preferences.setDeviceDisplayName(name) }
    }

    fun updateAutoReconnect(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setAutoReconnect(enabled) }
    }

    fun updateAutoStartNsd(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setAutoStartNsd(enabled) }
    }

    fun saveCurrentTelemetrySnapshot() {
        val snap = syncSnapshot.value
        viewModelScope.launch {
            container.repository.recordSyncLog(
                backend = snap.activeBackend,
                connectedCount = snap.activeReceiverCount,
                avgRttMs = snap.averageRttMs,
                avgJitterMs = snap.averageJitterMs,
                packetLossPercent = snap.packetLossPercent,
                note = snap.qualityLabel
            )
            postMessage("Saved synchronization snapshot to local history.")
        }
    }

    fun clearSavedHistory() {
        viewModelScope.launch {
            container.repository.clearSyncLogs()
            container.synchronizationEngine.clearHistory()
            postMessage("Cleared sync history logs.")
        }
    }

    fun postMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun clearMessage() {
        _snackbarMessage.value = null
    }

    override fun onCleared() {
        mediaControllerFuture?.let { MediaController.releaseFuture(it) }
        container.bluetoothBackend.release()
        container.networkAudioBackend.release()
        container.wifiReceiverEngine.release()
        super.onCleared()
    }
}
