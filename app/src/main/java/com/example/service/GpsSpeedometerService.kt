package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.DashPlayerApp
import com.example.MainActivity
import com.example.R
import com.example.fuel.FuelMileageManager
import com.example.speedometer.SpeedometerState
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * High-accuracy GPS Speedometer Service combining GNSS/GPS Doppler speed,
 * FusedLocationProviderClient fallback, accuracy & outlier filtering,
 * stationary drift suppression, adaptive smoothing, and stale-speed decay.
 */
class GpsSpeedometerService : Service(), LocationListener {

    inner class LocalBinder : Binder() {
        fun getService(): GpsSpeedometerService = this@GpsSpeedometerService
    }

    private val binder = LocalBinder()
    private var locationManager: LocationManager? = null
    private var fusedLocationClient: FusedLocationProviderClient? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var lastLocation: Location? = null
    private var lastGpsProviderUpdateMs: Long = 0L
    private var lastValidFixElapsedMs: Long = 0L
    private var smoothedSpeedMs: Float = -1f
    private var tripStartTimeMs: Long = 0L
    private var weightedSpeedSumKmh: Double = 0.0
    private var movingTimeSec: Double = 0.0
    private var fallbackSampleSumKmh: Double = 0.0
    private var fallbackSampleCount: Long = 0L
    private var isListening = false

    private var durationTimerJob: Job? = null
    private var simulationJob: Job? = null

    private val fusedLocationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            // Prefer raw GPS_PROVIDER when it is actively delivering fixes
            val now = SystemClock.elapsedRealtime()
            if (now - lastGpsProviderUpdateMs < FUSED_DEDUP_WINDOW_MS) {
                return
            }
            onLocationChanged(location)
        }
    }

    companion object {
        const val ACTION_START = "com.example.service.GpsSpeedometerService.ACTION_START"
        const val ACTION_STOP = "com.example.service.GpsSpeedometerService.ACTION_STOP"
        const val ACTION_RESET_TRIP = "com.example.service.GpsSpeedometerService.ACTION_RESET_TRIP"
        const val ACTION_START_TRIP = "com.example.service.GpsSpeedometerService.ACTION_START_TRIP"
        const val ACTION_STOP_TRIP = "com.example.service.GpsSpeedometerService.ACTION_STOP_TRIP"
        const val ACTION_TOGGLE_SIMULATION = "com.example.service.GpsSpeedometerService.ACTION_TOGGLE_SIMULATION"
        const val EXTRA_ENABLE_SIMULATION = "extra_enable_simulation"

        private const val NOTIFICATION_ID = 5050
        private const val KMH_TO_MPH = 0.621371192f
        private const val MS_TO_KMH = 3.6f
        private const val MS_TO_MPH = 2.23693629f

        private const val MAX_ACCEPTABLE_ACCURACY_METERS = 35f
        private const val STATIONARY_SPEED_DEADBAND_MS = 0.45f // ~1.6 km/h
        private const val MAX_PLAUSIBLE_SPEED_MS = 110f // ~396 km/h
        private const val MAX_PLAUSIBLE_ACCEL_MS2 = 15f
        private const val FUSED_DEDUP_WINDOW_MS = 850L
        private const val SPEED_STALE_TIMEOUT_MS = 3500L
        private const val GPS_FIX_LOST_TIMEOUT_MS = 8000L

        private val _speedometerState = MutableStateFlow(SpeedometerState())
        val speedometerState: StateFlow<SpeedometerState> = _speedometerState.asStateFlow()

        fun start(context: Context) {
            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (!fine && !coarse) {
                Log.w("GpsSpeedometerService", "Cannot start location FGS: Location permission not granted yet.")
                return
            }

            val intent = Intent(context, GpsSpeedometerService::class.java).apply {
                action = ACTION_START
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.e("GpsSpeedometerService", "Failed to start GpsSpeedometerService", e)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, GpsSpeedometerService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.e("GpsSpeedometerService", "Failed to stop GpsSpeedometerService", e)
            }
        }

        fun resetTrip(context: Context) {
            val intent = Intent(context, GpsSpeedometerService::class.java).apply {
                action = ACTION_RESET_TRIP
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.e("GpsSpeedometerService", "Failed to reset trip", e)
            }
        }

        fun startTrip(context: Context) {
            val intent = Intent(context, GpsSpeedometerService::class.java).apply {
                action = ACTION_START_TRIP
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.e("GpsSpeedometerService", "Failed to start trip", e)
            }
        }

        fun stopTrip(context: Context) {
            val intent = Intent(context, GpsSpeedometerService::class.java).apply {
                action = ACTION_STOP_TRIP
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.e("GpsSpeedometerService", "Failed to stop trip", e)
            }
        }

        fun toggleSimulation(context: Context, enable: Boolean) {
            val intent = Intent(context, GpsSpeedometerService::class.java).apply {
                action = ACTION_TOGGLE_SIMULATION
                putExtra(EXTRA_ENABLE_SIMULATION, enable)
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.e("GpsSpeedometerService", "Failed to toggle simulation", e)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        try {
            fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        } catch (_: Exception) {
            fusedLocationClient = null
        }
        tripStartTimeMs = SystemClock.elapsedRealtime()

        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "DashPlayer:GpsSpeedometerWakeLock"
        )?.apply {
            setReferenceCounted(false)
        }

        FuelMileageManager.init(this)
        startDurationTimer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val started = startForegroundWithNotification()
                if (started) {
                    try {
                        wakeLock?.acquire(12 * 60 * 60 * 1000L)
                    } catch (e: Exception) {
                        Log.w("GpsSpeedometerService", "Could not acquire wake lock", e)
                    }
                    if (!_speedometerState.value.isSimulating) {
                        startLocationUpdates()
                    }
                }
            }
            ACTION_STOP -> {
                stopLocationUpdates()
                _speedometerState.value = _speedometerState.value.copy(
                    isServiceRunning = false,
                    currentSpeedKmh = 0f,
                    currentSpeedMph = 0f
                )
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            ACTION_RESET_TRIP -> {
                resetTripData()
            }
            ACTION_START_TRIP -> {
                startTripData()
                if (!_speedometerState.value.isSimulating && !isListening) {
                    val started = startForegroundWithNotification()
                    if (started) {
                        startLocationUpdates()
                    }
                }
            }
            ACTION_STOP_TRIP -> {
                stopTripData()
            }
            ACTION_TOGGLE_SIMULATION -> {
                val enable = intent.getBooleanExtra(EXTRA_ENABLE_SIMULATION, false)
                setSimulationMode(enable)
            }
        }
        return START_STICKY
    }

    private fun startForegroundWithNotification(): Boolean {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            Log.w("GpsSpeedometerService", "Location permission not granted. Halting foreground service.")
            stopSelf()
            return false
        }

        val notification = buildSpeedNotification(
            speedKmh = _speedometerState.value.currentSpeedKmh,
            speedMph = _speedometerState.value.currentSpeedMph,
            distanceKm = _speedometerState.value.tripDistanceKm
        )

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            _speedometerState.value = _speedometerState.value.copy(isServiceRunning = true)
            true
        } catch (e: SecurityException) {
            Log.e("GpsSpeedometerService", "SecurityException starting location foreground service", e)
            try {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } catch (_: Exception) {}
            stopSelf()
            false
        } catch (e: Exception) {
            Log.e("GpsSpeedometerService", "Exception starting foreground service", e)
            try {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } catch (_: Exception) {}
            stopSelf()
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun startLocationUpdates() {
        if (isListening || _speedometerState.value.isSimulating) return
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            Log.w("GpsSpeedometerService", "Cannot request location updates: Permission missing.")
            return
        }
        isListening = true

        try {
            locationManager?.let { lm ->
                // High accuracy GPS provider with minDistance=0f so stationary updates still arrive
                if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    lm.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        500L,
                        0f,
                        this,
                        Looper.getMainLooper()
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted
        }

        try {
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 500L)
                .setMinUpdateIntervalMillis(250L)
                .setMinUpdateDistanceMeters(0f)
                .build()
            fusedLocationClient?.requestLocationUpdates(
                request,
                fusedLocationCallback,
                Looper.getMainLooper()
            )
        } catch (_: Exception) {
            // FusedLocationProvider optional fallback
        }
    }

    fun stopLocationUpdates() {
        isListening = false
        try {
            locationManager?.removeUpdates(this)
        } catch (_: Exception) {}
        try {
            fusedLocationClient?.removeLocationUpdates(fusedLocationCallback)
        } catch (_: Exception) {}
    }

    /**
     * Core GPS Data processing & accurate real-time speed calculation in km/h and mph
     */
    override fun onLocationChanged(location: Location) {
        if (_speedometerState.value.isSimulating) return

        // Reject coarse cell/Wi-Fi network fixes that introduce huge distance & speed jumps
        val provider = location.provider
        if (provider == LocationManager.NETWORK_PROVIDER || provider == "passive") {
            return
        }

        if (provider == LocationManager.GPS_PROVIDER) {
            lastGpsProviderUpdateMs = SystemClock.elapsedRealtime()
        }

        // Reject low-accuracy GPS fixes
        if (location.hasAccuracy() && (location.accuracy <= 0f || location.accuracy > MAX_ACCEPTABLE_ACCURACY_METERS)) {
            return
        }

        val prev = lastLocation
        val deltaTimeSec = computeDeltaTimeSeconds(prev, location)

        // Reject out-of-order or duplicate timestamp locations
        if (prev != null && deltaTimeSec <= 0f) {
            return
        }

        val rawSpeedMs: Float = if (location.hasSpeed()) {
            val hardwareSpeed = location.speed.coerceAtLeast(0f)
            // Guard against noisy Doppler spikes during cold start
            val poorSpeedAccuracy = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                location.hasSpeedAccuracy() &&
                location.speedAccuracyMetersPerSecond > 8.0f &&
                hardwareSpeed < 2.5f

            if (poorSpeedAccuracy || hardwareSpeed > MAX_PLAUSIBLE_SPEED_MS) {
                return
            }

            // Clamp stationary GPS jitter to exact 0
            if (hardwareSpeed < STATIONARY_SPEED_DEADBAND_MS) {
                0f
            } else {
                hardwareSpeed
            }
        } else {
            // Fallback calculation from delta distance / delta time when Doppler speed is unavailable
            if (prev != null && deltaTimeSec > 0.2f && deltaTimeSec <= 30f) {
                val distMeters = location.distanceTo(prev)
                val accuracyFloor = if (location.hasAccuracy() && prev.hasAccuracy()) {
                    maxOf(1.5f, (location.accuracy + prev.accuracy) * 0.3f)
                } else {
                    1.5f
                }

                if (distMeters < accuracyFloor) {
                    0f
                } else {
                    val computedMs = distMeters / deltaTimeSec
                    if (computedMs > MAX_PLAUSIBLE_SPEED_MS) {
                        return
                    }
                    if (smoothedSpeedMs >= 0f && deltaTimeSec < 5f) {
                        val accel = abs(computedMs - smoothedSpeedMs) / deltaTimeSec
                        if (accel > MAX_PLAUSIBLE_ACCEL_MS2) {
                            return
                        }
                    }
                    if (computedMs < STATIONARY_SPEED_DEADBAND_MS) 0f else computedMs
                }
            } else {
                0f
            }
        }

        // Adaptive exponential smoothing: exact on first fix/long gap, responsive under braking/accel, smooth on jitter
        val filteredSpeedMs = if (smoothedSpeedMs < 0f || prev == null || deltaTimeSec > 3.0f || (smoothedSpeedMs == 0f && rawSpeedMs > 0f)) {
            rawSpeedMs
        } else if (rawSpeedMs == 0f && smoothedSpeedMs < 1.5f) {
            0f
        } else {
            val speedDelta = abs(rawSpeedMs - smoothedSpeedMs)
            val alpha = if (speedDelta > 1.5f) 0.75f else 0.50f
            (alpha * rawSpeedMs) + ((1f - alpha) * smoothedSpeedMs)
        }
        smoothedSpeedMs = filteredSpeedMs
        lastValidFixElapsedMs = SystemClock.elapsedRealtime()

        val speedKmh = (filteredSpeedMs * MS_TO_KMH).coerceAtLeast(0f)
        val speedMph = (filteredSpeedMs * MS_TO_MPH).coerceAtLeast(0f)

        // Calculate incremental trip distance with stationary GPS drift suppression
        var distanceDeltaKm = 0f
        if (prev != null) {
            val distMeters = location.distanceTo(prev)
            val minMoveThreshold = if (location.hasAccuracy() && prev.hasAccuracy()) {
                maxOf(1.5f, (location.accuracy + prev.accuracy) * 0.25f)
            } else {
                1.5f
            }
            // Also guard against GPS teleportation spikes
            val impliedSpeedMs = if (deltaTimeSec > 0f) distMeters / deltaTimeSec else 0f
            val hasValidMovement = speedKmh >= 2.0f || (distMeters >= 15.0f && impliedSpeedMs >= 0.55f)
            if (hasValidMovement && distMeters > minMoveThreshold && impliedSpeedMs <= MAX_PLAUSIBLE_SPEED_MS) {
                distanceDeltaKm = distMeters / 1000f
            }
        }
        lastLocation = location

        if (distanceDeltaKm > 0f) {
            FuelMileageManager.onGpsDistanceDeltaKm(this, distanceDeltaKm.toDouble())
        }

        val newTripDistanceKm = _speedometerState.value.tripDistanceKm + distanceDeltaKm
        val newTripDistanceMiles = newTripDistanceKm * KMH_TO_MPH

        val newTopSpeedKmh = maxOf(_speedometerState.value.topSpeedKmh, speedKmh)
        val newTopSpeedMph = maxOf(_speedometerState.value.topSpeedMph, speedMph)

        // Time-weighted average speed while moving (>= 2.0 km/h)
        if (speedKmh >= 2.0f) {
            if (deltaTimeSec in 0.1f..10f) {
                weightedSpeedSumKmh += speedKmh * deltaTimeSec
                movingTimeSec += deltaTimeSec
            } else {
                fallbackSampleSumKmh += speedKmh
                fallbackSampleCount++
            }
        }

        val newAvgSpeedKmh = when {
            movingTimeSec > 0.0 -> (weightedSpeedSumKmh / movingTimeSec).toFloat()
            fallbackSampleCount > 0L -> (fallbackSampleSumKmh / fallbackSampleCount).toFloat()
            else -> 0f
        }
        val newAvgSpeedMph = newAvgSpeedKmh * KMH_TO_MPH

        val bearing = if (location.hasBearing() && speedKmh >= 2.0f) {
            location.bearing
        } else if (location.hasBearing() && _speedometerState.value.cardinalDirection == "--") {
            location.bearing
        } else {
            _speedometerState.value.bearingDegrees
        }
        val cardinal = if (bearing != 0f || location.hasBearing()) degreesToCardinal(bearing) else _speedometerState.value.cardinalDirection

        _speedometerState.value = _speedometerState.value.copy(
            currentSpeedKmh = speedKmh,
            currentSpeedMph = speedMph,
            topSpeedKmh = newTopSpeedKmh,
            topSpeedMph = newTopSpeedMph,
            avgSpeedKmh = newAvgSpeedKmh,
            avgSpeedMph = newAvgSpeedMph,
            tripDistanceKm = newTripDistanceKm,
            tripDistanceMiles = newTripDistanceMiles,
            bearingDegrees = bearing,
            cardinalDirection = cardinal,
            altitudeMeters = if (location.hasAltitude()) location.altitude else _speedometerState.value.altitudeMeters,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else 0f,
            hasGpsFix = true,
            isServiceRunning = true
        )

        updateNotification(speedKmh, speedMph, newTripDistanceKm)
    }

    private fun computeDeltaTimeSeconds(prev: Location?, current: Location): Float {
        if (prev == null) return 0f
        if (current.elapsedRealtimeNanos > 0L && prev.elapsedRealtimeNanos > 0L) {
            return (current.elapsedRealtimeNanos - prev.elapsedRealtimeNanos) / 1_000_000_000f
        }
        return (current.time - prev.time) / 1000f
    }

    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {
        if (provider == LocationManager.GPS_PROVIDER) {
            _speedometerState.value = _speedometerState.value.copy(hasGpsFix = false)
        }
    }

    fun resetTripData() {
        lastLocation = null
        smoothedSpeedMs = -1f
        weightedSpeedSumKmh = 0.0
        movingTimeSec = 0.0
        fallbackSampleSumKmh = 0.0
        fallbackSampleCount = 0L
        tripStartTimeMs = SystemClock.elapsedRealtime()
        _speedometerState.value = _speedometerState.value.copy(
            topSpeedKmh = 0f,
            topSpeedMph = 0f,
            avgSpeedKmh = 0f,
            avgSpeedMph = 0f,
            tripDistanceKm = 0f,
            tripDistanceMiles = 0f,
            tripDurationSeconds = 0L
        )
    }

    fun startTripData() {
        resetTripData()
        _speedometerState.value = _speedometerState.value.copy(isTripActive = true)
    }

    fun stopTripData() {
        resetTripData()
        _speedometerState.value = _speedometerState.value.copy(isTripActive = false)
    }

    fun setSimulationMode(enable: Boolean) {
        if (enable) {
            stopLocationUpdates()
            startSimulation()
        } else {
            simulationJob?.cancel()
            lastLocation = null
            smoothedSpeedMs = -1f
            _speedometerState.value = _speedometerState.value.copy(
                isSimulating = false,
                currentSpeedKmh = 0f,
                currentSpeedMph = 0f
            )
            startLocationUpdates()
        }
    }

    private fun startSimulation() {
        simulationJob?.cancel()
        _speedometerState.value = _speedometerState.value.copy(
            isSimulating = true,
            hasGpsFix = true,
            isServiceRunning = true
        )

        simulationJob = serviceScope.launch {
            var simSpeedKmh = 0f
            var targetSpeedKmh = 65f
            var bearing = 45f

            while (isActive) {
                delay(300)
                if ((0..20).random() == 0) {
                    targetSpeedKmh = when ((0..4).random()) {
                        0 -> 0f
                        1 -> 45f
                        2 -> 75f
                        3 -> 110f
                        else -> 88f
                    }
                }

                val accel = if (simSpeedKmh < targetSpeedKmh) 2.4f else -3.2f
                simSpeedKmh = (simSpeedKmh + accel).coerceIn(0f, 140f)
                val simSpeedMph = simSpeedKmh * KMH_TO_MPH

                bearing = (bearing + ((-3..3).random() * 0.5f)) % 360f
                if (bearing < 0) bearing += 360f

                val distanceDeltaKm = (simSpeedKmh / 3600f) * 0.3f
                if (distanceDeltaKm > 0f) {
                    FuelMileageManager.onGpsDistanceDeltaKm(this@GpsSpeedometerService, distanceDeltaKm.toDouble())
                }
                val newTripDistKm = _speedometerState.value.tripDistanceKm + distanceDeltaKm
                val newTripDistMph = newTripDistKm * KMH_TO_MPH

                val newTopKmh = maxOf(_speedometerState.value.topSpeedKmh, simSpeedKmh)
                val newTopMph = maxOf(_speedometerState.value.topSpeedMph, simSpeedMph)

                if (simSpeedKmh > 1f) {
                    weightedSpeedSumKmh += simSpeedKmh * 0.3
                    movingTimeSec += 0.3
                }

                val avgKmh = if (movingTimeSec > 0.0) (weightedSpeedSumKmh / movingTimeSec).toFloat() else 0f
                val avgMph = avgKmh * KMH_TO_MPH

                _speedometerState.value = _speedometerState.value.copy(
                    currentSpeedKmh = simSpeedKmh,
                    currentSpeedMph = simSpeedMph,
                    topSpeedKmh = newTopKmh,
                    topSpeedMph = newTopMph,
                    avgSpeedKmh = avgKmh,
                    avgSpeedMph = avgMph,
                    tripDistanceKm = newTripDistKm,
                    tripDistanceMiles = newTripDistMph,
                    bearingDegrees = bearing,
                    cardinalDirection = degreesToCardinal(bearing),
                    altitudeMeters = 185.0 + (simSpeedKmh * 0.2),
                    accuracyMeters = 3.2f,
                    hasGpsFix = true
                )

                updateNotification(simSpeedKmh, simSpeedMph, newTripDistKm)
            }
        }
    }

    private fun startDurationTimer() {
        durationTimerJob?.cancel()
        durationTimerJob = serviceScope.launch {
            while (isActive) {
                delay(1000)
                if (isListening || _speedometerState.value.isSimulating) {
                    val now = SystemClock.elapsedRealtime()
                    val duration = (now - tripStartTimeMs) / 1000
                    var updated = _speedometerState.value.copy(tripDurationSeconds = duration)

                    // Decay stale non-zero speed to 0 when vehicle stops or signal drops
                    if (isListening && !_speedometerState.value.isSimulating && lastValidFixElapsedMs > 0L) {
                        val ageMs = now - lastValidFixElapsedMs
                        if (ageMs > SPEED_STALE_TIMEOUT_MS && updated.currentSpeedKmh > 0f) {
                            smoothedSpeedMs = 0f
                            updated = updated.copy(
                                currentSpeedKmh = 0f,
                                currentSpeedMph = 0f
                            )
                        }
                        if (ageMs > GPS_FIX_LOST_TIMEOUT_MS && updated.hasGpsFix) {
                            updated = updated.copy(hasGpsFix = false)
                        }
                    }

                    _speedometerState.value = updated
                }
            }
        }
    }

    private fun degreesToCardinal(degrees: Float): String {
        val deg = (degrees % 360 + 360) % 360
        return when (((deg + 22.5f) / 45f).toInt() % 8) {
            0 -> "N"
            1 -> "NE"
            2 -> "E"
            3 -> "SE"
            4 -> "S"
            5 -> "SW"
            6 -> "W"
            7 -> "NW"
            else -> "N"
        }
    }

    private fun buildSpeedNotification(
        speedKmh: Float,
        speedMph: Float,
        distanceKm: Float
    ): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val speedText = "${Math.round(speedKmh)} km/h · ${Math.round(speedMph)} mph"
        val distText = String.format("Trip: %.1f km (%.1f mi)", distanceKm, distanceKm * KMH_TO_MPH)

        return NotificationCompat.Builder(this, DashPlayerApp.SPEEDOMETER_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("GPS Speedometer: $speedText")
            .setContentText(distText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun updateNotification(speedKmh: Float, speedMph: Float, distanceKm: Float) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
        manager?.notify(NOTIFICATION_ID, buildSpeedNotification(speedKmh, speedMph, distanceKm))
    }

    override fun onDestroy() {
        super.onDestroy()
        stopLocationUpdates()
        durationTimerJob?.cancel()
        simulationJob?.cancel()
        serviceScope.cancel()
        wakeLock?.let {
            if (it.isHeld) it.release()
        }
        _speedometerState.value = _speedometerState.value.copy(
            isServiceRunning = false,
            currentSpeedKmh = 0f,
            currentSpeedMph = 0f
        )
    }
}
