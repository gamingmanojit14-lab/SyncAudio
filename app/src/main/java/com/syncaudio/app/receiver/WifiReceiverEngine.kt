package com.syncaudio.app.receiver

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.syncaudio.app.core.DEFAULT_AUDIO_PORT
import com.syncaudio.app.core.DEFAULT_CHANNELS
import com.syncaudio.app.core.DEFAULT_CONTROL_PORT
import com.syncaudio.app.core.DEFAULT_SAMPLE_RATE
import com.syncaudio.app.core.NSD_SERVICE_TYPE
import com.syncaudio.app.synchronization.AdaptiveJitterBuffer
import com.syncaudio.app.synchronization.ClockSyncEstimator
import com.syncaudio.app.synchronization.JitterEstimator
import com.syncaudio.app.synchronization.RtpAudioPacket
import com.syncaudio.app.synchronization.SystemElapsedTimeSource
import com.syncaudio.app.synchronization.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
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
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

data class DiscoveredMaster(
    val serviceName: String,
    val host: String,
    val port: Int
)

enum class ReceiverRunState {
    IDLE,
    DISCOVERING,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    ERROR
}

data class ReceiverClientStatus(
    val state: ReceiverRunState = ReceiverRunState.IDLE,
    val connectedMasterName: String? = null,
    val connectedHost: String? = null,
    val assignedSlot: Int? = null,
    val rttMs: Double? = null,
    val clockOffsetMs: Double? = null,
    val jitterMs: Double? = null,
    val packetLossPercent: Double? = null,
    val bufferFillMs: Double? = null,
    val targetBufferMs: Int = 80,
    val lastError: String? = null,
    val statusMessage: String = "Ready to discover or connect to a SyncAudio Master."
)

/**
 * Real Wi-Fi Audio Receiver engine for a second Android device.
 * Discovers Masters via NSD, authenticates with PIN, runs periodic 4-timestamp clock sync,
 * buffers UDP RTP-style PCM packets in AdaptiveJitterBuffer, and plays via AudioTrack.
 */
class WifiReceiverEngine(
    private val context: Context,
    private val timeSource: TimeSource = SystemElapsedTimeSource()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nsdManager: NsdManager? = context.getSystemService(NsdManager::class.java)
    private val clientId = "rx_${UUID.randomUUID().toString().take(8)}"

    private val clockEstimator = ClockSyncEstimator()
    private val jitterEstimator = JitterEstimator()
    private val jitterBuffer = AdaptiveJitterBuffer()

    private val _status = MutableStateFlow(ReceiverClientStatus())
    val status: StateFlow<ReceiverClientStatus> = _status.asStateFlow()

    private val _discoveredMasters = MutableStateFlow<List<DiscoveredMaster>>(emptyList())
    val discoveredMasters: StateFlow<List<DiscoveredMaster>> = _discoveredMasters.asStateFlow()

    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var sessionJob: Job? = null
    private var controlSocket: Socket? = null
    private var udpSocket: DatagramSocket? = null
    private var audioTrack: AudioTrack? = null

    @Volatile
    private var userStopped = true

    @Volatile
    private var baseBufferMs = 80

    fun setBaseBufferMs(bufferMs: Int) {
        baseBufferMs = bufferMs.coerceIn(35, 250)
        _status.value = _status.value.copy(targetBufferMs = baseBufferMs)
    }

    fun startDiscovery() {
        stopDiscovery()
        val manager = nsdManager ?: run {
            _status.value = _status.value.copy(
                state = ReceiverRunState.ERROR,
                lastError = "NSD service unavailable on this device."
            )
            return
        }
        _discoveredMasters.value = emptyList()
        _status.value = _status.value.copy(
            state = ReceiverRunState.DISCOVERING,
            lastError = null,
            statusMessage = "Scanning local Wi-Fi for SyncAudio Masters..."
        )

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _status.value = _status.value.copy(
                    state = ReceiverRunState.ERROR,
                    lastError = "Discovery failed (code $errorCode)."
                )
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                _discoveredMasters.value = _discoveredMasters.value.filterNot {
                    it.serviceName == serviceInfo.serviceName
                }
            }
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (serviceInfo.serviceType != NSD_SERVICE_TYPE) return
                runCatching {
                    @Suppress("DEPRECATION")
                    manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            @Suppress("DEPRECATION")
                            val host = info.host?.hostAddress ?: return
                            val entry = DiscoveredMaster(info.serviceName, host, info.port)
                            val updated = _discoveredMasters.value.toMutableList()
                            updated.removeAll { it.host == host && it.port == info.port }
                            updated.add(entry)
                            _discoveredMasters.value = updated
                        }
                    })
                }
            }
        }
        discoveryListener = listener
        runCatching {
            manager.discoverServices(NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    fun stopDiscovery() {
        val listener = discoveryListener ?: return
        discoveryListener = null
        runCatching { nsdManager?.stopServiceDiscovery(listener) }
        if (_status.value.state == ReceiverRunState.DISCOVERING) {
            _status.value = _status.value.copy(state = ReceiverRunState.IDLE, statusMessage = "Discovery stopped.")
        }
    }

    fun connect(
        host: String,
        controlPort: Int = DEFAULT_CONTROL_PORT,
        pin: String,
        localDeviceName: String = Build.MODEL.ifBlank { "SyncAudio Receiver" },
        autoReconnect: Boolean = true
    ) {
        disconnect()
        userStopped = false
        stopDiscovery()

        sessionJob = scope.launch {
            var attempt = 0
            while (isActive && !userStopped) {
                attempt++
                _status.value = _status.value.copy(
                    state = if (attempt == 1) ReceiverRunState.CONNECTING else ReceiverRunState.RECONNECTING,
                    connectedHost = "$host:$controlPort",
                    lastError = null,
                    statusMessage = if (attempt == 1) "Authenticating with $host..." else "Reconnecting (attempt $attempt)..."
                )

                val ok = runSessionOnce(host.trim(), controlPort, pin.trim(), localDeviceName)
                if (userStopped || !autoReconnect) break
                if (ok) attempt = 0
                val backoffMs = (1000L * attempt.coerceAtMost(8)).coerceAtLeast(1000L)
                delay(backoffMs)
            }
        }
    }

    private suspend fun runSessionOnce(
        host: String,
        controlPort: Int,
        pin: String,
        localDeviceName: String
    ): Boolean {
        clockEstimator.reset()
        jitterEstimator.reset()
        jitterBuffer.reset()

        var socket: Socket? = null
        var datagramSocket: DatagramSocket? = null
        var track: AudioTrack? = null

        return try {
            val udp = DatagramSocket().apply {
                reuseAddress = true
                soTimeout = 1000
            }
            datagramSocket = udp
            udpSocket = udp
            val localUdpPort = udp.localPort

            val tcp = Socket()
            tcp.tcpNoDelay = true
            tcp.connect(InetSocketAddress(host, controlPort), 4000)
            socket = tcp
            controlSocket = tcp

            val reader = BufferedReader(InputStreamReader(tcp.getInputStream()))
            val writer = PrintWriter(tcp.getOutputStream(), true)

            writer.println("HELLO|$pin|$clientId|$localDeviceName|$localUdpPort")
            val response = reader.readLine() ?: throw IllegalStateException("Master closed connection")
            val parts = response.split("|")
            if (parts[0] != "OK") {
                val reason = parts.getOrNull(1) ?: "REJECTED"
                userStopped = reason == "INVALID_PIN" || reason == "SLOTS_FULL"
                _status.value = _status.value.copy(
                    state = ReceiverRunState.ERROR,
                    lastError = when (reason) {
                        "INVALID_PIN" -> "PIN rejected by Master."
                        "SLOTS_FULL" -> "All 10 receiver slots on the Master are full."
                        else -> "Connection refused ($reason)."
                    }
                )
                return false
            }

            val slot = parts.getOrNull(1)?.toIntOrNull()
            val masterName = parts.getOrNull(2) ?: "SyncAudio Master"
            val sampleRate = parts.getOrNull(3)?.toIntOrNull() ?: DEFAULT_SAMPLE_RATE
            val channels = parts.getOrNull(4)?.toIntOrNull() ?: DEFAULT_CHANNELS

            track = createAudioTrack(sampleRate, channels)
            audioTrack = track
            track.play()

            _status.value = _status.value.copy(
                state = ReceiverRunState.CONNECTED,
                connectedMasterName = masterName,
                connectedHost = "$host:$controlPort",
                assignedSlot = slot,
                targetBufferMs = baseBufferMs,
                lastError = null,
                statusMessage = "Connected to $masterName (Slot #${slot ?: "-"})"
            )

            val rxJob = scope.launch {
                val buf = ByteArray(RtpAudioPacket.MAX_UDP_PAYLOAD + RtpAudioPacket.HEADER_SIZE + 64)
                val dgram = DatagramPacket(buf, buf.size)
                while (isActive && !userStopped && !tcp.isClosed) {
                    runCatching {
                        udp.receive(dgram)
                        val packet = RtpAudioPacket.decode(dgram.data, dgram.length) ?: return@runCatching
                        val localNow = timeSource.nowNs()
                        val masterNow = localNow + clockEstimator.estimatedOffsetNs()
                        val jitter = jitterEstimator.update(packet.presentationTimeNs, masterNow)
                        jitterBuffer.updateTargetFromJitter(jitter, baseBufferMs)
                        jitterBuffer.offer(packet, masterNow)
                    }
                }
            }

            val playoutJob = scope.launch {
                while (isActive && !userStopped && !tcp.isClosed) {
                    val masterNow = timeSource.nowNs() + clockEstimator.estimatedOffsetNs()
                    val pkt = jitterBuffer.pollReady(masterNow)
                    if (pkt != null) {
                        track.write(pkt.payload, 0, pkt.payload.size)
                    } else {
                        delay(4L)
                    }
                }
            }

            val pingJob = scope.launch {
                while (isActive && !userStopped && !tcp.isClosed) {
                    val t1 = timeSource.nowNs()
                    writer.println("PING|$t1")
                    delay(1000L)
                }
            }

            while (!userStopped && !tcp.isClosed) {
                val line = reader.readLine() ?: break
                when {
                    line.startsWith("PONG|") -> {
                        val t4 = timeSource.nowNs()
                        val tokens = line.split("|")
                        if (tokens.size >= 4) {
                            val t1 = tokens[1].toLongOrNull() ?: continue
                            val t2 = tokens[2].toLongOrNull() ?: continue
                            val t3 = tokens[3].toLongOrNull() ?: continue
                            clockEstimator.recordExchange(t1, t2, t3, t4)
                            val rtt = clockEstimator.smoothedRttMs()
                            val offset = clockEstimator.estimatedOffsetNs() / 1_000_000.0
                            val jitter = jitterEstimator.currentJitterMs()
                            val loss = jitterBuffer.packetLossPercent()
                            val bufferFill = jitterBuffer.bufferedDurationMs()
                            val target = jitterBuffer.targetDepthMs()

                            writer.println("STATS|$rtt|$offset|$jitter|$loss|$bufferFill")
                            _status.value = _status.value.copy(
                                rttMs = rtt,
                                clockOffsetMs = offset,
                                jitterMs = jitter,
                                packetLossPercent = loss,
                                bufferFillMs = bufferFill,
                                targetBufferMs = target
                            )
                        }
                    }
                    line == "PAUSE" -> runCatching { track.pause() }
                    line == "RESUME" -> runCatching { track.play() }
                    line == "STOP" || line == "BYE" -> break
                }
            }

            rxJob.cancel()
            playoutJob.cancel()
            pingJob.cancel()
            true
        } catch (e: Exception) {
            if (!userStopped) {
                _status.value = _status.value.copy(
                    state = ReceiverRunState.RECONNECTING,
                    lastError = e.localizedMessage ?: "Network interrupted"
                )
            }
            false
        } finally {
            runCatching { track?.stop() }
            runCatching { track?.release() }
            runCatching { socket?.close() }
            runCatching { datagramSocket?.close() }
            audioTrack = null
            controlSocket = null
            udpSocket = null
        }
    }

    private fun createAudioTrack(sampleRate: Int, channels: Int): AudioTrack {
        val channelConfig = if (channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, channelConfig, AudioFormat.ENCODING_PCM_16BIT)
            .coerceAtLeast(4096)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelConfig)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    fun disconnect() {
        userStopped = true
        sessionJob?.cancel()
        sessionJob = null
        runCatching { controlSocket?.close() }
        runCatching { udpSocket?.close() }
        controlSocket = null
        udpSocket = null
        runCatching { audioTrack?.stop() }
        runCatching { audioTrack?.release() }
        audioTrack = null
        _status.value = ReceiverClientStatus(
            state = ReceiverRunState.IDLE,
            targetBufferMs = baseBufferMs,
            statusMessage = "Disconnected from Master."
        )
    }

    fun release() {
        stopDiscovery()
        disconnect()
    }
}
