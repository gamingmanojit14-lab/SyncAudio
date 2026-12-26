package com.syncaudio.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.syncaudio.app.core.BackendType
import com.syncaudio.app.core.DEFAULT_SAMPLE_RATE
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.syncAudioDataStore: DataStore<Preferences> by preferencesDataStore(name = "syncaudio_prefs")

data class UserPreferences(
    val onboardingComplete: Boolean = false,
    val preferredBackend: BackendType = BackendType.AUTO,
    val targetBufferMs: Int = 80,
    val sampleRate: Int = DEFAULT_SAMPLE_RATE,
    val masterVolume: Float = 0.85f,
    val autoStartNsd: Boolean = true,
    val autoReconnectReceivers: Boolean = true,
    val deviceDisplayName: String = "SyncAudio Device",
    val broadcastName: String = "SyncAudio Broadcast",
    val lastPairingPin: String = ""
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        val PREFERRED_BACKEND = stringPreferencesKey("preferred_backend")
        val TARGET_BUFFER_MS = intPreferencesKey("target_buffer_ms")
        val SAMPLE_RATE = intPreferencesKey("sample_rate")
        val MASTER_VOLUME = floatPreferencesKey("master_volume")
        val AUTO_START_NSD = booleanPreferencesKey("auto_start_nsd")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val BROADCAST_NAME = stringPreferencesKey("broadcast_name")
        val LAST_PIN = stringPreferencesKey("last_pin")
    }

    val preferences: Flow<UserPreferences> = context.syncAudioDataStore.data.map { prefs ->
        val backend = prefs[Keys.PREFERRED_BACKEND]
            ?.let { raw -> BackendType.entries.firstOrNull { it.name == raw } }
            ?: BackendType.AUTO
        UserPreferences(
            onboardingComplete = prefs[Keys.ONBOARDING_COMPLETE] ?: false,
            preferredBackend = backend,
            targetBufferMs = (prefs[Keys.TARGET_BUFFER_MS] ?: 80).coerceIn(35, 250),
            sampleRate = prefs[Keys.SAMPLE_RATE] ?: DEFAULT_SAMPLE_RATE,
            masterVolume = (prefs[Keys.MASTER_VOLUME] ?: 0.85f).coerceIn(0f, 1f),
            autoStartNsd = prefs[Keys.AUTO_START_NSD] ?: true,
            autoReconnectReceivers = prefs[Keys.AUTO_RECONNECT] ?: true,
            deviceDisplayName = prefs[Keys.DEVICE_NAME] ?: android.os.Build.MODEL.ifBlank { "SyncAudio Device" },
            broadcastName = prefs[Keys.BROADCAST_NAME] ?: "SyncAudio Broadcast",
            lastPairingPin = prefs[Keys.LAST_PIN] ?: ""
        )
    }

    suspend fun setOnboardingComplete(complete: Boolean) {
        context.syncAudioDataStore.edit { it[Keys.ONBOARDING_COMPLETE] = complete }
    }

    suspend fun setPreferredBackend(backend: BackendType) {
        context.syncAudioDataStore.edit { it[Keys.PREFERRED_BACKEND] = backend.name }
    }

    suspend fun setTargetBufferMs(bufferMs: Int) {
        context.syncAudioDataStore.edit { it[Keys.TARGET_BUFFER_MS] = bufferMs.coerceIn(35, 250) }
    }

    suspend fun setSampleRate(sampleRate: Int) {
        context.syncAudioDataStore.edit { it[Keys.SAMPLE_RATE] = sampleRate }
    }

    suspend fun setMasterVolume(volume: Float) {
        context.syncAudioDataStore.edit { it[Keys.MASTER_VOLUME] = volume.coerceIn(0f, 1f) }
    }

    suspend fun setAutoStartNsd(enabled: Boolean) {
        context.syncAudioDataStore.edit { it[Keys.AUTO_START_NSD] = enabled }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.syncAudioDataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
    }

    suspend fun setBroadcastName(name: String) {
        context.syncAudioDataStore.edit { it[Keys.BROADCAST_NAME] = name.trim().ifBlank { "SyncAudio Broadcast" } }
    }

    suspend fun setDeviceDisplayName(name: String) {
        context.syncAudioDataStore.edit { it[Keys.DEVICE_NAME] = name.trim().ifBlank { "SyncAudio Device" } }
    }

    suspend fun setLastPin(pin: String) {
        context.syncAudioDataStore.edit { it[Keys.LAST_PIN] = pin }
    }
}
