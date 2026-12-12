package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.room.Room
import com.example.data.AppDatabase

class DashPlayerApp : Application() {

    companion object {
        const val MEDIA_CHANNEL_ID = "dash_player_media_channel"
        const val SPEEDOMETER_CHANNEL_ID = "dash_player_speedometer_channel"
        lateinit var instance: DashPlayerApp
            private set
        lateinit var database: AppDatabase
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        database = Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "dashplayer_db"
        ).fallbackToDestructiveMigration().build()

        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)

            val mediaChannel = NotificationChannel(
                MEDIA_CHANNEL_ID,
                "DashPlayer Background Audio",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows media controls for YouTube background playback"
                setShowBadge(false)
            }
            manager?.createNotificationChannel(mediaChannel)

            val speedChannel = NotificationChannel(
                SPEEDOMETER_CHANNEL_ID,
                "DashPlayer GPS Speedometer",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live vehicle speed and trip data"
                setShowBadge(false)
            }
            manager?.createNotificationChannel(speedChannel)
        }
    }
}
