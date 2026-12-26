package com.syncaudio.app.synchronization

import java.util.TreeMap

/**
 * Timestamp-ordered adaptive jitter buffer for synchronized Wi-Fi audio receivers.
 * Reorders out-of-order UDP packets, drops late frames beyond threshold, tracks packet loss,
 * and adjusts target buffer depth dynamically from measured jitter.
 */
class AdaptiveJitterBuffer(
    private val minTargetMs: Int = 35,
    private val maxTargetMs: Int = 250,
    private val initialTargetMs: Int = 80
) {
    private val packets = TreeMap<Long, RtpAudioPacket>()
    private var targetDepthMs: Int = initialTargetMs.coerceIn(minTargetMs, maxTargetMs)
    private var expectedSeq: Long? = null
    private var totalReceived: Long = 0L
    private var totalLost: Long = 0L
    private var totalLateDropped: Long = 0L

    @Synchronized
    fun offer(packet: RtpAudioPacket, masterNowNs: Long): Boolean {
        val currentExpected = expectedSeq
        if (currentExpected != null && packet.sequenceNumber < currentExpected) {
            totalLateDropped++
            return false
        }

        // Drop packets far in the past compared to Master presentation timeline.
        val latenessMs = (masterNowNs - packet.presentationTimeNs) / 1_000_000L
        if (latenessMs > targetDepthMs + 120L) {
            totalLateDropped++
            return false
        }

        if (!packets.containsKey(packet.sequenceNumber)) {
            packets[packet.sequenceNumber] = packet
            totalReceived++
        }

        // Cap buffer size to prevent unbounded memory growth during stalls.
        while (packets.size > 160) {
            packets.pollFirstEntry()
            totalLost++
        }
        return true
    }

    @Synchronized
    fun pollReady(masterNowNs: Long): RtpAudioPacket? {
        val firstEntry = packets.firstEntry() ?: return null
        val packet = firstEntry.value
        val scheduledLocalDelayMs = (packet.presentationTimeNs - masterNowNs) / 1_000_000L

        // Hold packet until its scheduled playout window opens.
        if (scheduledLocalDelayMs > 6L && bufferedDurationMs() < targetDepthMs) {
            return null
        }

        packets.pollFirstEntry()
        val exp = expectedSeq
        if (exp != null && packet.sequenceNumber > exp) {
            totalLost += (packet.sequenceNumber - exp)
        }
        expectedSeq = packet.sequenceNumber + 1L
        return packet
    }

    @Synchronized
    fun updateTargetFromJitter(jitterMs: Double, baseBufferMs: Int) {
        val adaptive = (baseBufferMs + (jitterMs * 3.0)).toInt()
        targetDepthMs = adaptive.coerceIn(minTargetMs, maxTargetMs)
    }

    @Synchronized
    fun targetDepthMs(): Int = targetDepthMs

    @Synchronized
    fun bufferedDurationMs(): Double {
        if (packets.size < 2) {
            val first = packets.firstEntry()?.value ?: return 0.0
            val bytesPerSec = (first.sampleRate * first.channels * 2).toDouble()
            return if (bytesPerSec > 0) (first.payload.size / bytesPerSec) * 1000.0 else 0.0
        }
        val firstPts = packets.firstEntry()?.value?.presentationTimeNs ?: return 0.0
        val lastPts = packets.lastEntry()?.value?.presentationTimeNs ?: return 0.0
        return ((lastPts - firstPts) / 1_000_000.0).coerceAtLeast(0.0)
    }

    @Synchronized
    fun packetLossPercent(): Double {
        val total = totalReceived + totalLost
        if (total == 0L) return 0.0
        return (totalLost.toDouble() / total.toDouble()) * 100.0
    }

    @Synchronized
    fun size(): Int = packets.size

    @Synchronized
    fun lateDroppedCount(): Long = totalLateDropped

    @Synchronized
    fun reset() {
        packets.clear()
        expectedSeq = null
        totalReceived = 0L
        totalLost = 0L
        totalLateDropped = 0L
        targetDepthMs = initialTargetMs.coerceIn(minTargetMs, maxTargetMs)
    }
}
