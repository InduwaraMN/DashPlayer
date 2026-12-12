package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val durationSeconds: Long = 0,
    val distanceKm: Float = 0f,
    val topSpeedKmh: Float = 0f,
    val avgSpeedKmh: Float = 0f
)
