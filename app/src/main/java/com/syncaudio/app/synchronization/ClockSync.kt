package com.syncaudio.app.synchronization

import android.os.SystemClock

/**
 * Monotonic high-resolution clock source used for timestamping audio frames and
 * NTP-style clock offset estimation across devices.
 */
interface TimeSource {
    fun nowNs(): Long
}

class SystemElapsedTimeSource : TimeSource {
    override fun nowNs(): Long = SystemClock.elapsedRealtimeNanos()
}

data class ClockSyncSample(
    val rttNs: Long,
    val offsetNs: Long,
    val measuredAtNs: Long
)

/**
 * Calculates clock offset and round-trip latency using the 4-timestamp NTP exchange:
 * t1 = receiver send time
 * t2 = master receive time
 * t3 = master send time
 * t4 = receiver receive time
 */
class ClockSyncEstimator(
    private val maxSamples: Int = 12
) {
    private val samples = ArrayDeque<ClockSyncSample>()

    @Synchronized
    fun recordExchange(t1Ns: Long, t2Ns: Long, t3Ns: Long, t4Ns: Long): ClockSyncSample {
        val rttNs = ((t4Ns - t1Ns) - (t3Ns - t2Ns)).coerceAtLeast(0L)
        val offsetNs = ((t2Ns - t1Ns) + (t3Ns - t4Ns)) / 2L
        val sample = ClockSyncSample(rttNs = rttNs, offsetNs = offsetNs, measuredAtNs = t4Ns)

        if (samples.size >= maxSamples) {
            samples.removeFirst()
        }
        samples.addLast(sample)
        return sample
    }

    /**
     * Returns the median offset of the lowest-RTT half of recent samples to reject network spikes.
     */
    @Synchronized
    fun estimatedOffsetNs(): Long {
        if (samples.isEmpty()) return 0L
        val sortedByRtt = samples.sortedBy { it.rttNs }
        val bestHalf = sortedByRtt.take(((sortedByRtt.size + 1) / 2).coerceAtLeast(1))
        val offsets = bestHalf.map { it.offsetNs }.sorted()
        return offsets[offsets.size / 2]
    }

    @Synchronized
    fun smoothedRttMs(): Double {
        if (samples.isEmpty()) return 0.0
        val minRtt = samples.sortedBy { it.rttNs }.take(((samples.size + 1) / 2).coerceAtLeast(1))
        return minRtt.map { it.rttNs }.average() / 1_000_000.0
    }

    @Synchronized
    fun reset() {
        samples.clear()
    }
}

/**
 * Computes packet arrival jitter using RFC 3550 smoothed interarrival variance.
 */
class JitterEstimator {
    private var jitterNs: Double = 0.0
    private var lastTransitNs: Long? = null

    @Synchronized
    fun update(packetTimestampNs: Long, arrivalLocalNs: Long): Double {
        val transit = arrivalLocalNs - packetTimestampNs
        val previous = lastTransitNs
        if (previous != null) {
            val delta = kotlin.math.abs(transit - previous).toDouble()
            jitterNs += (delta - jitterNs) / 16.0
        }
        lastTransitNs = transit
        return jitterNs / 1_000_000.0
    }

    @Synchronized
    fun currentJitterMs(): Double = jitterNs / 1_000_000.0

    @Synchronized
    fun reset() {
        jitterNs = 0.0
        lastTransitNs = null
    }
}
