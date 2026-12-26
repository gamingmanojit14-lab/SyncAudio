package com.syncaudio.app.receiver

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.syncaudio.app.core.NotificationChannels

/**
 * Foreground service keeping Wi-Fi Receiver AudioTrack streaming alive in the background.
 */
class WifiReceiverService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        NotificationChannels.ensureCreated(this)
        val masterName = intent?.getStringExtra(EXTRA_MASTER_NAME) ?: "SyncAudio Master"
        val notification = buildNotification(masterName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_STICKY
    }

    private fun buildNotification(masterName: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WifiReceiverService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, NotificationChannels.CHANNEL_RECEIVER)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("SyncAudio Receiver Active")
            .setContentText("Receiving synchronized audio from $masterName")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Disconnect", stopIntent)
            .build()
    }

    companion object {
        const val NOTIFICATION_ID = 4021
        const val ACTION_START = "com.syncaudio.app.action.RECEIVER_START"
        const val ACTION_STOP = "com.syncaudio.app.action.RECEIVER_STOP"
        const val EXTRA_MASTER_NAME = "master_name"

        fun start(context: Context, masterName: String) {
            val intent = Intent(context, WifiReceiverService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MASTER_NAME, masterName)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(Intent(context, WifiReceiverService::class.java).apply {
                action = ACTION_STOP
            })
        }
    }
}
