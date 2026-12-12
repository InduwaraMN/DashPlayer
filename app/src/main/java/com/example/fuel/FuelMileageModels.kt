package com.example.fuel

enum class FuelUnit(
    val unitLabel: String,
    val distanceLabel: String,
    val economyLabel: String,
    val litersPerUnit: Double,
    val milesFactorFromKm: Double
) {
    LITERS(
        unitLabel = "L",
        distanceLabel = "km",
        economyLabel = "km/L",
        litersPerUnit = 1.0,
        milesFactorFromKm = 1.0
    ),
    GALLONS(
        unitLabel = "gal",
        distanceLabel = "mi",
        economyLabel = "MPG",
        litersPerUnit = 3.785411784,
        milesFactorFromKm = 0.621371192
    );

    fun toLiters(amountInUnit: Double): Double = (amountInUnit * litersPerUnit).coerceAtLeast(0.0)

    fun fromLiters(liters: Double): Double = (liters / litersPerUnit).coerceAtLeast(0.0)

    fun distanceFromKm(km: Double): Double = (km * milesFactorFromKm).coerceAtLeast(0.0)

    fun distanceToKm(distanceInUnit: Double): Double = (distanceInUnit / milesFactorFromKm).coerceAtLeast(0.0)
}

data class FuelMileageState(
    val fuelUnit: FuelUnit = FuelUnit.LITERS,
    val isTracking: Boolean = false,
    val isTankEmptyFinalized: Boolean = false,
    val startFuelLiters: Double = 0.0,
    val addedFuelLiters: Double = 0.0,
    val distanceKm: Double = 0.0,
    val refillCount: Int = 0,
    val sessionStartedAtMs: Long = 0L,
    val lastActionMessage: String? = null
) {
    val totalFuelLiters: Double
        get() = (startFuelLiters + addedFuelLiters).coerceAtLeast(0.0)

    val startFuelDisplay: Double
        get() = fuelUnit.fromLiters(startFuelLiters)

    val addedFuelDisplay: Double
        get() = fuelUnit.fromLiters(addedFuelLiters)

    val totalFuelDisplay: Double
        get() = fuelUnit.fromLiters(totalFuelLiters)

    val distanceDisplay: Double
        get() = fuelUnit.distanceFromKm(distanceKm)

    val kmPerLiter: Double
        get() = if (totalFuelLiters > 0.0 && distanceKm > 0.0) distanceKm / totalFuelLiters else 0.0

    val economyValue: Double
        get() {
            val fuel = totalFuelDisplay
            val dist = distanceDisplay
            return if (fuel > 0.0 && dist > 0.0) dist / fuel else 0.0
        }

    val litersPer100Km: Double
        get() = if (totalFuelLiters > 0.0 && distanceKm > 0.0) (totalFuelLiters / distanceKm) * 100.0 else 0.0

    val hasAnyFuelData: Boolean
        get() = isTracking || isTankEmptyFinalized || totalFuelLiters > 0.0 || distanceKm > 0.0
}
