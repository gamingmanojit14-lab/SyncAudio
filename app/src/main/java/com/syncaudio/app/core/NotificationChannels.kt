package com.syncaudio.app.core

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.example.R

object NotificationChannels {
    const val CHANNEL_PLAYBACK = "syncaudio_playback"
    const val CHANNEL_CAPTURE = "syncaudio_capture"
    const val CHANNEL_RECEIVER = "syncaudio_receiver"

    fun ensureCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val channels = listOf(
            NotificationChannel(
                CHANNEL_PLAYBACK,
                context.getString(R.string.notification_channel_playback),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_playback_desc)
            },
            NotificationChannel(
                CHANNEL_CAPTURE,
                context.getString(R.string.notification_channel_capture),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_capture_desc)
            },
            NotificationChannel(
                CHANNEL_RECEIVER,
                context.getString(R.string.notification_channel_receiver),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_receiver_desc)
            }
        )
        manager.createNotificationChannels(channels)
    }
}
