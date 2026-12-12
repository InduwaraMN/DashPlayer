package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.bluetooth.PairedBluetoothDevice
import com.example.data.*

@Composable
fun SettingsDialog(
    currentSpeedUnit: SpeedUnit,
    currentMaxSpeed: Int,
    currentSpeedLimit: Int,
    currentUiScale: UiScaleOption,
    currentTheme: CockpitThemeOption,
    isBtAutoLaunch: Boolean,
    preferredBtDevice: String,
    pairedDevices: List<PairedBluetoothDevice>,
    isKeepScreenOn: Boolean,
    isSimulationMode: Boolean,
    onSpeedUnitChange: (SpeedUnit) -> Unit,
    onMaxSpeedChange: (Int) -> Unit,
    onSpeedLimitChange: (Int) -> Unit,
    onUiScaleChange: (UiScaleOption) -> Unit,
    onThemeChange: (CockpitThemeOption) -> Unit,
    onBtAutoLaunchChange: (Boolean) -> Unit,
    onPreferredBtDeviceChange: (String) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onSimulationModeChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onOpenVolumeControl: (() -> Unit)? = null,
    onOpenYouTubeSync: (() -> Unit)? = null,
    hasMediaAccess: Boolean = false,
    onGrantMediaAccess: (() -> Unit)? = null,
    onShareApp: (() -> Unit)? = null
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .testTag("settings_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Title
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "DASHBOARD CONFIG",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                )

                // 1. Resolution & UI Scale
                SectionHeader(title = "RESOLUTION & UI SCALE", icon = Icons.Default.AspectRatio)
                Text(
                    text = "Adjust scale to perfectly fit your phone mount & screen size",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                UiScaleOption.values().forEach { scaleOption ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onUiScaleChange(scaleOption) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = scaleOption.title,
                            fontSize = 13.sp,
                            fontWeight = if (currentUiScale == scaleOption) FontWeight.Bold else FontWeight.Normal,
                            color = if (currentUiScale == scaleOption) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        RadioButton(
                            selected = currentUiScale == scaleOption,
                            onClick = { onUiScaleChange(scaleOption) },
                            colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary)
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                )

                // Default Phone UI / Home Launcher Section
                SectionHeader(title = "DEFAULT PHONE DASHBOARD / HOME", icon = Icons.Default.Home)
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Set as Default Home Launcher",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "DashPlayer is registered as an Android Home/Launcher app. Tap below to set DashPlayer as your default car infotainment home screen.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 15.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val context = androidx.compose.ui.platform.LocalContext.current
                        Button(
                            onClick = {
                                try {
                                    val homeSettings = android.content.Intent(android.provider.Settings.ACTION_HOME_SETTINGS).apply {
                                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(homeSettings)
                                } catch (_: Exception) {
                                    try {
                                        val settings = android.content.Intent(android.provider.Settings.ACTION_SETTINGS).apply {
                                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(settings)
                                    } catch (_: Exception) {}
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().height(38.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("OPEN DEFAULT HOME APP SETTINGS", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                )

                // 2. Bluetooth Auto-Start
                SectionHeader(title = "BLUETOOTH AUTO-START", icon = Icons.Default.Bluetooth)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-launch on Car BT",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Starts DashPlayer immediately when car connects",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isBtAutoLaunch,
                        onCheckedChange = onBtAutoLaunchChange,
                        colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                    )
                }

                if (isBtAutoLaunch && pairedDevices.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Trigger Device:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    pairedDevices.forEach { device ->
                        val isSelected = preferredBtDevice == device.address
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPreferredBtDeviceChange(device.address) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = device.name,
                                fontSize = 12.sp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            RadioButton(
                                selected = isSelected,
                                onClick = { onPreferredBtDeviceChange(device.address) },
                                colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                )

                // 3. Speed Unit, Max Speed Scale & Speed Limit
                SectionHeader(title = "SPEEDOMETER UNITS, SCALE & LIMIT", icon = Icons.Default.Speed)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SpeedUnit.values().forEach { unit ->
                        FilterChip(
                            selected = currentSpeedUnit == unit,
                            onClick = { onSpeedUnitChange(unit) },
                            label = { Text(unit.label.uppercase(), fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val minScale = 60
                val maxScale = if (currentSpeedUnit == SpeedUnit.KMH) 320 else 220
                val scaleSteps = ((maxScale - minScale) / 20) - 1
                val clampedMaxSpeed = currentMaxSpeed.coerceIn(minScale, maxScale)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Max Speed Scale",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$clampedMaxSpeed ${currentSpeedUnit.label}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("max_speed_value_text")
                    )
                }
                Slider(
                    value = clampedMaxSpeed.toFloat(),
                    onValueChange = { raw ->
                        val snapped = (kotlin.math.round(raw / 20f) * 20).toInt().coerceIn(minScale, maxScale)
                        onMaxSpeedChange(snapped)
                    },
                    valueRange = minScale.toFloat()..maxScale.toFloat(),
                    steps = scaleSteps.coerceAtLeast(0),
                    modifier = Modifier.testTag("max_speed_slider"),
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary)
                )

                val presets = if (currentSpeedUnit == SpeedUnit.KMH) {
                    listOf(120, 160, 200, 240, 300)
                } else {
                    listOf(80, 100, 120, 140, 180)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = clampedMaxSpeed == preset,
                            onClick = { onMaxSpeedChange(preset) },
                            label = {
                                Text(
                                    text = "$preset",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("max_speed_preset_$preset")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val limitUpper = clampedMaxSpeed.coerceAtLeast(100)
                val clampedLimit = currentSpeedLimit.coerceIn(0, limitUpper)
                val limitSteps = (limitUpper / 10 - 1).coerceAtLeast(0)

                Text(
                    text = "Speed Limit Alert: " + if (clampedLimit > 0) "$clampedLimit ${currentSpeedUnit.label}" else "Disabled",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = clampedLimit.toFloat(),
                    onValueChange = { raw ->
                        val snapped = (kotlin.math.round(raw / 10f) * 10).toInt().coerceIn(0, limitUpper)
                        onSpeedLimitChange(snapped)
                    },
                    valueRange = 0f..limitUpper.toFloat(),
                    steps = limitSteps,
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary)
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                )

                // 4. Cockpit Theme
                SectionHeader(title = "COCKPIT COLOR THEME", icon = Icons.Default.Palette)
                CockpitThemeOption.values().forEach { themeOpt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onThemeChange(themeOpt) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = themeOpt.title,
                            fontSize = 13.sp,
                            fontWeight = if (currentTheme == themeOpt) FontWeight.Bold else FontWeight.Normal,
                            color = if (currentTheme == themeOpt) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        RadioButton(
                            selected = currentTheme == themeOpt,
                            onClick = { onThemeChange(themeOpt) },
                            colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary)
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                )

                // Audio & Driving Volume
                SectionHeader(title = "AUDIO & DRIVING VOLUME", icon = Icons.AutoMirrored.Filled.VolumeUp)
                Text(
                    text = "High-touch driving volume controls, presets, mute toggle & speed compensation",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                if (onOpenVolumeControl != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenVolumeControl()
                        },
                        modifier = Modifier.fillMaxWidth().height(40.dp).testTag("settings_open_volume_btn"),
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ADJUST DRIVING VOLUME",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                )

                // 5. Keep Screen Awake & GPS Simulation
                SectionHeader(title = "DRIVING & SYSTEM", icon = Icons.Default.DirectionsCar)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Keep Screen On Always",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Switch(
                        checked = isKeepScreenOn,
                        onCheckedChange = onKeepScreenOnChange,
                        colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "GPS Driving Simulation",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Simulates realistic speed for testing",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isSimulationMode,
                        onCheckedChange = onSimulationModeChange,
                        colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                SectionHeader(title = "YOUTUBE APP INTEGRATION", icon = Icons.Default.SmartDisplay)
                Spacer(modifier = Modifier.height(6.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (hasMediaAccess) {
                        Color(0xFF1B5E20).copy(alpha = 0.2f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    },
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (hasMediaAccess) Color(0xFF4CAF50).copy(alpha = 0.4f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onGrantMediaAccess?.invoke() }
                        .testTag("settings_grant_media_access_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Media / Notification Access",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (hasMediaAccess) {
                                    "Granted — YouTube playback sync is enabled"
                                } else {
                                    "Required to mirror YouTube track info & controls"
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (hasMediaAccess) Color(0xFF4CAF50).copy(alpha = 0.25f) else MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = if (hasMediaAccess) "ACTIVE" else "GRANT",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (hasMediaAccess) Color(0xFF81C784) else MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            onOpenYouTubeSync?.invoke()
                        }
                        .testTag("settings_open_yt_sync_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("YouTube & YT Music Live Sync", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Configure preferred app source & test demo sync", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                SectionHeader(title = "SHARE APP", icon = Icons.Default.Share)
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onShareApp?.invoke()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("settings_share_app_btn"),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "SHARE DASHPLAYER APP",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("SAVE & RETURN TO DASHBOARD", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, icon: ImageVector) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(bottom = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 1.sp
        )
    }
}
