package com.example.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

data class VolumeState(
    val currentVolume: Int = 8,
    val maxVolume: Int = 15,
    val volumePercent: Int = 53,
    val isMuted: Boolean = false,
    val isSpeedCompensatedEnabled: Boolean = false,
    val outputDeviceName: String = "Speaker"
)

/**
 * Manages device media volume (AudioManager.STREAM_MUSIC) with real-time reactive StateFlow,
 * large-touch driving steppers, quick presets, mute toggle, and optional speed-compensation.
 */
class VolumeManager(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())

    private val _volumeState = MutableStateFlow(getCurrentVolumeState())
    val volumeState: StateFlow<VolumeState> = _volumeState.asStateFlow()

    private var previousNonZeroVolume: Int = 8
    private var baseSpeedCompensatedVolume: Int? = null
    private var isReceiverRegistered = false

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateVolumeState()
        }
    }

    private val volumeObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            super.onChange(selfChange)
            updateVolumeState()
        }
    }

    init {
        registerVolumeListeners()
        updateVolumeState()
    }

    private fun registerVolumeListeners() {
        try {
            val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.registerReceiver(
                    context,
                    volumeReceiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(volumeReceiver, filter)
            }
            isReceiverRegistered = true
        } catch (_: Exception) {}

        try {
            context.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                volumeObserver
            )
        } catch (_: Exception) {}
    }

    fun updateVolumeState() {
        _volumeState.value = getCurrentVolumeState()
    }

    private fun getCurrentVolumeState(): VolumeState {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max)
        val percent = ((current.toFloat() / max.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
        val isMuted = current == 0
        if (current > 0) {
            previousNonZeroVolume = current
        }

        return VolumeState(
            currentVolume = current,
            maxVolume = max,
            volumePercent = percent,
            isMuted = isMuted,
            isSpeedCompensatedEnabled = baseSpeedCompensatedVolume != null,
            outputDeviceName = getAudioOutputDevice()
        )
    }

    fun setVolume(level: Int, showSystemUi: Boolean = false) {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val clamped = level.coerceIn(0, max)
        val flags = if (showSystemUi) AudioManager.FLAG_SHOW_UI else 0
        try {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, flags)
        } catch (_: Exception) {}
        updateVolumeState()
    }

    fun setVolumePercent(percent: Int, showSystemUi: Boolean = false) {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val targetLevel = ((percent.coerceIn(0, 100) / 100f) * max).roundToInt().coerceIn(0, max)
        setVolume(targetLevel, showSystemUi)
    }

    fun increaseVolume(showSystemUi: Boolean = false) {
        val flags = if (showSystemUi) AudioManager.FLAG_SHOW_UI else 0
        try {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, flags)
        } catch (_: Exception) {}
        updateVolumeState()
    }

    fun decreaseVolume(showSystemUi: Boolean = false) {
        val flags = if (showSystemUi) AudioManager.FLAG_SHOW_UI else 0
        try {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, flags)
        } catch (_: Exception) {}
        updateVolumeState()
    }

    fun toggleMute() {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (current > 0) {
            previousNonZeroVolume = current
            setVolume(0)
        } else {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val restore = if (previousNonZeroVolume > 0) previousNonZeroVolume else (max / 2)
            setVolume(restore)
        }
    }

    fun checkSpeedCompensation(speedKmh: Float, enabled: Boolean) {
        if (!enabled) {
            baseSpeedCompensatedVolume = null
            return
        }

        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

        if (speedKmh >= 80f) {
            if (baseSpeedCompensatedVolume == null) {
                baseSpeedCompensatedVolume = current
                val boosted = (current + 2).coerceAtMost(max)
                if (boosted != current) {
                    setVolume(boosted)
                }
            }
        } else if (speedKmh < 60f && baseSpeedCompensatedVolume != null) {
            setVolume(baseSpeedCompensatedVolume ?: current)
            baseSpeedCompensatedVolume = null
        }
    }

    private fun getAudioOutputDevice(): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                val bt = devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                }
                if (bt != null) return "Bluetooth Audio"

                val wired = devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_DEVICE
                }
                if (wired != null) return "AUX / Wired"
            } catch (_: Exception) {}
        }
        return "Device Speaker"
    }

    fun release() {
        if (isReceiverRegistered) {
            try {
                context.unregisterReceiver(volumeReceiver)
                isReceiverRegistered = false
            } catch (_: Exception) {}
        }
        try {
            context.contentResolver.unregisterContentObserver(volumeObserver)
        } catch (_: Exception) {}
    }
}
