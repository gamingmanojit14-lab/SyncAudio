package com.syncaudio.app.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.syncaudio.app.ui.screens.AboutScreen
import com.syncaudio.app.ui.screens.AudioPlayerScreen
import com.syncaudio.app.ui.screens.BluetoothScannerScreen
import com.syncaudio.app.ui.screens.BroadcastSettingsScreen
import com.syncaudio.app.ui.screens.DashboardScreen
import com.syncaudio.app.ui.screens.DeviceManagementScreen
import com.syncaudio.app.ui.screens.OnboardingScreen
import com.syncaudio.app.ui.screens.PermissionsScreen
import com.syncaudio.app.ui.screens.ReceiverModeScreen
import com.syncaudio.app.ui.screens.SettingsScreen
import com.syncaudio.app.ui.screens.SplashScreen
import com.syncaudio.app.ui.screens.SynchronizationMonitorScreen
import com.syncaudio.app.ui.theme.CyanContainer
import com.syncaudio.app.ui.theme.ElectricCyan
import com.syncaudio.app.ui.theme.StudioObsidian
import com.syncaudio.app.ui.theme.StudioSurface

object Routes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val DASHBOARD = "dashboard"
    const val DEVICES = "devices"
    const val SCANNER = "scanner"
    const val PLAYER = "player"
    const val BROADCAST = "broadcast"
    const val RECEIVER = "receiver"
    const val SYNC_MONITOR = "sync_monitor"
    const val PERMISSIONS = "permissions"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
}

private data class TopNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val topNavItems = listOf(
    TopNavItem(Routes.DASHBOARD, "Dashboard", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    TopNavItem(Routes.DEVICES, "Devices", Icons.Rounded.Devices, Icons.Outlined.Devices),
    TopNavItem(Routes.PLAYER, "Player", Icons.Rounded.MusicNote, Icons.Outlined.MusicNote),
    TopNavItem(Routes.SYNC_MONITOR, "Sync", Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    TopNavItem(Routes.RECEIVER, "Receiver", Icons.Rounded.WifiTethering, Icons.Outlined.WifiTethering)
)

@Composable
fun SyncAudioApp(viewModel: SyncAudioViewModel = viewModel()) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.SPLASH

    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val transmission by viewModel.transmissionStatus.collectAsStateWithLifecycle()
    val connectedCount by viewModel.connectedReceiverCount.collectAsStateWithLifecycle()
    val managedReceivers by viewModel.managedReceivers.collectAsStateWithLifecycle()
    val discoveredBt by viewModel.discoveredBtDevices.collectAsStateWithLifecycle()
    val isScanning by viewModel.isBtScanning.collectAsStateWithLifecycle()
    val btScanError by viewModel.btScanError.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val playlist by viewModel.playlist.collectAsStateWithLifecycle()
    val pairingInfo by viewModel.pairingInfo.collectAsStateWithLifecycle()
    val captureStatus by viewModel.captureStatus.collectAsStateWithLifecycle()
    val receiverStatus by viewModel.receiverStatus.collectAsStateWithLifecycle()
    val discoveredMasters by viewModel.discoveredMasters.collectAsStateWithLifecycle()
    val syncSnapshot by viewModel.syncSnapshot.collectAsStateWithLifecycle()
    val syncLogs by viewModel.recentSyncLogs.collectAsStateWithLifecycle()
    val checklist by viewModel.hardwareChecklist.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    val showChrome = currentRoute in topNavItems.map { it.route }

    fun navigateTop(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = StudioObsidian,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.statusBars,
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(
                        containerColor = StudioSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        topNavItems.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTop(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = CyanContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useRail) {
                    NavigationRail(
                        containerColor = StudioSurface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        topNavItems.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTop(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = CyanContainer
                                )
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.SPLASH,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(Routes.SPLASH) {
                        SplashScreen(
                            onFinished = {
                                val next = if (preferences.onboardingComplete) Routes.DASHBOARD else Routes.ONBOARDING
                                navController.navigate(next) {
                                    popUpTo(Routes.SPLASH) { inclusive = true }
                                }
                            }
                        )
                    }

                    composable(Routes.ONBOARDING) {
                        OnboardingScreen(
                            onComplete = {
                                viewModel.completeOnboarding()
                                navController.navigate(Routes.DASHBOARD) {
                                    popUpTo(Routes.ONBOARDING) { inclusive = true }
                                }
                            }
                        )
                    }

                    composable(Routes.DASHBOARD) {
                        DashboardScreen(
                            capabilities = capabilities,
                            transmission = transmission,
                            connectedCount = connectedCount,
                            managedReceivers = managedReceivers,
                            playerState = playerState,
                            syncSnapshot = syncSnapshot,
                            masterVolume = preferences.masterVolume,
                            onTogglePlayPause = viewModel::toggleMasterPlayPause,
                            onStopAll = viewModel::stopAll,
                            onStartBroadcast = viewModel::startBroadcastServer,
                            onStopBroadcast = viewModel::stopBroadcastServer,
                            onVolumeChange = viewModel::setMasterVolume,
                            onNavigateScanner = { navController.navigate(Routes.SCANNER) },
                            onNavigateDevices = { navigateTop(Routes.DEVICES) },
                            onNavigateBroadcast = { navController.navigate(Routes.BROADCAST) },
                            onNavigatePermissions = { navController.navigate(Routes.PERMISSIONS) },
                            onNavigateSettings = { navController.navigate(Routes.SETTINGS) },
                            onNavigateAbout = { navController.navigate(Routes.ABOUT) }
                        )
                    }

                    composable(Routes.DEVICES) {
                        DeviceManagementScreen(
                            receivers = managedReceivers,
                            onOpenScanner = { navController.navigate(Routes.SCANNER) },
                            onOpenBluetoothSettings = viewModel::openBluetoothSettings,
                            onRenameDevice = viewModel::renameDevice,
                            onAssignSlot = viewModel::assignDeviceSlot,
                            onVolumeChange = viewModel::setReceiverVolume,
                            onToggleMute = viewModel::toggleReceiverMuted,
                            onDisconnect = viewModel::disconnectReceiver,
                            onForget = viewModel::forgetReceiver,
                            onProbeBattery = viewModel::probeBattery
                        )
                    }

                    composable(Routes.SCANNER) {
                        BluetoothScannerScreen(
                            devices = discoveredBt,
                            isScanning = isScanning,
                            scanError = btScanError,
                            onBack = { navController.popBackStack() },
                            onStartScan = viewModel::startBluetoothScan,
                            onStopScan = viewModel::stopBluetoothScan,
                            onRememberDevice = viewModel::rememberDevice,
                            onOpenSystemBluetooth = viewModel::openBluetoothSettings,
                            onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) }
                        )
                    }

                    composable(Routes.PLAYER) {
                        AudioPlayerScreen(
                            playerState = playerState,
                            playlist = playlist,
                            signalRmsDbfs = transmission.signalRmsDbfs,
                            captureStatus = captureStatus,
                            onTogglePlayPause = viewModel::toggleMasterPlayPause,
                            onStop = viewModel::stopPlayback,
                            onNext = viewModel::nextTrack,
                            onPrevious = viewModel::previousTrack,
                            onSeek = viewModel::seekTo,
                            onSelectTrack = viewModel::loadPlaylistAndPlay,
                            onAddAudioUris = viewModel::addAudioUris,
                            onRemoveTrack = viewModel::removeTrack,
                            onSelectSource = viewModel::setAudioSource,
                            onStopCapture = viewModel::stopPlaybackCapture,
                            onPostMessage = viewModel::postMessage
                        )
                    }

                    composable(Routes.BROADCAST) {
                        BroadcastSettingsScreen(
                            capabilities = capabilities,
                            preferredBackend = preferences.preferredBackend,
                            pairingInfo = pairingInfo,
                            targetBufferMs = preferences.targetBufferMs,
                            onBack = { navController.popBackStack() },
                            onSelectBackend = viewModel::selectBackend,
                            onStartServer = viewModel::startBroadcastServer,
                            onStopServer = viewModel::stopBroadcastServer,
                            onRegeneratePin = viewModel::regeneratePin,
                            onBufferChange = viewModel::updateTargetBufferMs,
                            onOpenAudioSharingSettings = viewModel::openAudioSharingSettings,
                            onPostMessage = viewModel::postMessage
                        )
                    }

                    composable(Routes.RECEIVER) {
                        ReceiverModeScreen(
                            status = receiverStatus,
                            discoveredMasters = discoveredMasters,
                            onStartDiscovery = viewModel::startMasterDiscovery,
                            onStopDiscovery = viewModel::stopMasterDiscovery,
                            onConnect = viewModel::connectToMaster,
                            onConnectQr = viewModel::connectViaQrString,
                            onDisconnect = viewModel::disconnectFromMaster
                        )
                    }

                    composable(Routes.SYNC_MONITOR) {
                        SynchronizationMonitorScreen(
                            snapshot = syncSnapshot,
                            receivers = managedReceivers,
                            logs = syncLogs,
                            onSaveSnapshot = viewModel::saveCurrentTelemetrySnapshot,
                            onClearLogs = viewModel::clearSavedHistory
                        )
                    }

                    composable(Routes.PERMISSIONS) {
                        PermissionsScreen(
                            permissions = permissions,
                            onBack = { navController.popBackStack() },
                            onRefresh = viewModel::refreshDiagnostics,
                            onOpenAppSettings = viewModel::openAppSettings
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            preferences = preferences,
                            onBack = { navController.popBackStack() },
                            onBroadcastNameChange = viewModel::updateBroadcastName,
                            onDeviceNameChange = viewModel::updateDeviceDisplayName,
                            onBufferChange = viewModel::updateTargetBufferMs,
                            onSampleRateChange = viewModel::updateSampleRate,
                            onAutoReconnectChange = viewModel::updateAutoReconnect,
                            onAutoNsdChange = viewModel::updateAutoStartNsd,
                            onClearLogs = viewModel::clearSavedHistory
                        )
                    }

                    composable(Routes.ABOUT) {
                        AboutScreen(
                            checklist = checklist,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
