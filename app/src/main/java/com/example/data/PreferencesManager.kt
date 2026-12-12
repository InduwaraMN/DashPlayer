package com.example.data

import android.content.Context
import android.content.SharedPreferences

enum class SpeedUnit(val label: String, val factorFromKmh: Float) {
    KMH("km/h", 1.0f),
    MPH("mph", 0.621371f)
}

enum class UiScaleOption(val title: String, val scaleFactor: Float) {
    AUTO("Auto (Screen Adaptive)", 1.0f),
    COMPACT("Compact (High Info)", 0.85f),
    STANDARD("Standard (100%)", 1.0f),
    LARGE("Large (Big Buttons)", 1.2f),
    EXTRA_LARGE("Glove Mode (140%)", 1.4f)
}

enum class CockpitThemeOption(val title: String) {
    CYAN_NEON("Cyber Cyan"),
    AMBER_VINTAGE("Cockpit Amber"),
    RACING_RED("Racing Red"),
    EMERALD_GREEN("Night Emerald"),
    AMOLED_STEALTH("AMOLED Pure Black")
}

class PreferencesManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("dashplayer_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_SPEED_UNIT = "speed_unit"
        private const val KEY_MAX_SPEED_SCALE = "max_speed_scale"
        private const val KEY_SPEED_LIMIT = "speed_limit"
        private const val KEY_UI_SCALE = "ui_scale"
        private const val KEY_COCKPIT_THEME = "cockpit_theme"
        private const val KEY_BT_AUTO_LAUNCH = "bt_auto_launch"
        private const val KEY_BT_PREFERRED_DEVICE = "bt_preferred_device"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_HUD_MODE = "hud_mode"
        private const val KEY_SIMULATION_MODE = "simulation_mode"
        private const val KEY_SPEED_COMPENSATED_VOL = "speed_compensated_volume"
        private const val KEY_MEDIA_ACCESS_PROMPT_DISMISSED = "media_access_prompt_dismissed"
        private const val KEY_FUEL_UNIT = "fuel_unit"
        private const val KEY_FUEL_TRACKING = "fuel_tracking"
        private const val KEY_FUEL_FINALIZED = "fuel_finalized"
        private const val KEY_FUEL_START_LITERS = "fuel_start_liters"
        private const val KEY_FUEL_ADDED_LITERS = "fuel_added_liters"
        private const val KEY_FUEL_DISTANCE_KM = "fuel_distance_km"
        private const val KEY_FUEL_REFILL_COUNT = "fuel_refill_count"
        private const val KEY_FUEL_STARTED_AT = "fuel_started_at"
    }

    var speedUnit: SpeedUnit
        get() = try {
            SpeedUnit.valueOf(prefs.getString(KEY_SPEED_UNIT, SpeedUnit.KMH.name) ?: SpeedUnit.KMH.name)
        } catch (_: Exception) {
            SpeedUnit.KMH
        }
        set(value) = prefs.edit().putString(KEY_SPEED_UNIT, value.name).apply()

    var speedLimitKmh: Int
        get() = prefs.getInt(KEY_SPEED_LIMIT, 0)
        set(value) = prefs.edit().putInt(KEY_SPEED_LIMIT, value).apply()

    var maxSpeedScale: Int
        get() {
            val defaultMax = if (speedUnit == SpeedUnit.KMH) 200 else 140
            val saved = prefs.getInt(KEY_MAX_SPEED_SCALE, defaultMax)
            return if (saved > 0) saved else defaultMax
        }
        set(value) = prefs.edit().putInt(KEY_MAX_SPEED_SCALE, value).apply()

    var uiScale: UiScaleOption
        get() = try {
            UiScaleOption.valueOf(prefs.getString(KEY_UI_SCALE, UiScaleOption.AUTO.name) ?: UiScaleOption.AUTO.name)
        } catch (_: Exception) {
            UiScaleOption.AUTO
        }
        set(value) = prefs.edit().putString(KEY_UI_SCALE, value.name).apply()

    var cockpitTheme: CockpitThemeOption
        get() = try {
            CockpitThemeOption.valueOf(prefs.getString(KEY_COCKPIT_THEME, CockpitThemeOption.CYAN_NEON.name) ?: CockpitThemeOption.CYAN_NEON.name)
        } catch (_: Exception) {
            CockpitThemeOption.CYAN_NEON
        }
        set(value) = prefs.edit().putString(KEY_COCKPIT_THEME, value.name).apply()

    var isBtAutoLaunchEnabled: Boolean
        get() = prefs.getBoolean(KEY_BT_AUTO_LAUNCH, true)
        set(value) = prefs.edit().putBoolean(KEY_BT_AUTO_LAUNCH, value).apply()

    var preferredBtDevice: String
        get() = prefs.getString(KEY_BT_PREFERRED_DEVICE, "ANY") ?: "ANY"
        set(value) = prefs.edit().putString(KEY_BT_PREFERRED_DEVICE, value).apply()

    var isKeepScreenOn: Boolean
        get() = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true)
        set(value) = prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, value).apply()

    var isHudMode: Boolean
        get() = prefs.getBoolean(KEY_HUD_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_HUD_MODE, value).apply()

    var isSimulationMode: Boolean
        get() = prefs.getBoolean(KEY_SIMULATION_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_SIMULATION_MODE, value).apply()

    var isSpeedCompensatedVolume: Boolean
        get() = prefs.getBoolean(KEY_SPEED_COMPENSATED_VOL, false)
        set(value) = prefs.edit().putBoolean(KEY_SPEED_COMPENSATED_VOL, value).apply()

    var isMediaAccessPromptDismissed: Boolean
        get() = prefs.getBoolean(KEY_MEDIA_ACCESS_PROMPT_DISMISSED, false)
        set(value) = prefs.edit().putBoolean(KEY_MEDIA_ACCESS_PROMPT_DISMISSED, value).apply()

    fun loadFuelMileageState(defaultUnit: com.example.fuel.FuelUnit): com.example.fuel.FuelMileageState {
        val unit = try {
            val saved = prefs.getString(KEY_FUEL_UNIT, null)
            if (saved != null) com.example.fuel.FuelUnit.valueOf(saved) else defaultUnit
        } catch (_: Exception) {
            defaultUnit
        }
        return com.example.fuel.FuelMileageState(
            fuelUnit = unit,
            isTracking = prefs.getBoolean(KEY_FUEL_TRACKING, false),
            isTankEmptyFinalized = prefs.getBoolean(KEY_FUEL_FINALIZED, false),
            startFuelLiters = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_FUEL_START_LITERS, java.lang.Double.doubleToRawLongBits(0.0))),
            addedFuelLiters = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_FUEL_ADDED_LITERS, java.lang.Double.doubleToRawLongBits(0.0))),
            distanceKm = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_FUEL_DISTANCE_KM, java.lang.Double.doubleToRawLongBits(0.0))),
            refillCount = prefs.getInt(KEY_FUEL_REFILL_COUNT, 0),
            sessionStartedAtMs = prefs.getLong(KEY_FUEL_STARTED_AT, 0L)
        )
    }

    fun saveFuelMileageState(state: com.example.fuel.FuelMileageState) {
        prefs.edit()
            .putString(KEY_FUEL_UNIT, state.fuelUnit.name)
            .putBoolean(KEY_FUEL_TRACKING, state.isTracking)
            .putBoolean(KEY_FUEL_FINALIZED, state.isTankEmptyFinalized)
            .putLong(KEY_FUEL_START_LITERS, java.lang.Double.doubleToRawLongBits(state.startFuelLiters))
            .putLong(KEY_FUEL_ADDED_LITERS, java.lang.Double.doubleToRawLongBits(state.addedFuelLiters))
            .putLong(KEY_FUEL_DISTANCE_KM, java.lang.Double.doubleToRawLongBits(state.distanceKm))
            .putInt(KEY_FUEL_REFILL_COUNT, state.refillCount)
            .putLong(KEY_FUEL_STARTED_AT, state.sessionStartedAtMs)
            .apply()
    }
}
