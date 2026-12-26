package com.syncaudio.app

import android.app.Application
import android.content.Context
import com.syncaudio.app.bluetooth.AuracastBackend
import com.syncaudio.app.bluetooth.BluetoothBackend
import com.syncaudio.app.bluetooth.BluetoothCapabilityInspector
import com.syncaudio.app.core.NotificationChannels
import com.syncaudio.app.data.PreferencesRepository
import com.syncaudio.app.data.SyncAudioDatabase
import com.syncaudio.app.data.SyncAudioRepository
import com.syncaudio.app.network.NetworkAudioBackend
import com.syncaudio.app.receiver.WifiReceiverEngine
import com.syncaudio.app.synchronization.SynchronizationEngine

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database = SyncAudioDatabase.getInstance(appContext)
    val repository = SyncAudioRepository(
        receiverDao = database.savedReceiverDao(),
        trackDao = database.trackDao(),
        syncLogDao = database.syncLogDao()
    )
    val preferences = PreferencesRepository(appContext)

    val capabilityInspector = BluetoothCapabilityInspector(appContext)
    val bluetoothBackend = BluetoothBackend(appContext, capabilityInspector)
    val auracastBackend = AuracastBackend(appContext, capabilityInspector)
    val networkAudioBackend = NetworkAudioBackend(appContext)
    val wifiReceiverEngine = WifiReceiverEngine(appContext)
    val synchronizationEngine = SynchronizationEngine()
}

class SyncAudioApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensureCreated(this)
        container = AppContainer(this)
    }
}
