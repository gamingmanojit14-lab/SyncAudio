package com.syncaudio.app.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.syncaudio.app.core.BackendType
import com.syncaudio.app.core.CapabilityReport

class BluetoothCapabilityInspector(private val context: Context) {

    fun inspect(): CapabilityReport {
        val btManager = context.getSystemService(BluetoothManager::class.java)
        val adapter: BluetoothAdapter? = btManager?.adapter
        val pm = context.packageManager

        val hasBtHardware = adapter != null && pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
        val isBtEnabled = runCatching { adapter?.isEnabled == true }.getOrDefault(false)
        val isLeSupported = hasBtHardware && pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)

        val isLeAudioSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && adapter != null) {
            runCatching {
                adapter.isLeAudioSupported == BluetoothStatusCodes.FEATURE_SUPPORTED
            }.getOrDefault(false)
        } else {
            false
        }

        val isBroadcastSourceSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && adapter != null) {
            runCatching {
                adapter.isLeAudioBroadcastSourceSupported == BluetoothStatusCodes.FEATURE_SUPPORTED
            }.getOrDefault(false)
        } else {
            false
        }

        val isBroadcastAssistantSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && adapter != null) {
            runCatching {
                adapter.isLeAudioBroadcastAssistantSupported == BluetoothStatusCodes.FEATURE_SUPPORTED
            }.getOrDefault(false)
        } else {
            false
        }

        val isWifiAvailable = isWifiConnected()
        val isCaptureSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        val limitations = mutableListOf<String>()
        if (!hasBtHardware) {
            limitations.add("No Bluetooth radio detected on this device/environment.")
        } else if (!isBtEnabled) {
            limitations.add("Bluetooth is currently turned off.")
        }
        limitations.add(
            "Standard Android phones cannot stream independent Bluetooth Classic A2DP audio to 10 earbuds simultaneously."
        )
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            limitations.add(
                "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) lacks LE Audio / Auracast public APIs (requires Android 13+)."
            )
        } else if (!isBroadcastSourceSupported) {
            limitations.add(
                "This device's Bluetooth controller does not report Auracast LE Audio Broadcast Source support."
            )
        } else {
            limitations.add(
                "Starting an Auracast broadcast programmatically requires @SystemApi / BLUETOOTH_PRIVILEGED on stock Android; launch System Audio Sharing settings instead."
            )
        }
        limitations.add(
            "AudioPlaybackCapture (Android 10+) only captures eligible third-party apps that allow capture; DRM/protected audio is blocked."
        )

        val recommended = when {
            isWifiAvailable -> BackendType.WIFI_NETWORK
            isBroadcastSourceSupported -> BackendType.AURACAST
            hasBtHardware && isBtEnabled -> BackendType.BLUETOOTH_CLASSIC
            else -> BackendType.WIFI_NETWORK
        }

        return CapabilityReport(
            androidApiLevel = Build.VERSION.SDK_INT,
            androidVersionName = Build.VERSION.RELEASE ?: "Unknown",
            hasBluetoothHardware = hasBtHardware,
            isBluetoothEnabled = isBtEnabled,
            isLeSupported = isLeSupported,
            isLeAudioSupported = isLeAudioSupported,
            isLeAudioBroadcastSourceSupported = isBroadcastSourceSupported,
            isLeAudioBroadcastAssistantSupported = isBroadcastAssistantSupported,
            isPublicAuracastControlAvailable = false, // @SystemApi only on stock Android
            isA2dpHardwareAvailable = hasBtHardware,
            isAudioPlaybackCaptureSupported = isCaptureSupported,
            isWifiAvailable = isWifiAvailable,
            recommendedBackend = recommended,
            limitationSummary = limitations
        )
    }

    private fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}
