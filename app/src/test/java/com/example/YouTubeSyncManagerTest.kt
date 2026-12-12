package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.sync.SyncPlaybackMode
import com.example.sync.YouTubeSyncManager
import com.example.sync.YouTubeSyncState
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YouTubeSyncManagerTest {

    private lateinit var app: Application

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun testDefaultSyncState() {
        val state = YouTubeSyncManager.syncState.value
        assertNotNull(state)
        assertEquals(SyncPlaybackMode.AUTO, state.playbackMode)
    }

    @Test
    fun testModeSwitching() {
        YouTubeSyncManager.setPlaybackMode(SyncPlaybackMode.YOUTUBE_APP)
        assertEquals(SyncPlaybackMode.YOUTUBE_APP, YouTubeSyncManager.syncState.value.playbackMode)

        YouTubeSyncManager.setPlaybackMode(SyncPlaybackMode.YOUTUBE_MUSIC)
        assertEquals(SyncPlaybackMode.YOUTUBE_MUSIC, YouTubeSyncManager.syncState.value.playbackMode)

        YouTubeSyncManager.setPlaybackMode(SyncPlaybackMode.AUTO)
        assertEquals(SyncPlaybackMode.AUTO, YouTubeSyncManager.syncState.value.playbackMode)
    }

    @Test
    fun testExtractVideoId() {
        assertEquals("dQw4w9WgXcQ", YouTubeSyncManager.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YouTubeSyncManager.extractVideoId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YouTubeSyncManager.extractVideoId("https://youtube.com/shorts/dQw4w9WgXcQ"))
        assertNull(YouTubeSyncManager.extractVideoId("chill driving beats"))
    }

    @Test
    fun testDemoSyncToggle() {
        // Toggle on
        YouTubeSyncManager.toggleDemoSync()
        val activeState = YouTubeSyncManager.syncState.value
        assertTrue("Demo sync should be active", activeState.isSimulated)
        assertTrue("Live sync flag should be true", activeState.isSyncedWithApp)
        assertTrue("Title should be non-empty", activeState.title.isNotBlank())
        assertTrue("Duration should be > 0", activeState.durationMs > 0)

        // Toggle off
        YouTubeSyncManager.toggleDemoSync()
        val offState = YouTubeSyncManager.syncState.value
        assertFalse("Demo sync should be turned off", offState.isSimulated)
    }

    @Test
    fun testTimeFormatting() {
        val state = YouTubeSyncState(
            currentPositionMs = 65000L,
            durationMs = 215000L
        )
        assertEquals("01:05", state.formattedCurrentTime)
        assertEquals("03:35", state.formattedDuration)
    }

    @Test
    fun testVideoResolverHtmlExtraction() {
        val sampleHtml = """
            {"videoId":"dQw4w9WgXcQ","title":"Track 1"}
            {"videoId":"dQw4w9WgXcQ","title":"Duplicate"}
            {"videoId":"9bZkp7q19f0","title":"Track 2"}
        """.trimIndent()
        val ids = com.example.sync.YouTubeVideoResolver.extractIdsFromHtml(sampleHtml)
        assertEquals(listOf("dQw4w9WgXcQ", "9bZkp7q19f0"), ids)
    }

    @Test
    fun testInAppPlaybackAndVideoToggles() {
        assertTrue(YouTubeSyncManager.syncState.value.inAppPlaybackEnabled)
        YouTubeSyncManager.setInAppPlaybackEnabled(false)
        assertFalse(YouTubeSyncManager.syncState.value.inAppPlaybackEnabled)
        YouTubeSyncManager.setInAppPlaybackEnabled(true)
        assertTrue(YouTubeSyncManager.syncState.value.inAppPlaybackEnabled)

        val initialShowVideo = YouTubeSyncManager.syncState.value.showInAppVideo
        YouTubeSyncManager.toggleShowInAppVideo()
        assertEquals(!initialShowVideo, YouTubeSyncManager.syncState.value.showInAppVideo)
        YouTubeSyncManager.toggleShowInAppVideo()
        assertEquals(initialShowVideo, YouTubeSyncManager.syncState.value.showInAppVideo)
    }

    @Test
    fun testDemoPauseAndUnpauseViaTogglePlayPause() {
        YouTubeSyncManager.toggleDemoSync(enable = true)
        assertTrue(YouTubeSyncManager.syncState.value.isEffectivelyPlaying)

        YouTubeSyncManager.togglePlayPause()
        assertFalse("Demo playback should pause", YouTubeSyncManager.syncState.value.isEffectivelyPlaying)

        YouTubeSyncManager.togglePlayPause()
        assertTrue("Demo playback should unpause", YouTubeSyncManager.syncState.value.isEffectivelyPlaying)

        YouTubeSyncManager.toggleDemoSync(enable = false)
    }

    @Test
    fun testInAppPauseAndUnpauseViaTogglePlayPause() {
        YouTubeSyncManager.init(app)
        YouTubeSyncManager.updateStateForTesting(
            YouTubeSyncState(
                title = "Test Driving Track",
                artistOrChannel = "Test Artist",
                isTakenOverInApp = true,
                isInAppPlaying = true,
                inAppVideoId = "dQw4w9WgXcQ"
            )
        )

        assertTrue(YouTubeSyncManager.syncState.value.isEffectivelyPlaying)

        // Pause from media card
        YouTubeSyncManager.togglePlayPause()
        assertFalse("In-app playback should pause", YouTubeSyncManager.syncState.value.isEffectivelyPlaying)
        assertFalse(YouTubeSyncManager.syncState.value.isInAppPlaying)

        // Unpause from media card
        YouTubeSyncManager.togglePlayPause()
        assertTrue("In-app playback should unpause", YouTubeSyncManager.syncState.value.isEffectivelyPlaying)
        assertTrue(YouTubeSyncManager.syncState.value.isInAppPlaying)

        YouTubeSyncManager.updateStateForTesting(YouTubeSyncState())
    }

    @Test
    fun testExternalPauseAndUnpauseWithInAppErrorFallback() {
        YouTubeSyncManager.init(app)
        YouTubeSyncManager.updateStateForTesting(
            YouTubeSyncState(
                title = "Restricted Track",
                artistOrChannel = "Artist",
                isTakenOverInApp = true,
                isInAppPlaying = false,
                isAppPlaying = false,
                inAppVideoId = "dQw4w9WgXcQ",
                inAppError = "Playback restricted by uploader (Error 150)"
            )
        )

        // Unpause should fall back cleanly to external playback and clear error/taken-over state
        YouTubeSyncManager.togglePlayPause()
        val resumed = YouTubeSyncManager.syncState.value
        assertFalse("Taken-over flag should reset on embed error fallback", resumed.isTakenOverInApp)
        assertNull("In-app error should clear on external resume", resumed.inAppError)
        assertTrue("External playback should be marked playing on unpause", resumed.isEffectivelyPlaying)

        // Subsequent pause should pause cleanly
        YouTubeSyncManager.togglePlayPause()
        assertFalse(YouTubeSyncManager.syncState.value.isEffectivelyPlaying)

        YouTubeSyncManager.updateStateForTesting(YouTubeSyncState())
    }

    @Test
    fun testExternalPauseAndUnpauseWhenInAppDisabled() {
        YouTubeSyncManager.init(app)
        YouTubeSyncManager.updateStateForTesting(
            YouTubeSyncState(
                title = "YouTube Track",
                artistOrChannel = "Channel",
                inAppPlaybackEnabled = false,
                isTakenOverInApp = false,
                isAppPlaying = true
            )
        )

        YouTubeSyncManager.togglePlayPause()
        assertFalse("External playback should pause", YouTubeSyncManager.syncState.value.isEffectivelyPlaying)

        YouTubeSyncManager.togglePlayPause()
        assertTrue("External playback should unpause", YouTubeSyncManager.syncState.value.isEffectivelyPlaying)

        YouTubeSyncManager.updateStateForTesting(YouTubeSyncState())
    }

    @Test
    fun testSpotifyAndYouTubeSourceDetection() {
        val spotifyPlaying = YouTubeSyncState(
            sourcePackage = YouTubeSyncManager.PACKAGE_SPOTIFY,
            sourceAppName = "Spotify",
            title = "Midnight City",
            artistOrChannel = "M83",
            isAppPlaying = true
        )
        assertTrue(spotifyPlaying.isSpotify)
        assertFalse(spotifyPlaying.isYouTubeSource)
        assertTrue(spotifyPlaying.isSyncedWithApp)

        val spotifyPaused = spotifyPlaying.copy(isAppPlaying = false)
        assertTrue(spotifyPaused.isSpotify)
        assertTrue(spotifyPaused.isSyncedWithApp)

        val youtubePlaying = YouTubeSyncState(
            sourcePackage = YouTubeSyncManager.PACKAGE_YOUTUBE,
            sourceAppName = "YouTube",
            title = "Roadtrip Mix",
            artistOrChannel = "Channel",
            isAppPlaying = true
        )
        assertFalse(youtubePlaying.isSpotify)
        assertTrue(youtubePlaying.isYouTubeSource)
        assertTrue(youtubePlaying.isSyncedWithApp)
    }

    @Test
    fun testSpotifyDoesNotTakeOverIntoYouTubeWebView() {
        YouTubeSyncManager.init(app)
        YouTubeSyncManager.updateStateForTesting(
            YouTubeSyncState(
                sourcePackage = YouTubeSyncManager.PACKAGE_SPOTIFY,
                sourceAppName = "Spotify",
                title = "Nightcall",
                artistOrChannel = "Kavinsky",
                inAppPlaybackEnabled = true,
                isTakenOverInApp = false,
                isAppPlaying = false
            )
        )

        var fallbackInvoked = false
        YouTubeSyncManager.takeOverPlaybackInApp(app) {
            fallbackInvoked = true
        }
        assertTrue("Spotify should not enter YouTube in-app takeover", fallbackInvoked)
        assertFalse(YouTubeSyncManager.syncState.value.isTakenOverInApp)

        // Play/Pause should directly control Spotify external state instead of YouTube WebView
        YouTubeSyncManager.play()
        assertTrue("Spotify playback should resume externally", YouTubeSyncManager.syncState.value.isAppPlaying)
        assertFalse("Spotify must stay external, not in-app YouTube WebView", YouTubeSyncManager.syncState.value.isTakenOverInApp)

        YouTubeSyncManager.pause()
        assertFalse("Spotify playback should pause cleanly", YouTubeSyncManager.syncState.value.isAppPlaying)

        YouTubeSyncManager.updateStateForTesting(YouTubeSyncState())
    }

    @Test
    fun testInAppPlayerEmbedError152FallbackHelpers() {
        assertTrue(com.example.sync.InAppYouTubePlayer.isEmbedRestrictionError(152))
        assertTrue(com.example.sync.InAppYouTubePlayer.isEmbedRestrictionError(153))
        assertTrue(com.example.sync.InAppYouTubePlayer.isEmbedRestrictionError(150))
        assertTrue(com.example.sync.InAppYouTubePlayer.isEmbedRestrictionError(101))
        assertFalse(com.example.sync.InAppYouTubePlayer.isEmbedRestrictionError(2))

        assertEquals(
            "https://com.aistudio.dashplayer.test",
            com.example.sync.InAppYouTubePlayer.buildAppOrigin("com.aistudio.dashplayer.test")
        )
        assertEquals(
            "https://m.youtube.com/watch?v=dQw4w9WgXcQ&t=45s",
            com.example.sync.InAppYouTubePlayer.buildWatchUrl("dQw4w9WgXcQ", 45)
        )
        assertEquals(
            "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
            com.example.sync.InAppYouTubePlayer.buildWatchUrl("dQw4w9WgXcQ", 0)
        )
    }
}
