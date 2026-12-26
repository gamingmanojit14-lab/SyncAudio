package com.syncaudio.app.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.syncaudio.app.core.AudioTransmissionEngine
import com.syncaudio.app.core.BackendType
import com.syncaudio.app.core.DEFAULT_AUDIO_PORT
import com.syncaudio.app.core.DEFAULT_CHANNELS
import com.syncaudio.app.core.DEFAULT_CONTROL_PORT
import com.syncaudio.app.core.DEFAULT_SAMPLE_RATE
import com.syncaudio.app.core.MAX_RECEIVER_SLOTS
import com.syncaudio.app.core.NSD_SERVICE_TYPE
import com.syncaudio.app.core.PairingInfo
import com.syncaudio.app.core.ReceiverConnectionState
import com.syncaudio.app.core.ReceiverDevice
import com.syncaudio.app.core.TransmissionStatus
import com.syncaudio.app.synchronization.RtpAudioPacket
import com.syncaudio.app.synchronization.SystemElapsedTimeSource
import com.syncaudio.app.synchronization.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.log10
import kotlin.math.sqrt
import kotlin.random.Random

private data class ConnectedWifiClient(
    val id: String,
    val name: String,
    val hostAddress: String,
    val udpAudioPort: Int,
    val slotNumber: Int,
    val controlSocket: Socket,
    val writer: PrintWriter,
    @Volatile var volume: Float = 1.0f,
    @Volatile var isMuted: Boolean = false,
    @Volatile var rttMs: Double? = null,
    @Volatile var clockOffsetMs: Double? = null,
    @Volatile var jitterMs: Double? = null,
    @Volatile var packetLossPercent: Double? = null,
    @Volatile var bufferFillMs: Double? = null,
    @Volatile var lastSeenMs: Long = System.currentTimeMillis()
)

/**
 * Real multi-receiver Wi-Fi Audio Transmission Engine.
 * Supports up to 10 simultaneous authenticated SyncAudio Receiver phones over LAN:
 * - NSD (_syncaudio._tcp.) service advertisement
 * - TCP control plane with PIN authentication, NTP-style 4-timestamp clock sync responses,
 *   and live telemetry reporting from receivers
 * - UDP RTP-style timestamped PCM 16-bit streaming with per-receiver volume/mute scaling
 */
class NetworkAudioBackend(
    private val context: Context,
    private val timeSource: TimeSource = SystemElapsedTimeSource(),
    private val controlPort: Int = DEFAULT_CONTROL_PORT,
    private val audioPort: Int = DEFAULT_AUDIO_PORT
) : AudioTransmissionEngine {

    override val backendType: BackendType = BackendType.WIFI_NETWORK

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nsdManager: NsdManager? = context.getSystemService(NsdManager::class.java)

    private val clients = ConcurrentHashMap<String, ConnectedWifiClient>()
    private val sequenceCounter = AtomicLong(0L)

    @Volatile
    private var masterVolume: Float = 0.85f

    @Volatile
    private var isPausedFlag: Boolean = false

    @Volatile
    private var serverRunning: Boolean = false

    private var serverSocket: ServerSocket? = null
    private var udpSocket: DatagramSocket? = null
    private var acceptJob: Job? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var currentPin: String = generatePin()
    private var currentMasterName: String = Build.MODEL.ifBlank { "SyncAudio Master" }

    private val _status = MutableStateFlow(
        TransmissionStatus(
            activeBackend = BackendType.WIFI_NETWORK,
            activeRouteLabel = "Wi-Fi Sync Server Standby",
            statusDetail = "Start server to accept up to $MAX_RECEIVER_SLOTS SyncAudio Receiver phones over local Wi-Fi."
        )
    )
    override val status: StateFlow<TransmissionStatus> = _status.asStateFlow()

    private val _connectedDevices = MutableStateFlow<List<ReceiverDevice>>(emptyList())
    override val connectedDevices: StateFlow<List<ReceiverDevice>> = _connectedDevices.asStateFlow()

    private val _pairingInfo = MutableStateFlow(
        PairingInfo(
            masterName = currentMasterName,
            hostIp = resolveLocalIpv4Address() ?: "0.0.0.0",
            controlPort = controlPort,
            audioPort = audioPort,
            pin = currentPin,
            isServerRunning = false
        )
    )
    val pairingInfo: StateFlow<PairingInfo> = _pairingInfo.asStateFlow()

    private var lastRmsUpdateMs: Long = 0L

    fun regeneratePin(): String {
        currentPin = generatePin()
        updatePairingInfo()
        return currentPin
    }

    fun updateMasterName(name: String) {
        currentMasterName = name.trim().ifBlank { "SyncAudio Master" }
        updatePairingInfo()
    }

    fun setPin(pin: String) {
        if (pin.length in 4..8 && pin.all { it.isDigit() }) {
            currentPin = pin
            updatePairingInfo()
        }
    }

    override suspend fun startTransmission(sampleRate: Int, channels: Int) {
        if (serverRunning) return
        runCatching {
            val srv = ServerSocket(controlPort).apply { reuseAddress = true }
            val udp = DatagramSocket().apply { reuseAddress = true }
            serverSocket = srv
            udpSocket = udp
            serverRunning = true
            isPausedFlag = false
            updatePairingInfo()
            registerNsdService()

            _status.value = _status.value.copy(
                isActive = true,
                isPaused = false,
                activeRouteLabel = "Wi-Fi Sync (${resolveLocalIpv4Address() ?: "LAN"})",
                statusDetail = "Listening on TCP:$controlPort / UDP:$audioPort"
            )

            acceptJob = scope.launch {
                while (isActive && serverRunning) {
                    val socket = runCatching { srv.accept() }.getOrNull() ?: break
                    launch { handleClientControl(socket) }
                }
            }
        }.onFailure { error ->
            serverRunning = false
            updatePairingInfo()
            _status.value = _status.value.copy(
                isActive = false,
                statusDetail = "Failed to start Wi-Fi server: ${error.localizedMessage}"
            )
        }
    }

    private suspend fun handleClientControl(socket: Socket) {
        var clientId: String? = null
        try {
            socket.tcpNoDelay = true
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val writer = PrintWriter(socket.getOutputStream(), true)

            val helloLine = reader.readLine() ?: return
            val parts = helloLine.split("|")
            // HELLO|<pin>|<clientId>|<deviceName>|<udpAudioPort>
            if (parts.size < 5 || parts[0] != "HELLO") {
                writer.println("ERR|INVALID_PROTOCOL")
                return
            }
            val providedPin = parts[1].trim()
            if (providedPin != currentPin) {
                writer.println("ERR|INVALID_PIN")
                return
            }
            if (clients.size >= MAX_RECEIVER_SLOTS && !clients.containsKey(parts[2])) {
                writer.println("ERR|SLOTS_FULL")
                return
            }

            val id = parts[2].trim().ifBlank { "rx_${socket.inetAddress.hostAddress}" }
            val name = parts[3].trim().ifBlank { "SyncAudio Receiver" }
            val rxUdpPort = parts[4].trim().toIntOrNull() ?: audioPort
            val hostIp = socket.inetAddress.hostAddress ?: return
            val slot = allocateSlot(id) ?: run {
                writer.println("ERR|SLOTS_FULL")
                return
            }

            val client = ConnectedWifiClient(
                id = id,
                name = name,
                hostAddress = hostIp,
                udpAudioPort = rxUdpPort,
                slotNumber = slot,
                controlSocket = socket,
                writer = writer
            )
            clients[id] = client
            clientId = id
            writer.println("OK|$slot|$currentMasterName|$DEFAULT_SAMPLE_RATE|$DEFAULT_CHANNELS")
            publishConnectedDevices()

            // Control loop: handle NTP-style sync pings and telemetry stats.
            while (serverRunning && !socket.isClosed) {
                val line = reader.readLine() ?: break
                client.lastSeenMs = System.currentTimeMillis()
                when {
                    line.startsWith("PING|") -> {
                        val t2 = timeSource.nowNs()
                        val t1 = line.substringAfter("PING|").toLongOrNull() ?: continue
                        val t3 = timeSource.nowNs()
                        writer.println("PONG|$t1|$t2|$t3")
                    }
                    line.startsWith("STATS|") -> {
                        // STATS|<rttMs>|<offsetMs>|<jitterMs>|<lossPercent>|<bufferFillMs>
                        val tokens = line.split("|")
                        if (tokens.size >= 6) {
                            client.rttMs = tokens[1].toDoubleOrNull()
                            client.clockOffsetMs = tokens[2].toDoubleOrNull()
                            client.jitterMs = tokens[3].toDoubleOrNull()
                            client.packetLossPercent = tokens[4].toDoubleOrNull()
                            client.bufferFillMs = tokens[5].toDoubleOrNull()
                            publishConnectedDevices()
                        }
                    }
                    line == "BYE" -> break
                }
            }
        } catch (_: Exception) {
            // Client disconnected or network dropped.
        } finally {
            clientId?.let {
                clients.remove(it)
                publishConnectedDevices()
            }
            runCatching { socket.close() }
        }
    }

    private fun allocateSlot(clientId: String): Int? {
        clients[clientId]?.let { return it.slotNumber }
        val used = clients.values.map { it.slotNumber }.toSet()
        return (1..MAX_RECEIVER_SLOTS).firstOrNull { it !in used }
    }

    override suspend fun stopTransmission() {
        serverRunning = false
        unregisterNsdService()
        acceptJob?.cancel()
        acceptJob = null

        clients.values.forEach { client ->
            runCatching {
                client.writer.println("STOP")
                client.controlSocket.close()
            }
        }
        clients.clear()

        runCatching { serverSocket?.close() }
        runCatching { udpSocket?.close() }
        serverSocket = null
        udpSocket = null

        updatePairingInfo()
        publishConnectedDevices()
        _status.value = _status.value.copy(
            isActive = false,
            isPaused = false,
            activeRouteLabel = "Wi-Fi Sync Server Standby",
            statusDetail = "Stopped"
        )
    }

    override suspend fun pauseAll() {
        isPausedFlag = true
        clients.values.forEach { runCatching { it.writer.println("PAUSE") } }
        _status.value = _status.value.copy(isPaused = true, statusDetail = "Paused across all Wi-Fi receivers")
    }

    override suspend fun resumeAll() {
        isPausedFlag = false
        clients.values.forEach { runCatching { it.writer.println("RESUME") } }
        _status.value = _status.value.copy(
            isPaused = false,
            statusDetail = "Streaming to ${clients.size} Wi-Fi receiver(s)"
        )
    }

    override suspend fun setMasterVolume(volume: Float) {
        masterVolume = volume.coerceIn(0f, 1f)
    }

    override suspend fun setReceiverVolume(deviceId: String, volume: Float): Boolean {
        val client = clients[deviceId] ?: return false
        client.volume = volume.coerceIn(0f, 1f)
        publishConnectedDevices()
        return true
    }

    override suspend fun setReceiverMuted(deviceId: String, muted: Boolean): Boolean {
        val client = clients[deviceId] ?: return false
        client.isMuted = muted
        publishConnectedDevices()
        return true
    }

    override suspend fun disconnectReceiver(deviceId: String) {
        val client = clients.remove(deviceId) ?: return
        runCatching {
            client.writer.println("BYE")
            client.controlSocket.close()
        }
        publishConnectedDevices()
    }

    /**
     * Fragments PCM 16-bit frame into MTU-safe UDP RTP-style packets and dispatches
     * them to all authenticated connected Wi-Fi receivers with per-receiver digital gain.
     */
    override fun pushPcmFrame(
        pcmData: ByteArray,
        length: Int,
        sampleRate: Int,
        channels: Int,
        presentationTimeNs: Long
    ) {
        if (length <= 0) return

        // Update lightweight RMS level meter (~15 Hz).
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastRmsUpdateMs >= 65L) {
            lastRmsUpdateMs = nowMs
            val dbfs = computeRmsDbfs(pcmData, length)
            _status.value = _status.value.copy(signalRmsDbfs = dbfs)
        }

        if (!serverRunning || isPausedFlag || clients.isEmpty()) return
        val socket = udpSocket ?: return

        val bytesPerFrame = (channels * 2).coerceAtLeast(2)
        val maxChunkBytes = (RtpAudioPacket.MAX_UDP_PAYLOAD / bytesPerFrame) * bytesPerFrame
        var offset = 0

        while (offset < length) {
            val chunkLen = minOf(maxChunkBytes, length - offset)
            val seq = sequenceCounter.incrementAndGet()
            val frameOffsetSamples = offset / bytesPerFrame
            val chunkPtsNs = presentationTimeNs + ((frameOffsetSamples * 1_000_000_000L) / sampleRate.coerceAtLeast(1))

            clients.values.forEach { client ->
                val gain = if (client.isMuted) 0f else (masterVolume * client.volume).coerceIn(0f, 1f)
                val scaled = if (gain == 0f) {
                    ByteArray(chunkLen)
                } else {
                    scalePcm16(pcmData, offset, chunkLen, gain)
                }
                val flags = if (gain == 0f) RtpAudioPacket.FLAG_SILENCE else 0
                val packetBytes = RtpAudioPacket(
                    sequenceNumber = seq,
                    sampleRate = sampleRate,
                    channels = channels,
                    presentationTimeNs = chunkPtsNs,
                    flags = flags,
                    payload = scaled
                ).encode()

                runCatching {
                    val inet = InetAddress.getByName(client.hostAddress)
                    val datagram = DatagramPacket(packetBytes, packetBytes.size, inet, client.udpAudioPort)
                    socket.send(datagram)
                }
            }
            offset += chunkLen
        }
    }

    private fun publishConnectedDevices() {
        val list = clients.values
            .sortedBy { it.slotNumber }
            .map { c ->
                ReceiverDevice(
                    id = c.id,
                    originalName = c.name,
                    addressOrHost = "${c.hostAddress}:${c.udpAudioPort}",
                    backend = BackendType.WIFI_NETWORK,
                    connectionState = if (serverRunning && !isPausedFlag) {
                        ReceiverConnectionState.STREAMING
                    } else {
                        ReceiverConnectionState.CONNECTED
                    },
                    slotNumber = c.slotNumber,
                    supportsVolumeControl = true,
                    volume = c.volume,
                    isMuted = c.isMuted,
                    isPairedOrRemembered = true,
                    rttMs = c.rttMs,
                    clockOffsetMs = c.clockOffsetMs,
                    jitterMs = c.jitterMs,
                    packetLossPercent = c.packetLossPercent,
                    bufferFillMs = c.bufferFillMs,
                    lastSeenMs = c.lastSeenMs,
                    compatibilityNote = "SyncAudio Wi-Fi Receiver — supports individual gain, mute, and NTP-style clock sync."
                )
            }
        _connectedDevices.value = list
        _status.value = _status.value.copy(
            connectedCount = list.size,
            supportedDetectedCount = list.size,
            statusDetail = if (serverRunning) {
                "Server active — ${list.size}/$MAX_RECEIVER_SLOTS Wi-Fi receiver(s) connected"
            } else {
                "Standby"
            }
        )
    }

    private fun updatePairingInfo() {
        _pairingInfo.value = PairingInfo(
            masterName = currentMasterName,
            hostIp = resolveLocalIpv4Address() ?: "127.0.0.1",
            controlPort = controlPort,
            audioPort = audioPort,
            pin = currentPin,
            isServerRunning = serverRunning
        )
    }

    private fun registerNsdService() {
        val manager = nsdManager ?: return
        unregisterNsdService()
        val info = NsdServiceInfo().apply {
            serviceName = currentMasterName.take(32)
            serviceType = NSD_SERVICE_TYPE
            port = controlPort
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    private fun unregisterNsdService() {
        val listener = registrationListener ?: return
        registrationListener = null
        runCatching { nsdManager?.unregisterService(listener) }
    }

    fun release() {
        scope.launch { stopTransmission() }
        scope.cancel()
    }

    companion object {
        fun generatePin(): String = Random.nextInt(100_000, 999_999).toString()

        fun resolveLocalIpv4Address(): String? {
            return runCatching {
                NetworkInterface.getNetworkInterfaces()?.toList()
                    ?.filter { it.isUp && !it.isLoopback }
                    ?.flatMap { it.inetAddresses.toList() }
                    ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                    ?.hostAddress
            }.getOrNull()
        }

        fun scalePcm16(source: ByteArray, offset: Int, length: Int, gain: Float): ByteArray {
            if (gain >= 0.999f) {
                return source.copyOfRange(offset, offset + length)
            }
            val out = ByteArray(length)
            var i = 0
            while (i + 1 < length) {
                val lo = source[offset + i].toInt() and 0xFF
                val hi = source[offset + i + 1].toInt()
                val sample = (hi shl 8) or lo
                val scaled = (sample * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out[i] = (scaled and 0xFF).toByte()
                out[i + 1] = ((scaled shr 8) and 0xFF).toByte()
                i += 2
            }
            return out
        }

        fun computeRmsDbfs(pcm: ByteArray, length: Int): Float {
            if (length < 2) return -96f
            var sumSq = 0.0
            var count = 0
            var i = 0
            while (i + 1 < length) {
                val lo = pcm[i].toInt() and 0xFF
                val hi = pcm[i + 1].toInt()
                val sample = ((hi shl 8) or lo).toShort() / 32768.0
                sumSq += sample * sample
                count++
                i += 2
            }
            if (count == 0) return -96f
            val rms = sqrt(sumSq / count)
            return if (rms <= 1e-5) -96f else (20.0 * log10(rms)).toFloat().coerceIn(-96f, 0f)
        }
    }
}
