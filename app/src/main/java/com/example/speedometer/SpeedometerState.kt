package com.example.speedometer

import com.example.data.SpeedUnit

data class SpeedometerState(
    val currentSpeedKmh: Float = 0f,
    val currentSpeedMph: Float = 0f,
    val topSpeedKmh: Float = 0f,
    val topSpeedMph: Float = 0f,
    val avgSpeedKmh: Float = 0f,
    val avgSpeedMph: Float = 0f,
    val tripDistanceKm: Float = 0f,
    val tripDistanceMiles: Float = 0f,
    val bearingDegrees: Float = 0f,
    val cardinalDirection: String = "--",
    val altitudeMeters: Double = 0.0,
    val accuracyMeters: Float = 0f,
    val hasGpsFix: Boolean = false,
    val tripDurationSeconds: Long = 0L,
    val isTripActive: Boolean = false,
    val isSimulating: Boolean = false,
    val isServiceRunning: Boolean = false
) {
    fun getSpeed(unit: SpeedUnit): Float {
        return if (unit == SpeedUnit.KMH) currentSpeedKmh else currentSpeedMph
    }

    fun getTopSpeed(unit: SpeedUnit): Float {
        return if (unit == SpeedUnit.KMH) topSpeedKmh else topSpeedMph
    }

    fun getAvgSpeed(unit: SpeedUnit): Float {
        return if (unit == SpeedUnit.KMH) avgSpeedKmh else avgSpeedMph
    }

    fun getDistance(unit: SpeedUnit): Float {
        return if (unit == SpeedUnit.KMH) tripDistanceKm else tripDistanceMiles
    }
}
