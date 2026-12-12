package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "fuel_logs")
data class FuelLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val startFuelLiters: Double = 0.0,
    val addedFuelLiters: Double = 0.0,
    val totalFuelLiters: Double = 0.0,
    val distanceKm: Double = 0.0,
    val kmPerLiter: Double = 0.0,
    val unitName: String = "LITERS"
)
