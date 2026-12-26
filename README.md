# SyncAudio

Real-API multi-device Android audio synchronization app (`com.syncaudio.app`) designed for distributing one audio source across **1–10 compatible receivers** with transparent hardware diagnostics.

## Key Capabilities

- **Master Dashboard**: Live connected receiver gauge (`X/10`), transmission status, real signal RMS meter (`dBFS`), Master Play/Pause & Volume controls, and 10 receiver slot indicators.
- **Built-in Media3 Audio Player**: Background playback via `MediaSessionService`, lock-screen/notification controls, zero-permission Storage Access Framework (`OpenMultipleDocuments`) audio picker, built-in **48 kHz Sync Calibration Tone**, and a real PCM `AudioProcessor` tap feeding the network transmitter.
- **Wi-Fi Local Sync Backend (Up to 10 Android Receiver Phones)**:
  - Automatic discovery via Android `NsdManager` (`_syncaudio._tcp.`).
  - TCP control plane with **PIN authentication**, **QR code pairing** (generated via ZXing), and per-receiver telemetry reporting.
  - UDP **RTP-style timestamped 16-bit PCM streaming** with individual receiver digital gain and mute.
  - **NTP-style 4-timestamp clock synchronization**, RFC 3550 jitter estimation, and an **Adaptive Jitter Buffer**.
- **Receiver Mode**: A second Android phone running SyncAudio can discover the Master over Wi-Fi, authenticate with PIN or QR link, buffer frames against the synchronized Master timeline, play via `AudioTrack`, monitor RTT/offset/jitter/loss, and reconnect automatically after temporary drops.
- **Bluetooth & Auracast Diagnostics**: Real `BluetoothManager`, `BluetoothAdapter`, `BluetoothA2dp` proxy, and Android 13+ `isLeAudioSupported` / `isLeAudioBroadcastSourceSupported` inspection. Standard BLE Battery Service (`0x180F` / `0x2A19`) probing without hidden APIs.
- **Audio Playback Capture (Android 10+)**: Real `MediaProjection` + `AudioPlaybackCaptureConfiguration` foreground service (`USAGE_MEDIA` / `USAGE_GAME` only) with honest silence warnings when source apps block capture.

## Android & Hardware Limitations (Transparent Engineering)

1. **Classic Bluetooth A2DP**: Standard Android phones cannot transmit independent A2DP streams to 10 earbuds simultaneously. A2DP is limited to 1 active sink (or vendor-specific Dual Audio).
2. **Bluetooth LE Audio / Auracast**: Requires Android 13+ (API 33+) and hardware Broadcast Source support. On stock Android, programmatic start/stop of `BluetoothLeBroadcast` requires `@SystemApi` / `BLUETOOTH_PRIVILEGED`. SyncAudio detects real hardware capability and safely launches System Audio Sharing / Bluetooth settings.
3. **AudioPlaybackCapture**: Only captures apps that opt in / allow capture under Android policy. DRM-protected audio and apps setting `ALLOW_CAPTURE_BY_NONE` or `ALLOW_CAPTURE_BY_SYSTEM` output silence.
4. **Per-Receiver Volume**: Digital per-receiver volume and mute work on the Wi-Fi Local Sync backend. Classic A2DP and Auracast receivers require adjusting individual volume on receiver hardware.
5. **Latency**: Zero latency is physically impossible over wireless links. SyncAudio displays **real measured** RTT, clock offset, jitter, packet loss, and adaptive buffer fill instead of invented percentages.

## Architecture Modules

```text
app/src/main/java/com/syncaudio/app/
├── SyncAudioApplication.kt     # Manual AppContainer DI & Notification channels
├── core/                       # Models, AudioTransmissionEngine contract, permissions
├── bluetooth/                  # BluetoothCapabilityInspector, BluetoothBackend, AuracastBackend
├── audio/                      # Media3 PlaybackService, SyncTapAudioProcessor, AudioCaptureService, CalibrationToneGenerator
├── synchronization/            # ClockSyncEstimator, JitterEstimator, RtpAudioPacket, AdaptiveJitterBuffer, SynchronizationEngine
├── network/                    # NetworkAudioBackend (TCP PIN/sync server + UDP RTP stream + NSD)
├── receiver/                   # WifiReceiverEngine & WifiReceiverService (AudioTrack + auto-reconnect)
├── data/                       # Room Database (receivers, playlist, logs) & DataStore Preferences
└── ui/                         # 12 dark Material 3 studio Compose screens, theme, ViewModel, ZXing QR generator
```

> **Note on DI**: SyncAudio uses a clean constructor-injected `AppContainer` pattern for full compatibility with AGP 9.1.1 and Kotlin 2.4.21 without annotation-processor metadata mismatches.

## Real Hardware Testing Checklist

All hardware-dependent tests remain **Pending Hardware Test** until executed on physical devices:

- [ ] Bluetooth discovery & runtime permissions (Android 8–11 vs Android 12+)
- [ ] Classic A2DP audio routing to paired earbuds/speaker
- [ ] Auracast LE Audio broadcast on Android 13+ Broadcast Source hardware
- [ ] Wi-Fi Local Sync alignment between Master + 1 Receiver phone on 5 GHz LAN
- [ ] Wi-Fi Local Sync scale test with up to 10 Receiver phones (RTT, jitter, packet loss)
- [ ] `AudioPlaybackCapture` consent workflow with an eligible third-party app
- [ ] Background playback & lock-screen controls with screen off

## Build & Install

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
