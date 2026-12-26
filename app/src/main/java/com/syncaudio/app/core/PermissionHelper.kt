package com.syncaudio.app.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object PermissionHelper {

    fun requiredBluetoothPermissions(sdkInt: Int = Build.VERSION.SDK_INT): List<String> {
        return if (sdkInt >= Build.VERSION_CODES.S) {
            listOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            listOf(
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }

    fun hasBluetoothScanPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            isGranted(context, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            isGranted(context, Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun hasBluetoothConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            isGranted(context, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            true
        }
    }

    fun hasRecordAudioPermission(context: Context): Boolean {
        return isGranted(context, Manifest.permission.RECORD_AUDIO)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
    }

    fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun buildChecklist(context: Context, sdkInt: Int = Build.VERSION.SDK_INT): List<PermissionStatusItem> {
        val items = mutableListOf<PermissionStatusItem>()
        if (sdkInt >= Build.VERSION_CODES.S) {
            items.add(
                PermissionStatusItem(
                    permission = Manifest.permission.BLUETOOTH_SCAN,
                    title = "Nearby Bluetooth Scan",
                    rationale = "Required on Android 12+ to discover nearby Bluetooth audio devices (uses neverForLocation).",
                    isGranted = isGranted(context, Manifest.permission.BLUETOOTH_SCAN),
                    isRequiredForCurrentApi = true,
                    featureGroup = "Bluetooth"
                )
            )
            items.add(
                PermissionStatusItem(
                    permission = Manifest.permission.BLUETOOTH_CONNECT,
                    title = "Bluetooth Device Connect",
                    rationale = "Required on Android 12+ to read paired audio devices, names, and real connection profiles.",
                    isGranted = isGranted(context, Manifest.permission.BLUETOOTH_CONNECT),
                    isRequiredForCurrentApi = true,
                    featureGroup = "Bluetooth"
                )
            )
        } else {
            items.add(
                PermissionStatusItem(
                    permission = Manifest.permission.ACCESS_FINE_LOCATION,
                    title = "Location (Legacy Bluetooth Scan)",
                    rationale = "Android 8–11 requires location permission to perform Bluetooth device discovery.",
                    isGranted = isGranted(context, Manifest.permission.ACCESS_FINE_LOCATION),
                    isRequiredForCurrentApi = true,
                    featureGroup = "Bluetooth"
                )
            )
        }

        items.add(
            PermissionStatusItem(
                permission = Manifest.permission.RECORD_AUDIO,
                title = "Audio Capture (Playback Capture)",
                rationale = "Only required if you capture eligible third-party app audio via MediaProjection.",
                isGranted = isGranted(context, Manifest.permission.RECORD_AUDIO),
                isRequiredForCurrentApi = sdkInt >= Build.VERSION_CODES.Q,
                featureGroup = "Capture"
            )
        )

        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            items.add(
                PermissionStatusItem(
                    permission = Manifest.permission.POST_NOTIFICATIONS,
                    title = "Playback & Sync Notifications",
                    rationale = "Shows lock-screen media controls and foreground service status during active sessions.",
                    isGranted = isGranted(context, Manifest.permission.POST_NOTIFICATIONS),
                    isRequiredForCurrentApi = true,
                    featureGroup = "Playback"
                )
            )
        }
        return items
    }
}
