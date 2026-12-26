package com.syncaudio.app.synchronization

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Compact binary RTP-inspired audio frame packet for synchronized Wi-Fi transport.
 *
 * Header layout (24 bytes, big-endian):
 * [0..1]  Magic 0x53 0x41 ("SA")
 * [2]     Protocol version (1)
 * [3]     Channels (1 or 2)
 * [4..7]  Sequence number (UInt32)
 * [8..11] Sample rate Hz (Int32)
 * [12..19] Master presentation timestamp in nanoseconds (Int64)
 * [20..21] Payload length in bytes (UInt16)
 * [22..23] Flags (bit 0 = muted/silence frame)
 */
data class RtpAudioPacket(
    val sequenceNumber: Long,
    val sampleRate: Int,
    val channels: Int,
    val presentationTimeNs: Long,
    val flags: Int = 0,
    val payload: ByteArray
) {
    fun encode(): ByteArray {
        val buffer = ByteBuffer.allocate(HEADER_SIZE + payload.size).order(ByteOrder.BIG_ENDIAN)
        buffer.put(MAGIC_0)
        buffer.put(MAGIC_1)
        buffer.put(VERSION)
        buffer.put(channels.toByte())
        buffer.putInt(sequenceNumber.toInt())
        buffer.putInt(sampleRate)
        buffer.putLong(presentationTimeNs)
        buffer.putShort(payload.size.toShort())
        buffer.putShort(flags.toShort())
        buffer.put(payload)
        return buffer.array()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RtpAudioPacket) return false
        return sequenceNumber == other.sequenceNumber &&
            sampleRate == other.sampleRate &&
            channels == other.channels &&
            presentationTimeNs == other.presentationTimeNs &&
            flags == other.flags &&
            payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        var result = sequenceNumber.hashCode()
        result = 31 * result + sampleRate
        result = 31 * result + channels
        result = 31 * result + presentationTimeNs.hashCode()
        result = 31 * result + flags
        result = 31 * result + payload.contentHashCode()
        return result
    }

    companion object {
        const val HEADER_SIZE = 24
        const val MAGIC_0: Byte = 0x53 // 'S'
        const val MAGIC_1: Byte = 0x41 // 'A'
        const val VERSION: Byte = 1
        const val FLAG_SILENCE = 0x01
        const val MAX_UDP_PAYLOAD = 1200

        fun decode(raw: ByteArray, length: Int = raw.size): RtpAudioPacket? {
            if (length < HEADER_SIZE) return null
            val buffer = ByteBuffer.wrap(raw, 0, length).order(ByteOrder.BIG_ENDIAN)
            if (buffer.get() != MAGIC_0 || buffer.get() != MAGIC_1) return null
            if (buffer.get() != VERSION) return null
            val channels = buffer.get().toInt() and 0xFF
            if (channels !in 1..2) return null
            val seq = buffer.getInt().toLong() and 0xFFFFFFFFL
            val sampleRate = buffer.getInt()
            if (sampleRate <= 0) return null
            val ptsNs = buffer.getLong()
            val payloadLength = buffer.getShort().toInt() and 0xFFFF
            val flags = buffer.getShort().toInt() and 0xFFFF
            if (HEADER_SIZE + payloadLength > length) return null
            val payload = ByteArray(payloadLength)
            buffer.get(payload)
            return RtpAudioPacket(
                sequenceNumber = seq,
                sampleRate = sampleRate,
                channels = channels,
                presentationTimeNs = ptsNs,
                flags = flags,
                payload = payload
            )
        }
    }
}
