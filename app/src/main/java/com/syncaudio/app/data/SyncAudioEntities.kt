package com.syncaudio.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_receivers")
data class SavedReceiverEntity(
    @PrimaryKey val id: String,
    val originalName: String,
    val customAlias: String? = null,
    val addressOrHost: String? = null,
    val backendName: String,
    val slotNumber: Int? = null,
    val savedVolume: Float = 1.0f,
    val isMuted: Boolean = false,
    val autoReconnect: Boolean = true,
    val lastSeenMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlist_tracks")
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val uriString: String,
    val durationMs: Long = 0L,
    val isCalibrationTone: Boolean = false,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "sync_logs")
data class SyncLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val backendName: String,
    val connectedCount: Int,
    val avgRttMs: Double?,
    val avgJitterMs: Double?,
    val packetLossPercent: Double?,
    val note: String
)
