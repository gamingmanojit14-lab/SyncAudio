package com.syncaudio.app.audio

import android.content.Context
import android.net.Uri
import com.syncaudio.app.core.DEFAULT_CHANNELS
import com.syncaudio.app.core.DEFAULT_SAMPLE_RATE
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Generates a real 48 kHz 16-bit stereo PCM WAV diagnostic track in app cache:
 * crisp transient sync clicks every 2 seconds paired with warm low-level A-major pad tones.
 * Lets engineers verify acoustic phase alignment across multiple speakers/phones immediately.
 */
object CalibrationToneGenerator {

    private const val FILE_NAME = "syncaudio_calibration_48k.wav"
    private const val DURATION_SECONDS = 12

    fun ensureCalibrationWav(context: Context): Uri {
        val file = File(context.cacheDir, FILE_NAME)
        if (file.exists() && file.length() > 44L) {
            return Uri.fromFile(file)
        }
        writeCalibrationWav(file, DEFAULT_SAMPLE_RATE, DEFAULT_CHANNELS, DURATION_SECONDS)
        return Uri.fromFile(file)
    }

    fun writeCalibrationWav(
        targetFile: File,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
        channels: Int = DEFAULT_CHANNELS,
        durationSeconds: Int = DURATION_SECONDS
    ) {
        val totalFrames = sampleRate * durationSeconds
        val dataBytes = totalFrames * channels * 2

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataBytes)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(sampleRate * channels * 2)
            putShort((channels * 2).toShort())
            putShort(16) // bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataBytes)
        }.array()

        FileOutputStream(targetFile).use { out ->
            out.write(header)
            val chunkFrames = 2048
            val buf = ByteBuffer.allocate(chunkFrames * channels * 2).order(ByteOrder.LITTLE_ENDIAN)
            var frameIndex = 0
            while (frameIndex < totalFrames) {
                val count = minOf(chunkFrames, totalFrames - frameIndex)
                buf.clear()
                for (i in 0 until count) {
                    val n = frameIndex + i
                    val t = n.toDouble() / sampleRate.toDouble()
                    val beatPos = t % 2.0
                    // Short 1 kHz alignment click on every 2-second boundary for ear/mic phase check
                    val click = if (beatPos < 0.04) {
                        0.55 * exp(-beatPos * 95.0) * sin(2.0 * PI * 1000.0 * beatPos)
                    } else 0.0
                    // Warm harmonic reference pad (220 Hz + 330 Hz + 440 Hz)
                    val pad = 0.10 * sin(2.0 * PI * 220.0 * t) +
                        0.06 * sin(2.0 * PI * 329.63 * t) +
                        0.05 * sin(2.0 * PI * 440.0 * t)
                    val env = when {
                        t < 0.15 -> t / 0.15
                        t > durationSeconds - 0.15 -> (durationSeconds - t) / 0.15
                        else -> 1.0
                    }
                    val sampleL = ((click + pad) * env).coerceIn(-0.95, 0.95)
                    val sampleR = ((click + pad * 0.96) * env).coerceIn(-0.95, 0.95)
                    val pcmL = (sampleL * Short.MAX_VALUE).toInt().toShort()
                    val pcmR = (sampleR * Short.MAX_VALUE).toInt().toShort()
                    buf.putShort(pcmL)
                    if (channels >= 2) {
                        buf.putShort(pcmR)
                    }
                }
                out.write(buf.array(), 0, count * channels * 2)
                frameIndex += count
            }
        }
    }
}
