package com.syncaudio.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedReceiverDao {
    @Query("SELECT * FROM saved_receivers ORDER BY CASE WHEN slotNumber IS NULL THEN 999 ELSE slotNumber END ASC, lastSeenMs DESC")
    fun observeAll(): Flow<List<SavedReceiverEntity>>

    @Query("SELECT * FROM saved_receivers WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): SavedReceiverEntity?

    @Query("SELECT slotNumber FROM saved_receivers WHERE slotNumber IS NOT NULL")
    suspend fun getAssignedSlots(): List<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SavedReceiverEntity)

    @Query("UPDATE saved_receivers SET customAlias = :alias WHERE id = :id")
    suspend fun updateAlias(id: String, alias: String?)

    @Query("UPDATE saved_receivers SET slotNumber = NULL WHERE slotNumber = :slot")
    suspend fun clearSlot(slot: Int)

    @Query("UPDATE saved_receivers SET slotNumber = :slot WHERE id = :id")
    suspend fun assignSlot(id: String, slot: Int?)

    @Query("UPDATE saved_receivers SET savedVolume = :volume WHERE id = :id")
    suspend fun updateVolume(id: String, volume: Float)

    @Query("UPDATE saved_receivers SET isMuted = :muted WHERE id = :id")
    suspend fun updateMuted(id: String, muted: Boolean)

    @Query("DELETE FROM saved_receivers WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM saved_receivers")
    suspend fun deleteAll()
}

@Dao
interface TrackDao {
    @Query("SELECT * FROM playlist_tracks ORDER BY isCalibrationTone DESC, addedAtMs ASC")
    fun observeAll(): Flow<List<TrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM playlist_tracks WHERE isCalibrationTone = 0")
    suspend fun clearUserTracks()
}

@Dao
interface SyncLogDao {
    @Query("SELECT * FROM sync_logs ORDER BY timestampMs DESC LIMIT 50")
    fun observeRecent(): Flow<List<SyncLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: SyncLogEntity)

    @Query("DELETE FROM sync_logs")
    suspend fun clearAll()
}
