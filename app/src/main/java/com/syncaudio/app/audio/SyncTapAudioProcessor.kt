package com.syncaudio.app.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.syncaudio.app.synchronization.SystemElapsedTimeSource
import com.syncaudio.app.synchronization.TimeSource
import java.nio.ByteBuffer

/**
 * Media3 AudioProcessor tap that passes decoded 16-bit PCM audio untouched to local playback
 * while forwarding timestamped copies into the active multi-device transmission callback.
 */
@OptIn(UnstableApi::class)
class SyncTapAudioProcessor(
    private val timeSource: TimeSource = SystemElapsedTimeSource(),
    private val onPcmFrame: (data: ByteArray, length: Int, sampleRate: Int, channels: Int, ptsNs: Long) -> Unit
) : BaseAudioProcessor() {

    private var scratch = ByteArray(4096)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val readPos = inputBuffer.position()
        outputBuffer.put(inputBuffer)
        outputBuffer.flip()

        if (scratch.size < remaining) {
            scratch = ByteArray(remaining)
        }
        val dup = inputBuffer.duplicate()
        dup.position(readPos)
        dup.limit(readPos + remaining)
        dup.get(scratch, 0, remaining)

        // Schedule frames slightly ahead (+80ms) so Wi-Fi receivers can align on Master clock.
        val scheduledPtsNs = timeSource.nowNs() + 80_000_000L
        onPcmFrame(
            scratch,
            remaining,
            inputAudioFormat.sampleRate,
            inputAudioFormat.channelCount,
            scheduledPtsNs
        )
    }
}
