package com.syncaudio.app

import com.syncaudio.app.audio.CalibrationToneGenerator
import com.syncaudio.app.core.BackendType
import com.syncaudio.app.core.PairingInfo
import com.syncaudio.app.core.PermissionHelper
import com.syncaudio.app.core.ReceiverConnectionState
import com.syncaudio.app.core.ReceiverDevice
import com.syncaudio.app.network.NetworkAudioBackend
import com.syncaudio.app.synchronization.AdaptiveJitterBuffer
import com.syncaudio.app.synchronization.ClockSyncEstimator
import com.syncaudio.app.synchronization.JitterEstimator
import com.syncaudio.app.synchronization.RtpAudioPacket
import com.syncaudio.app.synchronization.SynchronizationEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SyncAudioCoreTests {

    @Test
    fun `clock sync estimator computes accurate offset and rtt`() {
        val estimator = ClockSyncEstimator()
        // Receiver clock lags Master by +50ms; 10ms one-way flight time (20ms RTT)
        val t1 = 1_000_000_000L
        val t2 = 1_060_000_000L // +50ms offset + 10ms transit
        val t3 = 1_062_000_000L // 2ms master processing
        val t4 = 1_022_000_000L // +10ms return transit

        val sample = estimator.recordExchange(t1, t2, t3, t4)
        assertEquals(20_000_000L, sample.rttNs)
        assertEquals(50_000_000L, sample.offsetNs)
        assertEquals(20.0, estimator.smoothedRttMs(), 0.01)
    }

    @Test
    fun `jitter estimator tracks arrival variance`() {
        val jitter = JitterEstimator()
        assertEquals(0.0, jitter.update(10_000_000L, 12_000_000L), 0.01)
        val afterSpike = jitter.update(20_000_000L, 38_000_000L)
        assertTrue("Expected positive jitter after spike, got $afterSpike", afterSpike > 0.5)
    }

    @Test
    fun `rtp audio packet round-trips and rejects invalid magic bytes`() {
        val payload = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        val original = RtpAudioPacket(
            sequenceNumber = 42L,
            sampleRate = 48_000,
            channels = 2,
            presentationTimeNs = 987_654_321_000L,
            flags = RtpAudioPacket.FLAG_SILENCE,
            payload = payload
        )
        val encoded = original.encode()
        val decoded = RtpAudioPacket.decode(encoded)
        assertNotNull(decoded)
        assertEquals(original, decoded)

        encoded[0] = 0x00
        assertNull(RtpAudioPacket.decode(encoded))
    }

    @Test
    fun `adaptive jitter buffer reorders packets and tracks loss`() {
        val buffer = AdaptiveJitterBuffer(minTargetMs = 30, maxTargetMs = 200, initialTargetMs = 40)
        val now = 1_000_000_000L
        val pkt2 = RtpAudioPacket(2L, 48_000, 2, now + 10_000_000L, 0, ByteArray(16))
        val pkt4 = RtpAudioPacket(4L, 48_000, 2, now + 30_000_000L, 0, ByteArray(16))

        assertTrue(buffer.offer(pkt4, now))
        assertTrue(buffer.offer(pkt2, now))

        val firstOut = buffer.pollReady(now + 10_000_000L)
        assertEquals(2L, firstOut?.sequenceNumber)

        val secondOut = buffer.pollReady(now + 35_000_000L)
        assertEquals(4L, secondOut?.sequenceNumber)
        assertTrue("Expected packet loss > 0 for missing seq 3", buffer.packetLossPercent() > 0.0)
    }

    @Test
    fun `pcm scaling applies zero gain silence and half gain attenuation`() {
        val input = byteArrayOf(0x00, 0x40, 0x00, 0xC0.toByte()) // +16384, -16384
        val halved = NetworkAudioBackend.scalePcm16(input, 0, input.size, 0.5f)
        assertArrayEquals(byteArrayOf(0x00, 0x20, 0x00, 0xE0.toByte()), halved)

        val silentDb = NetworkAudioBackend.computeRmsDbfs(ByteArray(64), 64)
        assertEquals(-96f, silentDb, 0.01f)
    }

    @Test
    fun `qr pairing uri parses valid links and rejects bad schemes`() {
        val valid = PairingInfo.parseQrUri("syncaudio://pair?host=192.168.1.42&port=48720&audioPort=48721&pin=123456&name=Studio")
        assertNotNull(valid)
        assertEquals("192.168.1.42", valid?.hostIp)
        assertEquals("123456", valid?.pin)
        assertEquals("Studio", valid?.masterName)

        assertNull(PairingInfo.parseQrUri("https://example.com/pair?pin=123456"))
    }

    @Test
    fun `permission helper scopes bluetooth permissions by api level`() {
        val legacy = PermissionHelper.requiredBluetoothPermissions(sdkInt = 29)
        assertTrue(legacy.contains(android.Manifest.permission.ACCESS_FINE_LOCATION))

        val modern = PermissionHelper.requiredBluetoothPermissions(sdkInt = 33)
        assertTrue(modern.contains(android.Manifest.permission.BLUETOOTH_SCAN))
        assertTrue(modern.contains(android.Manifest.permission.BLUETOOTH_CONNECT))
    }

    @Test
    fun `synchronization engine never invents metrics when idle`() {
        val engine = SynchronizationEngine()
        engine.updateFromReceivers(BackendType.WIFI_NETWORK, emptyList(), 80, false)
        assertNull(engine.snapshot.value.averageRttMs)
        assertNull(engine.snapshot.value.averageJitterMs)
        assertEquals("Idle", engine.snapshot.value.qualityLabel)

        val liveRx = ReceiverDevice(
            id = "rx_1",
            originalName = "Pixel Rx",
            backend = BackendType.WIFI_NETWORK,
            connectionState = ReceiverConnectionState.STREAMING,
            slotNumber = 1,
            rttMs = 12.0,
            clockOffsetMs = -1.5,
            jitterMs = 2.4,
            packetLossPercent = 0.0,
            bufferFillMs = 78.0
        )
        engine.updateFromReceivers(BackendType.WIFI_NETWORK, listOf(liveRx), 80, true)
        assertEquals(12.0, engine.snapshot.value.averageRttMs ?: -1.0, 0.01)
        assertEquals("Tight Lock (LAN)", engine.snapshot.value.qualityLabel)
    }

    @Test
    fun `calibration tone generator writes valid riff wave file`() {
        val tmp = File.createTempFile("syncaudio_test", ".wav")
        try {
            CalibrationToneGenerator.writeCalibrationWav(tmp, sampleRate = 48_000, channels = 2, durationSeconds = 1)
            val bytes = tmp.readBytes()
            assertTrue(bytes.size == 44 + 48_000 * 2 * 2)
            assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
            assertEquals("WAVE", String(bytes, 8, 4, Charsets.US_ASCII))
        } finally {
            tmp.delete()
        }
    }
}
