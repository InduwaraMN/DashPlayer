package com.example.fuel

import android.content.Context
import com.example.data.FuelLogEntity
import com.example.data.PreferencesManager
import com.example.data.SpeedUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Single source of truth for the Fuel Mileage Calculator.
 * Directly receives incremental GPS distance deltas from GpsSpeedometerService
 * so mileage distance updates automatically in the foreground and background.
 */
object FuelMileageManager {

    private val _state = MutableStateFlow(FuelMileageState())
    val state: StateFlow<FuelMileageState> = _state.asStateFlow()

    @Volatile
    private var isInitialized = false

    @Synchronized
    fun init(context: Context) {
        if (isInitialized) return
        val prefs = PreferencesManager(context.applicationContext)
        val defaultUnit = if (prefs.speedUnit == SpeedUnit.MPH) FuelUnit.GALLONS else FuelUnit.LITERS
        _state.value = prefs.loadFuelMileageState(defaultUnit)
        isInitialized = true
    }

    @Synchronized
    fun onGpsDistanceDeltaKm(context: Context, deltaKm: Double) {
        if (deltaKm <= 0.0) return
        if (!isInitialized) {
            init(context)
        }
        val current = _state.value
        if (!current.isTracking) return

        val updated = current.copy(
            distanceKm = current.distanceKm + deltaKm
        )
        _state.value = updated
        PreferencesManager(context.applicationContext).saveFuelMileageState(updated)
    }

    @Synchronized
    fun startFuelAmount(context: Context, amountInSelectedUnit: Double) {
        if (amountInSelectedUnit <= 0.0) return
        init(context)
        val unit = _state.value.fuelUnit
        val liters = unit.toLiters(amountInSelectedUnit)
        val updated = _state.value.copy(
            isTracking = true,
            isTankEmptyFinalized = false,
            startFuelLiters = liters,
            addedFuelLiters = 0.0,
            distanceKm = 0.0,
            refillCount = 0,
            sessionStartedAtMs = System.currentTimeMillis(),
            lastActionMessage = String.format(
                Locale.US,
                "Started with %.1f %s · GPS distance tracking active",
                amountInSelectedUnit,
                unit.unitLabel
            )
        )
        _state.value = updated
        PreferencesManager(context.applicationContext).saveFuelMileageState(updated)
    }

    @Synchronized
    fun addFuel(context: Context, amountInSelectedUnit: Double) {
        if (amountInSelectedUnit <= 0.0) return
        init(context)
        val current = _state.value
        val unit = current.fuelUnit
        val addedLiters = unit.toLiters(amountInSelectedUnit)
        val updated = if (current.isTankEmptyFinalized) {
            current.copy(
                isTracking = true,
                isTankEmptyFinalized = false,
                startFuelLiters = addedLiters,
                addedFuelLiters = 0.0,
                distanceKm = 0.0,
                refillCount = 0,
                sessionStartedAtMs = System.currentTimeMillis(),
                lastActionMessage = String.format(
                    Locale.US,
                    "Started new tank with %.1f %s · GPS tracking active",
                    amountInSelectedUnit,
                    unit.unitLabel
                )
            )
        } else {
            current.copy(
                isTracking = true,
                isTankEmptyFinalized = false,
                addedFuelLiters = current.addedFuelLiters + addedLiters,
                refillCount = current.refillCount + 1,
                sessionStartedAtMs = if (current.sessionStartedAtMs == 0L) System.currentTimeMillis() else current.sessionStartedAtMs,
                lastActionMessage = String.format(
                    Locale.US,
                    "Added +%.1f %s (Total %.1f %s)",
                    amountInSelectedUnit,
                    unit.unitLabel,
                    unit.fromLiters(current.totalFuelLiters + addedLiters),
                    unit.unitLabel
                )
            )
        }
        _state.value = updated
        PreferencesManager(context.applicationContext).saveFuelMileageState(updated)
    }

    @Synchronized
    fun markFuelEmpty(context: Context): FuelLogEntity? {
        init(context)
        val current = _state.value
        val totalLiters = current.totalFuelLiters
        if (totalLiters <= 0.0) {
            _state.value = current.copy(
                lastActionMessage = "Enter a Start Fuel Amount or Add Fuel first"
            )
            return null
        }

        val kmPerL = if (current.distanceKm > 0.0) current.distanceKm / totalLiters else 0.0
        val unit = current.fuelUnit
        val economyDisplay = current.economyValue
        val updated = current.copy(
            isTracking = false,
            isTankEmptyFinalized = true,
            lastActionMessage = String.format(
                Locale.US,
                "Tank empty · Final mileage %.1f %s",
                economyDisplay,
                unit.economyLabel
            )
        )
        _state.value = updated
        PreferencesManager(context.applicationContext).saveFuelMileageState(updated)

        return FuelLogEntity(
            timestamp = System.currentTimeMillis(),
            startFuelLiters = current.startFuelLiters,
            addedFuelLiters = current.addedFuelLiters,
            totalFuelLiters = totalLiters,
            distanceKm = current.distanceKm,
            kmPerLiter = kmPerL,
            unitName = unit.name
        )
    }

    @Synchronized
    fun resetSession(context: Context) {
        init(context)
        val unit = _state.value.fuelUnit
        val updated = FuelMileageState(fuelUnit = unit)
        _state.value = updated
        PreferencesManager(context.applicationContext).saveFuelMileageState(updated)
    }

    @Synchronized
    fun setFuelUnit(context: Context, unit: FuelUnit) {
        init(context)
        val updated = _state.value.copy(fuelUnit = unit)
        _state.value = updated
        PreferencesManager(context.applicationContext).saveFuelMileageState(updated)
    }

    @Synchronized
    fun setManualDistance(context: Context, distanceInSelectedUnit: Double) {
        if (distanceInSelectedUnit < 0.0) return
        init(context)
        val current = _state.value
        val km = current.fuelUnit.distanceToKm(distanceInSelectedUnit)
        val updated = current.copy(
            distanceKm = km,
            lastActionMessage = String.format(
                Locale.US,
                "Distance set to %.2f %s",
                distanceInSelectedUnit,
                current.fuelUnit.distanceLabel
            )
        )
        _state.value = updated
        PreferencesManager(context.applicationContext).saveFuelMileageState(updated)
    }

    @androidx.annotation.VisibleForTesting
    @Synchronized
    fun resetForTesting(state: FuelMileageState = FuelMileageState()) {
        _state.value = state
        isInitialized = true
    }
}
