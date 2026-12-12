package com.example

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.VolumeManager
import com.example.audio.VolumeState
import com.example.bluetooth.BluetoothHelper
import com.example.bluetooth.PairedBluetoothDevice
import com.example.data.*
import com.example.fuel.FuelMileageManager
import com.example.fuel.FuelMileageState
import com.example.fuel.FuelUnit
import com.example.speedometer.SpeedometerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val prefs = PreferencesManager(application)
    val speedometerManager = SpeedometerManager(application)
    val bluetoothHelper = BluetoothHelper(application)
    val volumeManager = VolumeManager(application)
    private val tripDao: TripDao = DashPlayerApp.database.tripDao()
    private val fuelLogDao: FuelLogDao = DashPlayerApp.database.fuelLogDao()

    val speedometerState = speedometerManager.state
    val volumeState: StateFlow<VolumeState> = volumeManager.volumeState
    val youtubeSyncState: StateFlow<com.example.sync.YouTubeSyncState> = com.example.sync.YouTubeSyncManager.syncState

    val trips: StateFlow<List<TripEntity>> = tripDao.getAllTrips()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fuelLogs: StateFlow<List<FuelLogEntity>> = fuelLogDao.getAllFuelLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fuelMileageState: StateFlow<FuelMileageState> = FuelMileageManager.state

    private val _speedUnit = MutableStateFlow(prefs.speedUnit)
    val speedUnit: StateFlow<SpeedUnit> = _speedUnit.asStateFlow()

    private val _maxSpeedScale = MutableStateFlow(prefs.maxSpeedScale)
    val maxSpeedScale: StateFlow<Int> = _maxSpeedScale.asStateFlow()

    private val _speedLimitKmh = MutableStateFlow(prefs.speedLimitKmh)
    val speedLimitKmh: StateFlow<Int> = _speedLimitKmh.asStateFlow()

    private val _uiScale = MutableStateFlow(prefs.uiScale)
    val uiScale: StateFlow<UiScaleOption> = _uiScale.asStateFlow()

    private val _cockpitTheme = MutableStateFlow(prefs.cockpitTheme)
    val cockpitTheme: StateFlow<CockpitThemeOption> = _cockpitTheme.asStateFlow()

    private val _isBtAutoLaunch = MutableStateFlow(prefs.isBtAutoLaunchEnabled)
    val isBtAutoLaunch: StateFlow<Boolean> = _isBtAutoLaunch.asStateFlow()

    private val _preferredBtDevice = MutableStateFlow(prefs.preferredBtDevice)
    val preferredBtDevice: StateFlow<String> = _preferredBtDevice.asStateFlow()

    private val _isKeepScreenOn = MutableStateFlow(prefs.isKeepScreenOn)
    val isKeepScreenOn: StateFlow<Boolean> = _isKeepScreenOn.asStateFlow()

    private val _isHudMode = MutableStateFlow(prefs.isHudMode)
    val isHudMode: StateFlow<Boolean> = _isHudMode.asStateFlow()

    private val _isSimulationMode = MutableStateFlow(prefs.isSimulationMode)
    val isSimulationMode: StateFlow<Boolean> = _isSimulationMode.asStateFlow()

    private val _isSpeedCompensatedVol = MutableStateFlow(prefs.isSpeedCompensatedVolume)
    val isSpeedCompensatedVol: StateFlow<Boolean> = _isSpeedCompensatedVol.asStateFlow()

    private val _connectedBtDevice = MutableStateFlow<String?>(null)
    val connectedBtDevice: StateFlow<String?> = _connectedBtDevice.asStateFlow()

    private val _shouldShowMediaAccessPrompt = MutableStateFlow(false)
    val shouldShowMediaAccessPrompt: StateFlow<Boolean> = _shouldShowMediaAccessPrompt.asStateFlow()

    val pairedDevices: List<PairedBluetoothDevice>
        get() = bluetoothHelper.getPairedDevices()

    init {
        val hasLocationPerm = androidx.core.content.ContextCompat.checkSelfPermission(
            application, android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
        androidx.core.content.ContextCompat.checkSelfPermission(
            application, android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

        FuelMileageManager.init(application)

        if (prefs.isSimulationMode) {
            speedometerManager.toggleSimulation(true)
        } else if (hasLocationPerm) {
            speedometerManager.startListening()
        }

        viewModelScope.launch {
            speedometerState.collect { state ->
                if (_isSpeedCompensatedVol.value) {
                    volumeManager.checkSpeedCompensation(state.currentSpeedKmh, true)
                }
            }
        }

        com.example.sync.YouTubeSyncManager.init(application)
        val hasMediaAccess = com.example.sync.YouTubeSyncManager.checkNotificationAccess(application)
        _shouldShowMediaAccessPrompt.value = !hasMediaAccess && !prefs.isMediaAccessPromptDismissed
    }

    fun toggleHud() {
        val newVal = !_isHudMode.value
        _isHudMode.value = newVal
        prefs.isHudMode = newVal
    }

    fun resetTrip() {
        speedometerManager.resetTrip()
    }

    fun startTrip() {
        speedometerManager.startTrip()
        if (!_isSimulationMode.value) {
            speedometerManager.startListening()
        }
    }

    fun finishAndSaveTrip() {
        viewModelScope.launch {
            val state = speedometerState.value
            val entity = TripEntity(
                timestamp = System.currentTimeMillis(),
                durationSeconds = state.tripDurationSeconds,
                distanceKm = state.tripDistanceKm,
                topSpeedKmh = state.topSpeedKmh,
                avgSpeedKmh = state.avgSpeedKmh
            )
            tripDao.insertTrip(entity)
            speedometerManager.stopTrip()
        }
    }

    fun saveCurrentTrip() {
        viewModelScope.launch {
            val state = speedometerState.value
            val entity = TripEntity(
                timestamp = System.currentTimeMillis(),
                durationSeconds = state.tripDurationSeconds,
                distanceKm = state.tripDistanceKm,
                topSpeedKmh = state.topSpeedKmh,
                avgSpeedKmh = state.avgSpeedKmh
            )
            tripDao.insertTrip(entity)
        }
    }

    fun deleteTrip(id: Long) {
        viewModelScope.launch {
            tripDao.deleteTrip(id)
        }
    }

    fun clearAllTrips() {
        viewModelScope.launch {
            tripDao.clearAllTrips()
        }
    }

    fun startFuelAmount(amountInSelectedUnit: Double) {
        FuelMileageManager.startFuelAmount(getApplication(), amountInSelectedUnit)
        if (!_isSimulationMode.value) {
            speedometerManager.startListening()
        }
    }

    fun addFuel(amountInSelectedUnit: Double) {
        FuelMileageManager.addFuel(getApplication(), amountInSelectedUnit)
        if (!_isSimulationMode.value) {
            speedometerManager.startListening()
        }
    }

    fun markFuelEmpty() {
        val log = FuelMileageManager.markFuelEmpty(getApplication())
        if (log != null) {
            viewModelScope.launch {
                fuelLogDao.insertFuelLog(log)
            }
        }
    }

    fun resetFuelSession() {
        FuelMileageManager.resetSession(getApplication())
    }

    fun setFuelUnit(unit: FuelUnit) {
        FuelMileageManager.setFuelUnit(getApplication(), unit)
    }

    fun setManualFuelDistance(distanceInSelectedUnit: Double) {
        FuelMileageManager.setManualDistance(getApplication(), distanceInSelectedUnit)
    }

    fun deleteFuelLog(id: Long) {
        viewModelScope.launch {
            fuelLogDao.deleteFuelLog(id)
        }
    }

    fun clearAllFuelLogs() {
        viewModelScope.launch {
            fuelLogDao.clearAllFuelLogs()
        }
    }

    fun setSpeedUnit(unit: SpeedUnit) {
        val oldUnit = _speedUnit.value
        _speedUnit.value = unit
        prefs.speedUnit = unit

        if (oldUnit != unit) {
            val currentMaxKmh = _maxSpeedScale.value / oldUnit.factorFromKmh
            val converted = currentMaxKmh * unit.factorFromKmh
            val snapped = ((kotlin.math.round(converted / 20f)) * 20).toInt()
            val clamped = if (unit == SpeedUnit.KMH) {
                snapped.coerceIn(60, 320)
            } else {
                snapped.coerceIn(60, 220)
            }
            setMaxSpeedScale(clamped)
        }
    }

    fun setMaxSpeedScale(maxSpeed: Int) {
        val minVal = 60
        val maxVal = if (_speedUnit.value == SpeedUnit.KMH) 320 else 220
        val clamped = maxSpeed.coerceIn(minVal, maxVal)
        _maxSpeedScale.value = clamped
        prefs.maxSpeedScale = clamped
    }

    fun setSpeedLimitKmh(limit: Int) {
        _speedLimitKmh.value = limit
        prefs.speedLimitKmh = limit
    }

    fun setUiScale(scale: UiScaleOption) {
        _uiScale.value = scale
        prefs.uiScale = scale
    }

    fun setCockpitTheme(theme: CockpitThemeOption) {
        _cockpitTheme.value = theme
        prefs.cockpitTheme = theme
    }

    fun setBtAutoLaunch(enabled: Boolean) {
        _isBtAutoLaunch.value = enabled
        prefs.isBtAutoLaunchEnabled = enabled
    }

    fun setPreferredBtDevice(address: String) {
        _preferredBtDevice.value = address
        prefs.preferredBtDevice = address
    }

    fun setKeepScreenOn(enabled: Boolean) {
        _isKeepScreenOn.value = enabled
        prefs.isKeepScreenOn = enabled
    }

    fun setSimulationMode(enabled: Boolean) {
        _isSimulationMode.value = enabled
        prefs.isSimulationMode = enabled
        speedometerManager.toggleSimulation(enabled)
    }

    fun setVolumePercent(percent: Int) {
        volumeManager.setVolumePercent(percent)
    }

    fun setVolumeLevel(level: Int) {
        volumeManager.setVolume(level)
    }

    fun increaseVolume() {
        volumeManager.increaseVolume()
    }

    fun decreaseVolume() {
        volumeManager.decreaseVolume()
    }

    fun toggleMute() {
        volumeManager.toggleMute()
    }

    fun setSpeedCompensatedVolume(enabled: Boolean) {
        _isSpeedCompensatedVol.value = enabled
        prefs.isSpeedCompensatedVolume = enabled
        volumeManager.checkSpeedCompensation(speedometerState.value.currentSpeedKmh, enabled)
    }

    fun onBluetoothStatusChanged(deviceName: String?, isConnected: Boolean) {
        _connectedBtDevice.value = if (isConnected) deviceName ?: "Connected" else null
    }

    fun checkYouTubeSyncAccess() {
        val hasAccess = com.example.sync.YouTubeSyncManager.checkNotificationAccess(getApplication())
        if (hasAccess) {
            _shouldShowMediaAccessPrompt.value = false
        }
    }

    fun openMediaAccessSettings() {
        com.example.sync.YouTubeSyncManager.openNotificationSettings(getApplication())
    }

    fun dismissMediaAccessPrompt() {
        _shouldShowMediaAccessPrompt.value = false
        prefs.isMediaAccessPromptDismissed = true
    }

    fun playYouTubeSync() {
        com.example.sync.YouTubeSyncManager.play()
    }

    fun pauseYouTubeSync() {
        com.example.sync.YouTubeSyncManager.pause()
    }

    fun togglePlayPauseYouTubeSync() {
        com.example.sync.YouTubeSyncManager.togglePlayPause()
    }

    fun skipNextYouTubeSync() {
        com.example.sync.YouTubeSyncManager.skipNext()
    }

    fun skipPreviousYouTubeSync() {
        com.example.sync.YouTubeSyncManager.skipPrevious()
    }

    fun seekYouTubeSync(positionMs: Long) {
        com.example.sync.YouTubeSyncManager.seekTo(positionMs)
    }

    fun setSyncPlaybackMode(mode: com.example.sync.SyncPlaybackMode) {
        com.example.sync.YouTubeSyncManager.setPlaybackMode(mode)
    }

    fun toggleDemoYouTubeSync() {
        com.example.sync.YouTubeSyncManager.toggleDemoSync()
    }

    fun setDashboardForeground(inForeground: Boolean) {
        com.example.sync.YouTubeSyncManager.setDashboardForeground(getApplication(), inForeground)
    }

    fun takeOverPlaybackInApp() {
        com.example.sync.YouTubeSyncManager.takeOverPlaybackInApp(getApplication())
    }

    fun toggleShowInAppVideo() {
        com.example.sync.YouTubeSyncManager.toggleShowInAppVideo()
    }

    fun setInAppPlaybackEnabled(enabled: Boolean) {
        com.example.sync.YouTubeSyncManager.setInAppPlaybackEnabled(enabled)
    }

    fun handBackToYouTubeApp() {
        com.example.sync.YouTubeSyncManager.handBackToYouTubeApp(getApplication())
    }

    fun openInYouTubeApp(videoId: String? = null, timeSeconds: Int = 0) {
        com.example.sync.YouTubeSyncManager.openInYouTubeApp(getApplication(), videoId, timeSeconds)
    }

    fun openInYouTubeMusic() {
        com.example.sync.YouTubeSyncManager.openInYouTubeMusic(getApplication())
    }

    fun openSpotifyApp() {
        com.example.sync.YouTubeSyncManager.openSpotifyApp(getApplication())
    }

    fun openSearchOrUrlInYouTubeApp(input: String) {
        com.example.sync.YouTubeSyncManager.openSearchOrUrlInYouTubeApp(getApplication(), input)
    }

    fun openSearchOrUrlInActiveMediaApp(input: String) {
        if (youtubeSyncState.value.isSpotify && com.example.sync.YouTubeSyncManager.extractVideoId(input) == null) {
            com.example.sync.YouTubeSyncManager.searchInSpotifyApp(getApplication(), input)
        } else {
            com.example.sync.YouTubeSyncManager.openSearchOrUrlInYouTubeApp(getApplication(), input)
        }
    }

    override fun onCleared() {
        super.onCleared()
        speedometerManager.release()
        volumeManager.release()
        com.example.sync.YouTubeSyncManager.releaseInAppPlayer()
    }
}
