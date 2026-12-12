package com.example.sync

import android.graphics.Bitmap

enum class SyncPlaybackMode(val title: String) {
    AUTO("Auto-Sync"),
    YOUTUBE_APP("YouTube"),
    YOUTUBE_MUSIC("YT Music")
}

data class DrivingMixShortcut(
    val id: String,
    val title: String,
    val query: String
)

val DEFAULT_DRIVING_MIXES = listOf(
    DrivingMixShortcut("lofi", "Lofi Driving", "lofi hip hop beats to drive to"),
    DrivingMixShortcut("synth", "Night Synthwave", "synthwave night drive mix"),
    DrivingMixShortcut("chill", "Chill Roadtrip", "chill roadtrip music playlist"),
    DrivingMixShortcut("hits", "Top Hits", "top hits driving playlist"),
    DrivingMixShortcut("jazz", "Smooth Jazz", "smooth jazz coffee shop driving")
)

data class YouTubeSyncState(
    val isConnectedToService: Boolean = false,
    val hasNotificationPermission: Boolean = false,
    val isAppPlaying: Boolean = false,
    val sourcePackage: String? = null,
    val sourceAppName: String = "YouTube",
    val sourceVideoId: String? = null,
    val title: String = "",
    val artistOrChannel: String = "",
    val albumOrCategory: String = "",
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val artworkBitmap: Bitmap? = null,
    val isYouTubeInstalled: Boolean = true,
    val isYouTubeMusicInstalled: Boolean = true,
    val playbackMode: SyncPlaybackMode = SyncPlaybackMode.AUTO,
    val isSimulated: Boolean = false,
    val lastUpdateTimeMs: Long = 0L,
    val inAppPlaybackEnabled: Boolean = true,
    val isTakenOverInApp: Boolean = false,
    val isInAppPlaying: Boolean = false,
    val inAppVideoId: String? = null,
    val isResolvingVideo: Boolean = false,
    val showInAppVideo: Boolean = true,
    val inAppError: String? = null
) {
    val isSpotify: Boolean
        get() = sourcePackage == "com.spotify.music" || sourceAppName.equals("Spotify", ignoreCase = true)

    val isYouTubeSource: Boolean
        get() = !isSpotify

    val isEffectivelyPlaying: Boolean
        get() = if (isTakenOverInApp) isInAppPlaying else isAppPlaying

    val isSyncedWithApp: Boolean
        get() = isSimulated || isTakenOverInApp || (isAppPlaying && title.isNotEmpty()) || (title.isNotEmpty() && !sourcePackage.isNullOrBlank())

    val progressFraction: Float
        get() = if (durationMs > 0) (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val formattedCurrentTime: String
        get() = formatDuration(currentPositionMs)

    val formattedDuration: String
        get() = formatDuration(durationMs)

    private fun formatDuration(millis: Long): String {
        if (millis <= 0) return "--:--"
        val totalSeconds = millis / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "%02d:%02d".format(minutes, seconds)
    }
}
