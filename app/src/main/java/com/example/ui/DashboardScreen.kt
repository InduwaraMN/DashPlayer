package com.example.ui

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.R
import com.example.audio.VolumeState
import com.example.data.UiScaleOption
import com.example.ui.components.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun DashboardScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val speedState by viewModel.speedometerState.collectAsStateWithLifecycle()
    val volumeState by viewModel.volumeState.collectAsStateWithLifecycle()
    val isSpeedCompensatedVol by viewModel.isSpeedCompensatedVol.collectAsStateWithLifecycle()
    val trips by viewModel.trips.collectAsStateWithLifecycle()
    val speedUnit by viewModel.speedUnit.collectAsStateWithLifecycle()
    val maxSpeedScale by viewModel.maxSpeedScale.collectAsStateWithLifecycle()
    val speedLimit by viewModel.speedLimitKmh.collectAsStateWithLifecycle()
    val uiScaleOption by viewModel.uiScale.collectAsStateWithLifecycle()
    val cockpitTheme by viewModel.cockpitTheme.collectAsStateWithLifecycle()
    val isBtAutoLaunch by viewModel.isBtAutoLaunch.collectAsStateWithLifecycle()
    val preferredBtDevice by viewModel.preferredBtDevice.collectAsStateWithLifecycle()
    val isKeepScreenOn by viewModel.isKeepScreenOn.collectAsStateWithLifecycle()
    val isHudMode by viewModel.isHudMode.collectAsStateWithLifecycle()
    val isSimulationMode by viewModel.isSimulationMode.collectAsStateWithLifecycle()
    val connectedBtDevice by viewModel.connectedBtDevice.collectAsStateWithLifecycle()
    val youtubeSyncState by viewModel.youtubeSyncState.collectAsStateWithLifecycle()
    val shouldShowMediaAccessPrompt by viewModel.shouldShowMediaAccessPrompt.collectAsStateWithLifecycle()
    val fuelMileageState by viewModel.fuelMileageState.collectAsStateWithLifecycle()
    val fuelLogs by viewModel.fuelLogs.collectAsStateWithLifecycle()

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showTripHistoryDialog by remember { mutableStateOf(false) }
    var showSearchMediaDialog by remember { mutableStateOf(false) }
    var showAllAppsDialog by remember { mutableStateOf(false) }
    var showVolumeDialog by remember { mutableStateOf(false) }
    var showYouTubeSyncDialog by remember { mutableStateOf(false) }
    var showShareAppDialog by remember { mutableStateOf(false) }
    var showFuelMileageDialog by remember { mutableStateOf(false) }

    // Live Clock State
    var currentTimeString by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val clockFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        while (true) {
            currentTimeString = clockFormat.format(Date())
            delay(1000)
        }
    }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val screenWidth = configuration.screenWidthDp.dp
    val screenHeight = configuration.screenHeightDp.dp

    // Calculate effective scale
    val effectiveScaleFactor = when (uiScaleOption) {
        UiScaleOption.AUTO -> {
            if (isLandscape) {
                if (screenHeight < 400.dp) 0.85f else 1.0f
            } else {
                if (screenWidth < 360.dp) 0.85f else 1.0f
            }
        }
        else -> uiScaleOption.scaleFactor
    }

    val gaugeSize: Dp = if (isLandscape) {
        (350.dp * effectiveScaleFactor).coerceIn(230.dp, 460.dp)
    } else {
        (370.dp * effectiveScaleFactor).coerceIn(260.dp, 430.dp)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Decorative Cockpit Ambient Background
        Image(
            painter = painterResource(id = R.drawable.car_dash_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(0.12f)
        )

        // Radial shadow overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color.Transparent, MaterialTheme.colorScheme.background.copy(alpha = 0.85f)),
                        radius = 1200f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            // Dashboard Top Status Bar
            DashboardTopBar(
                timeString = currentTimeString,
                connectedBtDevice = connectedBtDevice,
                isHudMode = isHudMode,
                isSimulating = isSimulationMode,
                isYouTubeSynced = youtubeSyncState.isSyncedWithApp,
                isSpotifyActive = youtubeSyncState.isSpotify,
                onOpenYouTubeSync = { showYouTubeSyncDialog = true },
                volumeState = volumeState,
                onToggleHud = { viewModel.toggleHud() },
                onOpenSettings = { showSettingsDialog = true },
                onOpenVolume = { showVolumeDialog = true }
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Main Adaptive Dashboard Body
            if (isLandscape) {
                // Landscape Head-Unit Layout (Split View)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Left Side: 3/4-Circle Needle Speedometer Gauge
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1.25f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        val availableSize = minOf(maxWidth, maxHeight)
                        val adaptiveGaugeSize = (availableSize * effectiveScaleFactor).coerceIn(230.dp, 460.dp)
                        SpeedometerGauge(
                            speedState = speedState,
                            speedUnit = speedUnit,
                            speedLimitKmh = speedLimit,
                            isHudMode = isHudMode,
                            onToggleHud = { viewModel.toggleHud() },
                            onResetTrip = { viewModel.resetTrip() },
                            maxSpeed = maxSpeedScale,
                            sizeDp = adaptiveGaugeSize
                        )
                    }

                    // Right Side: Media Player + Google Maps Cards
                    Column(
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MediaPlayerCard(
                            onOpenSearchDialog = { showSearchMediaDialog = true },
                            youtubeSyncState = youtubeSyncState,
                            onOpenSyncDialog = { showYouTubeSyncDialog = true },
                            onSyncPlayPause = { viewModel.togglePlayPauseYouTubeSync() },
                            onSyncNext = { viewModel.skipNextYouTubeSync() },
                            onSyncPrev = { viewModel.skipPreviousYouTubeSync() },
                            onSyncSeek = { viewModel.seekYouTubeSync(it) },
                            onTakeOverInApp = { viewModel.takeOverPlaybackInApp() },
                            onToggleShowInAppVideo = { viewModel.toggleShowInAppVideo() },
                            onHandBackToYouTubeApp = { viewModel.handBackToYouTubeApp() },
                            onOpenInYouTubeApp = { viewModel.openInYouTubeApp(it) },
                            onOpenInYouTubeMusic = { viewModel.openInYouTubeMusic() },
                            onOpenSpotify = { viewModel.openSpotifyApp() },
                            volumeState = volumeState,
                            onOpenVolumeDialog = { showVolumeDialog = true },
                            onSystemVolumeChange = { viewModel.setVolumePercent(it) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        NavigationCard(
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                // Portrait Layout (Stacked Mount View)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        val portraitGaugeSize = (maxWidth * 0.96f * effectiveScaleFactor)
                            .coerceIn(260.dp, maxOf(gaugeSize, 430.dp))
                        SpeedometerGauge(
                            speedState = speedState,
                            speedUnit = speedUnit,
                            speedLimitKmh = speedLimit,
                            isHudMode = isHudMode,
                            onToggleHud = { viewModel.toggleHud() },
                            onResetTrip = { viewModel.resetTrip() },
                            maxSpeed = maxSpeedScale,
                            sizeDp = portraitGaugeSize
                        )
                    }

                    MediaPlayerCard(
                        onOpenSearchDialog = { showSearchMediaDialog = true },
                        youtubeSyncState = youtubeSyncState,
                        onOpenSyncDialog = { showYouTubeSyncDialog = true },
                        onSyncPlayPause = { viewModel.togglePlayPauseYouTubeSync() },
                        onSyncNext = { viewModel.skipNextYouTubeSync() },
                        onSyncPrev = { viewModel.skipPreviousYouTubeSync() },
                        onSyncSeek = { viewModel.seekYouTubeSync(it) },
                        onTakeOverInApp = { viewModel.takeOverPlaybackInApp() },
                        onToggleShowInAppVideo = { viewModel.toggleShowInAppVideo() },
                        onHandBackToYouTubeApp = { viewModel.handBackToYouTubeApp() },
                        onOpenInYouTubeApp = { viewModel.openInYouTubeApp(it) },
                        onOpenInYouTubeMusic = { viewModel.openInYouTubeMusic() },
                        onOpenSpotify = { viewModel.openSpotifyApp() },
                        volumeState = volumeState,
                        onOpenVolumeDialog = { showVolumeDialog = true },
                        onSystemVolumeChange = { viewModel.setVolumePercent(it) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    NavigationCard(
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Quick Apps Bottom Dock
            QuickAppsDock(
                onOpenSettings = { showSettingsDialog = true },
                onOpenTripHistory = { showTripHistoryDialog = true },
                onOpenAllApps = { showAllAppsDialog = true },
                onOpenVolume = { showVolumeDialog = true },
                onOpenFuelCalculator = { showFuelMileageDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
            )
        }
    }

    // Volume Control Dialog
    if (showVolumeDialog) {
        VolumeControlDialog(
            volumeState = volumeState,
            isSpeedCompensated = isSpeedCompensatedVol,
            onVolumePercentChange = { viewModel.setVolumePercent(it) },
            onIncreaseVolume = { viewModel.increaseVolume() },
            onDecreaseVolume = { viewModel.decreaseVolume() },
            onToggleMute = { viewModel.toggleMute() },
            onToggleSpeedCompensated = { viewModel.setSpeedCompensatedVolume(it) },
            onDismiss = { showVolumeDialog = false }
        )
    }

    // All Apps Launcher Dialog
    if (showAllAppsDialog) {
        AllAppsDialog(
            onDismiss = { showAllAppsDialog = false }
        )
    }

    // Settings Dialog
    if (showSettingsDialog) {
        SettingsDialog(
            currentSpeedUnit = speedUnit,
            currentMaxSpeed = maxSpeedScale,
            currentSpeedLimit = speedLimit,
            currentUiScale = uiScaleOption,
            currentTheme = cockpitTheme,
            isBtAutoLaunch = isBtAutoLaunch,
            preferredBtDevice = preferredBtDevice,
            pairedDevices = viewModel.pairedDevices,
            isKeepScreenOn = isKeepScreenOn,
            isSimulationMode = isSimulationMode,
            onSpeedUnitChange = { viewModel.setSpeedUnit(it) },
            onMaxSpeedChange = { viewModel.setMaxSpeedScale(it) },
            onSpeedLimitChange = { viewModel.setSpeedLimitKmh(it) },
            onUiScaleChange = { viewModel.setUiScale(it) },
            onThemeChange = { viewModel.setCockpitTheme(it) },
            onBtAutoLaunchChange = { viewModel.setBtAutoLaunch(it) },
            onPreferredBtDeviceChange = { viewModel.setPreferredBtDevice(it) },
            onKeepScreenOnChange = { viewModel.setKeepScreenOn(it) },
            onSimulationModeChange = { viewModel.setSimulationMode(it) },
            onDismiss = { showSettingsDialog = false },
            onOpenVolumeControl = { showVolumeDialog = true },
            onOpenYouTubeSync = { showYouTubeSyncDialog = true },
            hasMediaAccess = youtubeSyncState.hasNotificationPermission,
            onGrantMediaAccess = { viewModel.openMediaAccessSettings() },
            onShareApp = { showShareAppDialog = true }
        )
    }

    // Share App Dialog
    if (showShareAppDialog) {
        ShareAppDialog(
            onDismiss = { showShareAppDialog = false }
        )
    }

    // Fuel Mileage Calculator Dialog
    if (showFuelMileageDialog) {
        FuelMileageDialog(
            fuelState = fuelMileageState,
            fuelLogs = fuelLogs,
            speedState = speedState,
            onStartFuelAmount = { viewModel.startFuelAmount(it) },
            onAddFuel = { viewModel.addFuel(it) },
            onFuelEmpty = { viewModel.markFuelEmpty() },
            onResetSession = { viewModel.resetFuelSession() },
            onChangeFuelUnit = { viewModel.setFuelUnit(it) },
            onSetManualDistance = { viewModel.setManualFuelDistance(it) },
            onDeleteFuelLog = { viewModel.deleteFuelLog(it) },
            onClearAllFuelLogs = { viewModel.clearAllFuelLogs() },
            onDismiss = { showFuelMileageDialog = false }
        )
    }

    // Trip History Dialog
    if (showTripHistoryDialog) {
        TripHistoryDialog(
            trips = trips,
            speedState = speedState,
            speedUnit = speedUnit,
            onStartTrip = { viewModel.startTrip() },
            onFinishAndSaveTrip = { viewModel.finishAndSaveTrip() },
            onDeleteTrip = { viewModel.deleteTrip(it) },
            onClearAll = { viewModel.clearAllTrips() },
            onSaveCurrentDrive = { viewModel.saveCurrentTrip() },
            onDismiss = { showTripHistoryDialog = false }
        )
    }

    // Media App Search / URL Dialog
    if (showSearchMediaDialog) {
        SearchMediaDialog(
            isSpotifyActive = youtubeSyncState.isSpotify,
            onSearchOrLoadUrl = { viewModel.openSearchOrUrlInActiveMediaApp(it) },
            onDismiss = { showSearchMediaDialog = false }
        )
    }

    // Media App Sync Dialog
    if (showYouTubeSyncDialog) {
        YouTubeSyncDialog(
            syncState = youtubeSyncState,
            onDismiss = { showYouTubeSyncDialog = false }
        )
    }

    // First-Launch Media / Notification Access Prompt
    if (shouldShowMediaAccessPrompt && !youtubeSyncState.hasNotificationPermission) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissMediaAccessPrompt() },
            modifier = Modifier.testTag("media_access_prompt_dialog"),
            icon = {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = "Enable Media Access",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = "Allow Notification & Media Access so DashPlayer automatically switches between Spotify and YouTube based on what is playing and lets you control playback from your dashboard.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissMediaAccessPrompt()
                        viewModel.openMediaAccessSettings()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("prompt_grant_media_access_btn")
                ) {
                    Text("Grant Media Access", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissMediaAccessPrompt() },
                    modifier = Modifier.testTag("prompt_dismiss_media_access_btn")
                ) {
                    Text("Not Now")
                }
            }
        )
    }
}

@Composable
private fun DashboardTopBar(
    timeString: String,
    connectedBtDevice: String?,
    isHudMode: Boolean,
    isSimulating: Boolean,
    isYouTubeSynced: Boolean = false,
    isSpotifyActive: Boolean = false,
    onOpenYouTubeSync: () -> Unit = {},
    volumeState: VolumeState,
    onToggleHud: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVolume: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth().height(42.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App Branding, Bluetooth Status & YouTube App Sync Status
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "DASHPLAYER",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.sp
                )

                // Bluetooth Status Pill
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (connectedBtDevice != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.05f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bluetooth,
                            contentDescription = "Bluetooth Status",
                            tint = if (connectedBtDevice != null) MaterialTheme.colorScheme.primary else Color.Gray,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = connectedBtDevice ?: "BT Ready",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (connectedBtDevice != null) MaterialTheme.colorScheme.primary else Color.Gray
                        )
                    }
                }

                // Media Sync Pill (Spotify Green or YouTube Red when active)
                val syncPillBg = when {
                    isYouTubeSynced && isSpotifyActive -> Color(0xFF1DB954).copy(alpha = 0.2f)
                    isYouTubeSynced -> Color(0xFFFF0000).copy(alpha = 0.2f)
                    else -> Color.White.copy(alpha = 0.05f)
                }
                val syncPillBorder = when {
                    isYouTubeSynced && isSpotifyActive -> Color(0xFF1DB954).copy(alpha = 0.45f)
                    isYouTubeSynced -> Color(0xFFFF0000).copy(alpha = 0.4f)
                    else -> Color.Transparent
                }
                val syncPillFg = when {
                    isYouTubeSynced && isSpotifyActive -> Color(0xFF1ED760)
                    isYouTubeSynced -> Color(0xFFFF4D4D)
                    else -> Color.Gray
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = syncPillBg,
                    border = BorderStroke(1.dp, syncPillBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onOpenYouTubeSync() }
                        .testTag("topbar_youtube_sync_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isYouTubeSynced && isSpotifyActive) Icons.Default.GraphicEq else Icons.Default.SmartDisplay,
                            contentDescription = "Media Sync Status",
                            tint = syncPillFg,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = when {
                                isYouTubeSynced && isSpotifyActive -> "Spotify Synced"
                                isYouTubeSynced -> "YT App Synced"
                                else -> "Sync Media"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = syncPillFg
                        )
                    }
                }

                if (isSimulating) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFFF9800).copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = "SIM DRIVING",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFFF9800),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Right side: Volume Indicator, Clock, HUD, Settings
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Interactive Volume Indicator Pill
                val isMuted = volumeState.isMuted || volumeState.currentVolume == 0
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isMuted) Color(0xFFFF5252).copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, if (isMuted) Color(0xFFFF5252).copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenVolume)
                        .testTag("topbar_volume_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Default.VolumeOff
                            else if (volumeState.volumePercent < 40) Icons.AutoMirrored.Filled.VolumeDown
                            else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Adjust Volume",
                            tint = if (isMuted) Color(0xFFFF5252) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isMuted) "MUTED" else "${volumeState.volumePercent}%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = if (isMuted) Color(0xFFFF5252) else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Text(
                    text = timeString,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface
                )

                IconButton(
                    onClick = onToggleHud,
                    modifier = Modifier.size(28.dp).testTag("topbar_hud_button")
                ) {
                    Icon(
                        imageVector = if (isHudMode) Icons.Default.FlipToBack else Icons.Default.Visibility,
                        contentDescription = "HUD Mode",
                        tint = if (isHudMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(28.dp).testTag("topbar_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
