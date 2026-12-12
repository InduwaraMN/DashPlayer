package com.example.speedometer

import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.os.Bundle
import com.example.service.GpsSpeedometerService
import kotlinx.coroutines.flow.StateFlow

/**
 * High-level manager and bridge for the LocationManager-based GpsSpeedometerService.
 * Exposes real-time speedometer state (km/h and mph) and controls GPS tracking.
 */
class SpeedometerManager(private val context: Context) : LocationListener {

    val state: StateFlow<SpeedometerState> = GpsSpeedometerService.speedometerState

    fun startListening() {
        GpsSpeedometerService.start(context)
    }

    fun stopListening() {
        GpsSpeedometerService.stop(context)
    }

    fun resetTrip() {
        GpsSpeedometerService.resetTrip(context)
    }

    fun startTrip() {
        GpsSpeedometerService.startTrip(context)
    }

    fun stopTrip() {
        GpsSpeedometerService.stopTrip(context)
    }

    fun toggleSimulation(enable: Boolean) {
        GpsSpeedometerService.toggleSimulation(context, enable)
    }

    fun release() {
        stopListening()
    }

    // LocationListener stubs for direct usage compatibility
    override fun onLocationChanged(location: Location) {}
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}
}
