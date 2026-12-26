package com.syncaudio.app.audio

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.syncaudio.app.SyncAudioApplication
import com.syncaudio.app.core.DEFAULT_CHANNELS
import com.syncaudio.app.core.DEFAULT_SAMPLE_RATE
import com.syncaudio.app.core.NotificationChannels
import com.syncaudio.app.core.PermissionHelper
import com.syncaudio.app.network.NetworkAudioBackend
import com.syncaudio.app.synchronization.SystemElapsedTimeSource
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

data class PlaybackCaptureStatus(
    val isCapturing: Boolean = false,
    val signalRmsDbfs: Float = -96f,
    val detectedSilenceWarning: Boolean = false,
    val message: String = "Inactive. Requires MediaProjection consent & eligible source apps."
)

/**
 * Android 10+ AudioPlaybackCapture foreground service.
 * Strictly obeys Android capture policies (USAGE_MEDIA / USAGE_GAME only) and never bypasses DRM.
 */
class AudioCaptureService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaProjection: MediaProjection? = null
    private var audioRecord: AudioRecord? = null
    private var captureJob: Job? = null
    private val timeSource = SystemElapsedTimeSource()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopCapture()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            _captureStatus.value = PlaybackCaptureStatus(
                isCapturing = false,
                message = "AudioPlaybackCapture requires Android 10 (API 29) or newer."
            )
            stopSelf()
            return START_NOT_STICKY
        }

        if (!PermissionHelper.hasRecordAudioPermission(this)) {
            _captureStatus.value = PlaybackCaptureStatus(
                isCapturing = false,
                message = "RECORD_AUDIO permission is required before starting playback capture."
            )
            stopSelf()
            return START_NOT_STICKY
        }

        NotificationChannels.ensureCreated(this)
        val notification = buildNotification()
        startForeground(
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        )

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            _captureStatus.value = PlaybackCaptureStatus(
                isCapturing = false,
                message = "MediaProjection consent was cancelled or denied."
            )
            stopSelf()
            return START_NOT_STICKY
        }

        startCapture(resultCode, resultData)
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startCapture(resultCode: Int, data: Intent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        stopCapture()

        val projectionManager = getSystemService(MediaProjectionManager::class.java) ?: return
        val projection = projectionManager.getMediaProjection(resultCode, data) ?: return
        mediaProjection = projection

        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopCapture()
                stopSelf()
            }
        }, null)

        val config = AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(DEFAULT_SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
            .build()

        val minBuf = AudioRecord.getMinBufferSize(
            DEFAULT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val record = runCatching {
            AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(minBuf * 2)
                .setAudioPlaybackCaptureConfig(config)
                .build()
        }.getOrElse { err ->
            _captureStatus.value = PlaybackCaptureStatus(
                isCapturing = false,
                message = "Capture initialization failed: ${err.localizedMessage}"
            )
            stopSelf()
            return
        }

        audioRecord = record
        val container = (application as SyncAudioApplication).container

        runCatching { record.startRecording() }.onFailure { err ->
            _captureStatus.value = PlaybackCaptureStatus(
                isCapturing = false,
                message = "AudioRecord failed to start: ${err.localizedMessage}"
            )
            stopCapture()
            stopSelf()
            return
        }

        _captureStatus.value = PlaybackCaptureStatus(
            isCapturing = true,
            message = "Capturing eligible USAGE_MEDIA / USAGE_GAME audio"
        )

        captureJob = scope.launch {
            val buffer = ByteArray(1920 * 2) // ~20ms stereo @ 48kHz
            var silentChunks = 0
            while (isActive && record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                val read = record.read(buffer, 0, buffer.size)
                if (read > 0) {
                    val dbfs = NetworkAudioBackend.computeRmsDbfs(buffer, read)
                    silentChunks = if (dbfs < -70f) silentChunks + 1 else 0
                    val warnSilence = silentChunks > 120 // ~2.5s continuous silence
                    _captureStatus.value = PlaybackCaptureStatus(
                        isCapturing = true,
                        signalRmsDbfs = dbfs,
                        detectedSilenceWarning = warnSilence,
                        message = if (warnSilence) {
                            "Only silence detected — source app may disallow capture or nothing is playing."
                        } else {
                            "Capturing eligible app audio (${dbfs.toInt()} dBFS)"
                        }
                    )
                    container.networkAudioBackend.pushPcmFrame(
                        pcmData = buffer,
                        length = read,
                        sampleRate = DEFAULT_SAMPLE_RATE,
                        channels = DEFAULT_CHANNELS,
                        presentationTimeNs = timeSource.nowNs() + 80_000_000L
                    )
                }
            }
        }
    }

    private fun stopCapture() {
        captureJob?.cancel()
        captureJob = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        _captureStatus.value = PlaybackCaptureStatus(
            isCapturing = false,
            message = "Playback capture stopped."
        )
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, AudioCaptureService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, NotificationChannels.CHANNEL_CAPTURE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("SyncAudio Playback Capture")
            .setContentText("Sharing eligible third-party app audio")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopIntent)
            .build()
    }

    override fun onDestroy() {
        stopCapture()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 4022
        const val ACTION_START = "com.syncaudio.app.action.CAPTURE_START"
        const val ACTION_STOP = "com.syncaudio.app.action.CAPTURE_STOP"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        private val _captureStatus = MutableStateFlow(PlaybackCaptureStatus())
        val captureStatus: StateFlow<PlaybackCaptureStatus> = _captureStatus.asStateFlow()

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, AudioCaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(Intent(context, AudioCaptureService::class.java).apply {
                action = ACTION_STOP
            })
        }
    }
}
