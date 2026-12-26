package com.syncaudio.app.core

import kotlinx.coroutines.flow.StateFlow

/**
 * Extensible contract for audio transmission backends.
 * New transmission protocols (e.g., future UWB/Wi-Fi Direct/Matter audio) can implement
 * this interface without rewriting the UI or ViewModel layers.
 */
interface AudioTransmissionEngine {
    val backendType: BackendType
    val status: StateFlow<TransmissionStatus>
    val connectedDevices: StateFlow<List<ReceiverDevice>>

    suspend fun startTransmission(sampleRate: Int = DEFAULT_SAMPLE_RATE, channels: Int = DEFAULT_CHANNELS)
    suspend fun stopTransmission()
    suspend fun pauseAll()
    suspend fun resumeAll()
    suspend fun setMasterVolume(volume: Float)
    suspend fun setReceiverVolume(deviceId: String, volume: Float): Boolean
    suspend fun setReceiverMuted(deviceId: String, muted: Boolean): Boolean
    suspend fun disconnectReceiver(deviceId: String)

    /**
     * Pushes a decoded PCM 16-bit little-endian frame into the transmission pipeline.
     * Backends that delegate audio routing to the Android OS (A2DP / Auracast) may no-op.
     */
    fun pushPcmFrame(pcmData: ByteArray, length: Int, sampleRate: Int, channels: Int, presentationTimeNs: Long)
}
