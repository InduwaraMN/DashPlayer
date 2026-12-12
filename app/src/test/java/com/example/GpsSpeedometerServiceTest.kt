package com.example

import android.location.Location
import android.location.LocationManager
import androidx.test.core.app.ApplicationProvider
import com.example.data.SpeedUnit
import com.example.service.GpsSpeedometerService
import com.example.speedometer.SpeedometerState
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GpsSpeedometerServiceTest {

    private lateinit var service: GpsSpeedometerService

    @Before
    fun setup() {
        service = Robolectric.buildService(GpsSpeedometerService::class.java).create().get()
        service.resetTripData()
    }

    @Test
    fun testLocationSpeedCalculationInKmhAndMph() {
        // 25.0 m/s = 90.0 km/h = ~55.92 mph
        val loc = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 37.7749
            longitude = -122.4194
            speed = 25.0f
            bearing = 90.0f
            altitude = 15.0
            accuracy = 3.0f
            time = System.currentTimeMillis()
        }

        service.onLocationChanged(loc)

        val state = GpsSpeedometerService.speedometerState.value
        assertEquals(90.0f, state.currentSpeedKmh, 0.05f)
        assertEquals(55.9234f, state.currentSpeedMph, 0.05f)
        assertEquals(90.0f, state.topSpeedKmh, 0.05f)
        assertEquals(55.9234f, state.topSpeedMph, 0.05f)
        assertTrue(state.hasGpsFix)
        assertEquals("E", state.cardinalDirection)

        // Helper methods test
        assertEquals(90.0f, state.getSpeed(SpeedUnit.KMH), 0.05f)
        assertEquals(55.9234f, state.getSpeed(SpeedUnit.MPH), 0.05f)
    }

    @Test
    fun testLocationSpeedFallbackFromDeltaDistanceAndTime() {
        val t0 = 1000000L
        val loc1 = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 0.0
            longitude = 0.0
            time = t0
        }
        service.onLocationChanged(loc1)

        // Move 100 meters north in 4 seconds -> 25 m/s -> 90 km/h
        val loc2 = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 0.000899322 // ~100m north
            longitude = 0.0
            time = t0 + 4000L // 4 seconds later
        }
        service.onLocationChanged(loc2)

        val state = GpsSpeedometerService.speedometerState.value
        assertTrue("Speed should be greater than 0", state.currentSpeedKmh > 0f)
        assertTrue("Speed in mph should be greater than 0", state.currentSpeedMph > 0f)
        assertEquals(state.currentSpeedKmh * 0.621371f, state.currentSpeedMph, 0.1f)
    }

    @Test
    fun testTripReset() {
        val loc = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 37.7749
            longitude = -122.4194
            speed = 30.0f
            time = System.currentTimeMillis()
        }
        service.onLocationChanged(loc)

        var state = GpsSpeedometerService.speedometerState.value
        assertTrue(state.topSpeedKmh > 0f)

        service.resetTripData()
        state = GpsSpeedometerService.speedometerState.value
        assertEquals(0f, state.topSpeedKmh, 0.001f)
        assertEquals(0f, state.topSpeedMph, 0.001f)
        assertEquals(0f, state.tripDistanceKm, 0.001f)
        assertEquals(0f, state.tripDistanceMiles, 0.001f)
    }

    @Test
    fun testNetworkProviderAndLowAccuracyRejected() {
        val t0 = 2000000L
        val validGps = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 37.7749
            longitude = -122.4194
            speed = 20.0f // 72 km/h
            accuracy = 4.0f
            time = t0
        }
        service.onLocationChanged(validGps)
        assertEquals(72.0f, GpsSpeedometerService.speedometerState.value.currentSpeedKmh, 0.1f)

        // Coarse network fix jumping miles away should be ignored
        val networkFix = Location(LocationManager.NETWORK_PROVIDER).apply {
            latitude = 37.9000
            longitude = -122.6000
            accuracy = 15.0f
            time = t0 + 1000L
        }
        service.onLocationChanged(networkFix)
        assertEquals(72.0f, GpsSpeedometerService.speedometerState.value.currentSpeedKmh, 0.1f)
        assertEquals(0f, GpsSpeedometerService.speedometerState.value.tripDistanceKm, 0.001f)

        // Low-accuracy GPS fix (60m) should also be rejected
        val noisyGps = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 37.7755
            longitude = -122.4200
            speed = 40.0f
            accuracy = 60.0f
            time = t0 + 2000L
        }
        service.onLocationChanged(noisyGps)
        assertEquals(72.0f, GpsSpeedometerService.speedometerState.value.currentSpeedKmh, 0.1f)
    }

    @Test
    fun testStationaryDeadbandClampsJitterToZero() {
        val t0 = 3000000L
        val jitterLoc = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 37.7749
            longitude = -122.4194
            speed = 0.25f // ~0.9 km/h stationary noise
            accuracy = 5.0f
            time = t0
        }
        service.onLocationChanged(jitterLoc)

        val state = GpsSpeedometerService.speedometerState.value
        assertEquals(0f, state.currentSpeedKmh, 0.001f)
        assertEquals(0f, state.currentSpeedMph, 0.001f)
    }

    @Test
    fun testDialTickConfigAutoScaling() {
        val low = com.example.ui.components.calculateDialTickConfig(80)
        assertEquals(80, low.maxSpeed)
        assertEquals(10, low.majorStep)
        assertEquals(8, low.majorCount)

        val standard = com.example.ui.components.calculateDialTickConfig(200)
        assertEquals(200, standard.maxSpeed)
        assertEquals(20, standard.majorStep)
        assertEquals(10, standard.majorCount)

        val sport300 = com.example.ui.components.calculateDialTickConfig(300)
        assertEquals(300, sport300.maxSpeed)
        assertEquals(30, sport300.majorStep)
        assertEquals(10, sport300.majorCount)

        val high320 = com.example.ui.components.calculateDialTickConfig(320)
        assertEquals(320, high320.maxSpeed)
        assertEquals(40, high320.majorStep)
        assertEquals(8, high320.majorCount)
    }

    @Test
    fun testMaxSpeedPreferencePersistence() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = com.example.data.PreferencesManager(app)
        prefs.speedUnit = SpeedUnit.KMH
        assertEquals(200, prefs.maxSpeedScale)

        prefs.maxSpeedScale = 260
        assertEquals(260, prefs.maxSpeedScale)
    }

    @Test
    fun testStartAndStopTripData() {
        val loc = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 37.7749
            longitude = -122.4194
            speed = 20.0f
            accuracy = 4.0f
            time = System.currentTimeMillis()
        }
        service.onLocationChanged(loc)
        assertTrue(GpsSpeedometerService.speedometerState.value.topSpeedKmh > 0f)

        service.startTripData()
        val started = GpsSpeedometerService.speedometerState.value
        assertTrue("Trip should be active after startTripData", started.isTripActive)
        assertEquals(0f, started.topSpeedKmh, 0.001f)
        assertEquals(0f, started.tripDistanceKm, 0.001f)

        service.stopTripData()
        val stopped = GpsSpeedometerService.speedometerState.value
        assertFalse("Trip should be inactive after stopTripData", stopped.isTripActive)
        assertEquals(0f, stopped.topSpeedKmh, 0.001f)
    }

    @Test
    fun testFuelMileageAutoAccumulatesGpsDistanceAndSurvivesTripReset() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        com.example.fuel.FuelMileageManager.resetForTesting()
        com.example.fuel.FuelMileageManager.startFuelAmount(app, 20.0)

        val t0 = 5_000_000L
        val loc1 = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 37.7749
            longitude = -122.4194
            speed = 20.0f
            accuracy = 4.0f
            time = t0
        }
        service.onLocationChanged(loc1)

        // ~1.0 km north in 50 seconds (20 m/s = 72 km/h)
        val loc2 = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 37.7839
            longitude = -122.4194
            speed = 20.0f
            accuracy = 4.0f
            time = t0 + 50_000L
        }
        service.onLocationChanged(loc2)

        val distAfterFirstLeg = com.example.fuel.FuelMileageManager.state.value.distanceKm
        assertTrue("GPS distance should auto-accumulate (~1 km)", distAfterFirstLeg in 0.90..1.10)

        // Resetting trip odometer should NOT wipe active fuel mileage distance
        service.resetTripData()
        assertEquals(0f, GpsSpeedometerService.speedometerState.value.tripDistanceKm, 0.001f)
        assertEquals(
            distAfterFirstLeg,
            com.example.fuel.FuelMileageManager.state.value.distanceKm,
            0.001
        )
    }
}
