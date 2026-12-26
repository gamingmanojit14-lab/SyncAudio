package com.syncaudio.app.data

import com.syncaudio.app.core.BackendType
import com.syncaudio.app.core.MAX_RECEIVER_SLOTS
import com.syncaudio.app.core.ReceiverDevice
import com.syncaudio.app.core.TrackItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SyncAudioRepository(
    private val receiverDao: SavedReceiverDao,
    private val trackDao: TrackDao,
    private val syncLogDao: SyncLogDao
) {
    val savedReceivers: Flow<List<SavedReceiverEntity>> = receiverDao.observeAll()

    val playlistTracks: Flow<List<TrackItem>> = trackDao.observeAll().map { entities ->
        entities.map { entity ->
            TrackItem(
                id = entity.id,
                title = entity.title,
                artist = entity.artist,
                uriString = entity.uriString,
                durationMs = entity.durationMs,
                isCalibrationTone = entity.isCalibrationTone,
                addedAtMs = entity.addedAtMs
            )
        }
    }

    val recentSyncLogs: Flow<List<SyncLogEntity>> = syncLogDao.observeRecent()

    suspend fun rememberReceiver(device: ReceiverDevice): Int? {
        val existing = receiverDao.findById(device.id)
        val slot = existing?.slotNumber ?: device.slotNumber ?: findNextAvailableSlot()
        receiverDao.upsert(
            SavedReceiverEntity(
                id = device.id,
                originalName = device.originalName,
                customAlias = existing?.customAlias ?: device.customAlias,
                addressOrHost = device.addressOrHost ?: existing?.addressOrHost,
                backendName = device.backend.name,
                slotNumber = slot,
                savedVolume = existing?.savedVolume ?: device.volume,
                isMuted = existing?.isMuted ?: device.isMuted,
                autoReconnect = existing?.autoReconnect ?: true,
                lastSeenMs = System.currentTimeMillis()
            )
        )
        return slot
    }

    suspend fun findNextAvailableSlot(): Int? {
        val used = receiverDao.getAssignedSlots().toSet()
        return (1..MAX_RECEIVER_SLOTS).firstOrNull { it !in used }
    }

    suspend fun assignSlot(deviceId: String, slotNumber: Int?): Boolean {
        if (slotNumber != null && slotNumber !in 1..MAX_RECEIVER_SLOTS) return false
        if (slotNumber != null) {
            receiverDao.clearSlot(slotNumber)
        }
        receiverDao.assignSlot(deviceId, slotNumber)
        return true
    }

    suspend fun renameReceiver(deviceId: String, alias: String?) {
        receiverDao.updateAlias(deviceId, alias?.trim()?.takeIf { it.isNotBlank() })
    }

    suspend fun updateReceiverVolume(deviceId: String, volume: Float) {
        receiverDao.updateVolume(deviceId, volume.coerceIn(0f, 1f))
    }

    suspend fun updateReceiverMuted(deviceId: String, muted: Boolean) {
        receiverDao.updateMuted(deviceId, muted)
    }

    suspend fun removeReceiver(deviceId: String) {
        receiverDao.deleteById(deviceId)
    }

    suspend fun clearAllReceivers() {
        receiverDao.deleteAll()
    }

    suspend fun addTrack(track: TrackItem) {
        trackDao.upsert(
            TrackEntity(
                id = track.id,
                title = track.title,
                artist = track.artist,
                uriString = track.uriString,
                durationMs = track.durationMs,
                isCalibrationTone = track.isCalibrationTone,
                addedAtMs = track.addedAtMs
            )
        )
    }

    suspend fun removeTrack(trackId: String) {
        trackDao.deleteById(trackId)
    }

    suspend fun recordSyncLog(
        backend: BackendType,
        connectedCount: Int,
        avgRttMs: Double?,
        avgJitterMs: Double?,
        packetLossPercent: Double?,
        note: String
    ) {
        syncLogDao.insert(
            SyncLogEntity(
                timestampMs = System.currentTimeMillis(),
                backendName = backend.name,
                connectedCount = connectedCount,
                avgRttMs = avgRttMs,
                avgJitterMs = avgJitterMs,
                packetLossPercent = packetLossPercent,
                note = note
            )
        )
    }

    suspend fun clearSyncLogs() {
        syncLogDao.clearAll()
    }
}
