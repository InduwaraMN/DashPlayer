package com.example.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [TripEntity::class, FuelLogEntity::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao
    abstract fun fuelLogDao(): FuelLogDao
}
