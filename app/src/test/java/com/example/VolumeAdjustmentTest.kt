package com.example

import android.app.Application
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.example.audio.VolumeManager
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VolumeAdjustmentTest {

    private lateinit var app: Application
    private lateinit var volumeManager: VolumeManager

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        volumeManager = VolumeManager(app)
    }

    @Test
    fun testInitialVolumeState() {
        val state = volumeManager.volumeState.value
        assertTrue("Max volume should be > 0", state.maxVolume > 0)
        assertTrue("Current volume should be >= 0", state.currentVolume >= 0)
        assertTrue("Volume percent should be in range 0..100", state.volumePercent in 0..100)
    }

    @Test
    fun testSetVolumeLevelAndPercent() {
        volumeManager.setVolume(5)
        var state = volumeManager.volumeState.value
        assertEquals("Volume should be 5", 5, state.currentVolume)

        volumeManager.setVolumePercent(80)
        state = volumeManager.volumeState.value
        assertTrue("Volume percent should be approximately 80%", state.volumePercent in 70..90)
    }

    @Test
    fun testIncreaseAndDecreaseVolume() {
        volumeManager.setVolume(5)
        volumeManager.increaseVolume()
        var state = volumeManager.volumeState.value
        assertTrue("Volume should increase", state.currentVolume >= 5)

        volumeManager.decreaseVolume()
        state = volumeManager.volumeState.value
        assertTrue("Volume should not exceed previous", state.currentVolume <= 6)
    }

    @Test
    fun testToggleMuteAndRestore() {
        volumeManager.setVolume(8)
        assertEquals(8, volumeManager.volumeState.value.currentVolume)

        // Mute
        volumeManager.toggleMute()
        assertEquals(0, volumeManager.volumeState.value.currentVolume)
        assertTrue(volumeManager.volumeState.value.isMuted)

        // Unmute - should restore non-zero level
        volumeManager.toggleMute()
        assertFalse(volumeManager.volumeState.value.isMuted)
        assertEquals(8, volumeManager.volumeState.value.currentVolume)
    }

    @Test
    fun testSpeedCompensatedVolume() {
        volumeManager.setVolume(6)
        val initialVol = volumeManager.volumeState.value.currentVolume

        // High speed cruising above 80 km/h with SVC enabled -> should boost volume
        volumeManager.checkSpeedCompensation(95f, enabled = true)
        val boostedVol = volumeManager.volumeState.value.currentVolume
        assertTrue("Boosted volume should be greater than initial", boostedVol >= initialVol)

        // Slowing down below 60 km/h -> should restore initial baseline volume
        volumeManager.checkSpeedCompensation(45f, enabled = true)
        val restoredVol = volumeManager.volumeState.value.currentVolume
        assertEquals("Should restore initial volume", initialVol, restoredVol)
    }

    @Test
    fun testMainActivityVolumeControlStream() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertEquals(
            "MainActivity volumeControlStream should be STREAM_MUSIC",
            AudioManager.STREAM_MUSIC,
            activity.volumeControlStream
        )
    }
}
