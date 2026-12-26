package com.syncaudio.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SavedReceiverEntity::class,
        TrackEntity::class,
        SyncLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SyncAudioDatabase : RoomDatabase() {
    abstract fun savedReceiverDao(): SavedReceiverDao
    abstract fun trackDao(): TrackDao
    abstract fun syncLogDao(): SyncLogDao

    companion object {
        @Volatile
        private var instance: SyncAudioDatabase? = null

        fun getInstance(context: Context): SyncAudioDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SyncAudioDatabase::class.java,
                    "syncaudio.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
