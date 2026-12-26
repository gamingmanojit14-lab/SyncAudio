package com.syncaudio.app.ui.screens

import android.Manifest
import android.app.Activity
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.syncaudio.app.audio.AudioCaptureService
import com.syncaudio.app.audio.PlaybackCaptureStatus
import com.syncaudio.app.core.AudioSourceType
import com.syncaudio.app.core.PermissionHelper
import com.syncaudio.app.core.TrackItem
import com.syncaudio.app.ui.PlayerUiState
import com.syncaudio.app.ui.components.LimitationBanner
import com.syncaudio.app.ui.components.SignalLevelMeter
import com.syncaudio.app.ui.components.StatusPill
import com.syncaudio.app.ui.components.StudioCard
import com.syncaudio.app.ui.components.StudioSectionHeader
import com.syncaudio.app.ui.theme.ElectricCyan
import com.syncaudio.app.ui.theme.MonoFontFamily
import com.syncaudio.app.ui.theme.OnCyan
import com.syncaudio.app.ui.theme.SignalAmber
import com.syncaudio.app.ui.theme.SignalCoral
import com.syncaudio.app.ui.theme.SignalEmerald
import com.syncaudio.app.ui.theme.StudioBorder
import com.syncaudio.app.ui.theme.StudioObsidian
import com.syncaudio.app.ui.theme.StudioSurfaceHigh

@Composable
fun AudioPlayerScreen(
    playerState: PlayerUiState,
    playlist: List<TrackItem>,
    signalRmsDbfs: Float,
    captureStatus: PlaybackCaptureStatus,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onSelectTrack: (Int) -> Unit,
    onAddAudioUris: (List<Uri>) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onSelectSource: (AudioSourceType) -> Unit,
    onStopCapture: () -> Unit,
    onPostMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onAddAudioUris(uris)
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            AudioCaptureService.start(context, result.resultCode, data)
            onSelectSource(AudioSourceType.APP_PLAYBACK_CAPTURE)
        } else {
            onPostMessage("MediaProjection consent declined.")
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val mgr = context.getSystemService(MediaProjectionManager::class.java)
            mgr?.let { projectionLauncher.launch(it.createScreenCaptureIntent()) }
        } else {
            onPostMessage("RECORD_AUDIO permission is required for AudioPlaybackCapture.")
        }
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_player_artwork)
    } else {
        null
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Audio Player", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "MEDIA3 EXOPLAYER • PCM TAP ACTIVE",
                        style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan)
                    )
                }
                OutlinedButton(
                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                    modifier = Modifier.height(48.dp).testTag("player_add_files_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Audio")
                }
            }
        }

        // Now Playing Card
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AsyncImage(
                            model = R.drawable.img_player_artwork,
                            contentDescription = "Audio track visualization artwork",
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(92.dp)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(18.dp))
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(
                                text = if (playerState.isPlaying) "PLAYING" else "READY",
                                accentColor = if (playerState.isPlaying) SignalEmerald else ElectricCyan,
                                pulsing = playerState.isPlaying
                            )
                            Text(
                                text = playerState.currentTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = playerState.currentArtist,
                                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Progress Seek Bar
                    Column {
                        val safeDuration = playerState.durationMs.coerceAtLeast(1L)
                        Slider(
                            value = (playerState.positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f),
                            onValueChange = { frac -> onSeek((frac * safeDuration).toLong()) },
                            modifier = Modifier.fillMaxWidth().testTag("player_seek_slider"),
                            colors = SliderDefaults.colors(
                                thumbColor = ElectricCyan,
                                activeTrackColor = ElectricCyan,
                                inactiveTrackColor = StudioSurfaceHigh
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(formatTimeMs(playerState.positionMs), style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily))
                            Text(formatTimeMs(playerState.durationMs), style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily))
                        }
                    }

                    // Transport Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onPrevious, modifier = Modifier.testTag("player_prev_button")) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous track", modifier = Modifier.size(30.dp))
                        }
                        IconButton(onClick = onStop, modifier = Modifier.testTag("player_stop_button")) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop playback", modifier = Modifier.size(28.dp))
                        }
                        FilledIconButton(
                            onClick = onTogglePlayPause,
                            modifier = Modifier.size(62.dp).testTag("player_play_pause_button"),
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = ElectricCyan,
                                contentColor = OnCyan
                            )
                        ) {
                            Icon(
                                imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        IconButton(onClick = onNext, modifier = Modifier.testTag("player_next_button")) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next track", modifier = Modifier.size(30.dp))
                        }
                    }

                    SignalLevelMeter(
                        dbfs = if (captureStatus.isCapturing) captureStatus.signalRmsDbfs else signalRmsDbfs
                    )
                }
            }
        }

        // Audio Source Capabilities Section (3 explicit tiers)
        item {
            StudioSectionHeader(title = "Audio Source Capabilities")
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioSourceType.entries.forEach { source ->
                    val selected = playerState.activeSource == source
                    StudioCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = source != AudioSourceType.UNSUPPORTED_SYSTEM_AUDIO) {
                                onSelectSource(source)
                            },
                        borderColor = when {
                            selected && source == AudioSourceType.BUILT_IN_PLAYER -> ElectricCyan.copy(alpha = 0.6f)
                            selected && source == AudioSourceType.APP_PLAYBACK_CAPTURE -> SignalAmber.copy(alpha = 0.6f)
                            else -> StudioBorder
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RadioButton(
                                selected = selected,
                                enabled = source != AudioSourceType.UNSUPPORTED_SYSTEM_AUDIO,
                                onClick = {
                                    if (source != AudioSourceType.UNSUPPORTED_SYSTEM_AUDIO) onSelectSource(source)
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = source.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (source == AudioSourceType.UNSUPPORTED_SYSTEM_AUDIO) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Text(
                                    text = source.subtitle,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // Playback Capture Consent Control
        item {
            if (captureStatus.isCapturing) {
                if (captureStatus.detectedSilenceWarning) {
                    LimitationBanner(text = captureStatus.message, isWarning = true)
                    Spacer(Modifier.height(8.dp))
                }
                Button(
                    onClick = onStopCapture,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("player_stop_capture_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SignalCoral.copy(alpha = 0.2f), contentColor = SignalCoral)
                ) {
                    Text("Stop Third-Party Audio Capture")
                }
            } else {
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                            onPostMessage("AudioPlaybackCapture requires Android 10 (API 29) or newer.")
                        } else if (!PermissionHelper.hasRecordAudioPermission(context)) {
                            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            val mgr = context.getSystemService(MediaProjectionManager::class.java)
                            mgr?.let { projectionLauncher.launch(it.createScreenCaptureIntent()) }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("player_start_capture_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.5f))
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = SignalAmber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Start Eligible App Audio Capture", color = SignalAmber)
                }
            }
        }

        // Playlist Queue
        item {
            StudioSectionHeader(title = "Playlist Queue (${playlist.size})")
        }

        itemsIndexed(playlist, key = { _, item -> item.id }) { idx, track ->
            val isCurrent = idx == playerState.currentIndex && playerState.currentTitle == track.title
            StudioCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTrack(idx) },
                borderColor = if (isCurrent) ElectricCyan.copy(alpha = 0.55f) else StudioBorder
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isCurrent) ElectricCyan.copy(alpha = 0.16f) else StudioSurfaceHigh,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = if (track.isCalibrationTone) Icons.Rounded.GraphicEq else Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = if (isCurrent) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (isCurrent) ElectricCyan else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!track.isCalibrationTone) {
                        IconButton(onClick = { onRemoveTrack(track.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove track", tint = SignalCoral)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%02d:%02d".format(min, sec)
}
