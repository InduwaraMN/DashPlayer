package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.FuelLogEntity
import com.example.fuel.FuelMileageState
import com.example.fuel.FuelUnit
import com.example.speedometer.SpeedometerState
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun FuelMileageDialog(
    fuelState: FuelMileageState,
    fuelLogs: List<FuelLogEntity>,
    speedState: SpeedometerState = SpeedometerState(),
    onStartFuelAmount: (Double) -> Unit,
    onAddFuel: (Double) -> Unit,
    onFuelEmpty: () -> Unit,
    onResetSession: () -> Unit,
    onChangeFuelUnit: (FuelUnit) -> Unit,
    onSetManualDistance: (Double) -> Unit,
    onDeleteFuelLog: (Long) -> Unit,
    onClearAllFuelLogs: () -> Unit,
    onDismiss: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val unit = fuelState.fuelUnit
    val defaultInput = remember(unit) { if (unit == FuelUnit.LITERS) "20" else "5" }
    var fuelAmountInput by remember { mutableStateOf(defaultInput) }
    var showDistanceEditor by remember { mutableStateOf(false) }
    var manualDistanceInput by remember(fuelState.distanceDisplay) {
        mutableStateOf(
            if (fuelState.distanceDisplay > 0.0) {
                String.format(Locale.US, "%.2f", fuelState.distanceDisplay)
            } else {
                ""
            }
        )
    }

    val parsedFuelAmount = fuelAmountInput.trim().replace(',', '.').toDoubleOrNull()
    val isValidFuelInput = parsedFuelAmount != null && parsedFuelAmount > 0.0
    val presets = if (unit == FuelUnit.LITERS) listOf(5, 10, 20, 30, 40, 50) else listOf(2, 5, 10, 15, 20)
    val dateFormat = remember { SimpleDateFormat("MMM dd, yyyy · HH:mm", Locale.getDefault()) }

    val accentColor = when {
        fuelState.isTankEmptyFinalized -> Color(0xFFFFB300)
        fuelState.isTracking -> Color(0xFF4CAF50)
        else -> MaterialTheme.colorScheme.primary
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .heightIn(max = 680.dp)
                .wrapContentHeight()
                .testTag("fuel_mileage_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Header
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
                            imageVector = Icons.Default.LocalGasStation,
                            contentDescription = "Fuel Mileage",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "FUEL MILEAGE",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = unit == FuelUnit.LITERS,
                            onClick = { onChangeFuelUnit(FuelUnit.LITERS) },
                            label = { Text("L · km/L", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier
                                .height(30.dp)
                                .testTag("fuel_unit_liters_chip")
                        )
                        FilterChip(
                            selected = unit == FuelUnit.GALLONS,
                            onClick = { onChangeFuelUnit(FuelUnit.GALLONS) },
                            label = { Text("gal · MPG", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier
                                .height(30.dp)
                                .testTag("fuel_unit_gallons_chip")
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_fuel_dialog_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Hero Mileage Summary Card
                    Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("fuel_hero_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                accentColor.copy(alpha = 0.14f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(accentColor)
                                        )
                                        Text(
                                            text = when {
                                                fuelState.isTankEmptyFinalized -> "FUEL EMPTY · FINAL MILEAGE"
                                                fuelState.isTracking -> "GPS AUTO-DISTANCE ACTIVE"
                                                else -> "READY TO CALCULATE"
                                            },
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = accentColor,
                                            letterSpacing = 0.6.sp
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        val gpsPillColor = when {
                                            speedState.isSimulating -> Color(0xFFFF9800)
                                            speedState.hasGpsFix -> Color(0xFF4CAF50)
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                        val gpsPillLabel = when {
                                            speedState.isSimulating -> "GPS SIM"
                                            speedState.hasGpsFix -> "GPS LIVE"
                                            else -> "GPS WAIT"
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = gpsPillColor.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, gpsPillColor.copy(alpha = 0.45f)),
                                            modifier = Modifier.testTag("fuel_gps_status_pill")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (speedState.hasGpsFix || speedState.isSimulating) {
                                                        Icons.Default.GpsFixed
                                                    } else {
                                                        Icons.Default.GpsNotFixed
                                                    },
                                                    contentDescription = "GPS Auto Distance Status",
                                                    tint = gpsPillColor,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Text(
                                                    text = gpsPillLabel,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = gpsPillColor
                                                )
                                            }
                                        }

                                        if (fuelState.hasAnyFuelData) {
                                            TextButton(
                                                onClick = onResetSession,
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                modifier = Modifier
                                                    .height(28.dp)
                                                    .testTag("reset_fuel_session_btn")
                                            ) {
                                                Text("Reset", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (fuelState.economyValue > 0.0) {
                                                String.format(Locale.US, "%.1f", fuelState.economyValue)
                                            } else {
                                                "--.-"
                                            },
                                            fontSize = 32.sp,
                                            fontWeight = FontWeight.Black,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.testTag("fuel_economy_readout")
                                        )
                                        Text(
                                            text = unit.economyLabel,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = accentColor,
                                            modifier = Modifier.padding(bottom = 5.dp)
                                        )
                                    }

                                    if (unit == FuelUnit.LITERS && fuelState.litersPer100Km > 0.0) {
                                        Text(
                                            text = String.format(Locale.US, "%.1f L/100km", fuelState.litersPer100Km),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(bottom = 5.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    FuelStatItem(
                                        label = "START FUEL",
                                        value = String.format(Locale.US, "%.1f %s", fuelState.startFuelDisplay, unit.unitLabel)
                                    )
                                    FuelStatItem(
                                        label = "ADDED FUEL",
                                        value = String.format(Locale.US, "+%.1f %s", fuelState.addedFuelDisplay, unit.unitLabel)
                                    )
                                    FuelStatItem(
                                        label = "TOTAL USED",
                                        value = String.format(Locale.US, "%.1f %s", fuelState.totalFuelDisplay, unit.unitLabel)
                                    )
                                    Column(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { showDistanceEditor = !showDistanceEditor }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                            .testTag("edit_fuel_distance_btn")
                                    ) {
                                        Text(
                                            text = "GPS DISTANCE ✎",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            letterSpacing = 0.6.sp
                                        )
                                        Text(
                                            text = String.format(Locale.US, "%.2f %s", fuelState.distanceDisplay, unit.distanceLabel),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.testTag("fuel_distance_readout")
                                        )
                                    }
                                }

                                AnimatedVisibility(visible = showDistanceEditor) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = manualDistanceInput,
                                            onValueChange = { manualDistanceInput = it },
                                            label = { Text("Distance (${unit.distanceLabel})", fontSize = 11.sp) },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Decimal,
                                                imeAction = ImeAction.Done
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onDone = {
                                                    val parsedDist = manualDistanceInput.trim().replace(',', '.').toDoubleOrNull()
                                                    if (parsedDist != null && parsedDist >= 0.0) {
                                                        onSetManualDistance(parsedDist)
                                                        showDistanceEditor = false
                                                    }
                                                    focusManager.clearFocus()
                                                }
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("fuel_distance_input")
                                        )
                                        Button(
                                            onClick = {
                                                val parsedDist = manualDistanceInput.trim().replace(',', '.').toDoubleOrNull()
                                                if (parsedDist != null && parsedDist >= 0.0) {
                                                    onSetManualDistance(parsedDist)
                                                    showDistanceEditor = false
                                                    focusManager.clearFocus()
                                                }
                                            },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("apply_fuel_distance_btn")
                                        ) {
                                            Text("Set", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                if (!fuelState.lastActionMessage.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = fuelState.lastActionMessage,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accentColor
                                    )
                                }
                            }
                        }

                    // Fuel Amount Input + Quick Presets + Start / Add / Fuel Empty Buttons
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = fuelAmountInput,
                            onValueChange = { fuelAmountInput = it },
                            label = { Text("Fuel Amount (${unit.unitLabel})") },
                            placeholder = { Text("Enter ${unit.unitLabel} (e.g. 25.0)") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.LocalGasStation,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            trailingIcon = {
                                if (fuelAmountInput.isNotEmpty()) {
                                    IconButton(onClick = { fuelAmountInput = "" }) {
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = "Clear fuel amount",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { focusManager.clearFocus() }
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("fuel_amount_input")
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            presets.forEach { preset ->
                                AssistChip(
                                    onClick = { fuelAmountInput = preset.toString() },
                                    label = {
                                        Text(
                                            text = "$preset ${unit.unitLabel}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    modifier = Modifier.testTag("fuel_preset_$preset")
                                )
                            }
                        }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (isValidFuelInput && parsedFuelAmount != null) {
                                            focusManager.clearFocus()
                                            onStartFuelAmount(parsedFuelAmount)
                                        }
                                    },
                                    enabled = isValidFuelInput,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("start_fuel_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Start Fuel Amount", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                }

                                FilledTonalButton(
                                    onClick = {
                                        if (isValidFuelInput && parsedFuelAmount != null) {
                                            focusManager.clearFocus()
                                            onAddFuel(parsedFuelAmount)
                                        }
                                    },
                                    enabled = isValidFuelInput,
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .height(48.dp)
                                        .testTag("add_fuel_button"),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = Color(0xFF1B5E20).copy(alpha = 0.35f),
                                        contentColor = Color(0xFF81C784)
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(Icons.Default.AddCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Add Fuel", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                }
                            }

                            Button(
                                onClick = {
                                    focusManager.clearFocus()
                                    onFuelEmpty()
                                },
                                enabled = fuelState.totalFuelLiters > 0.0,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("fuel_empty_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFFF6D00),
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.EvStation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Fuel Empty · Calculate & Save Mileage", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }

                    // Logs Header
                    Column {
                        HorizontalDivider(
                            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "MILEAGE LOGS",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 1.sp
                            )
                            if (fuelLogs.isNotEmpty()) {
                                TextButton(
                                    onClick = onClearAllFuelLogs,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(28.dp)
                                        .testTag("clear_fuel_logs_btn")
                                ) {
                                    Text("Clear All", fontSize = 11.sp, color = Color(0xFFFF5252))
                                }
                            }
                        }
                    }

                    if (fuelLogs.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocalGasStation,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "No fuel mileage logs yet",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Tap Start Fuel Amount, Add Fuel on refills, then Fuel Empty",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                    } else {
                        fuelLogs.forEach { log ->
                            key(log.id) {
                                FuelLogItemCard(
                                    log = log,
                                    displayUnit = unit,
                                    dateFormat = dateFormat,
                                    onDelete = { onDeleteFuelLog(log.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FuelStatItem(label: String, value: String) {
    Column {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 0.6.sp
        )
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun FuelLogItemCard(
    log: FuelLogEntity,
    displayUnit: FuelUnit,
    dateFormat: SimpleDateFormat,
    onDelete: () -> Unit
) {
    val fuelUsed = displayUnit.fromLiters(log.totalFuelLiters)
    val startFuel = displayUnit.fromLiters(log.startFuelLiters)
    val addedFuel = displayUnit.fromLiters(log.addedFuelLiters)
    val distance = displayUnit.distanceFromKm(log.distanceKm)
    val economy = if (fuelUsed > 0.0 && distance > 0.0) distance / fuelUsed else 0.0

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dateFormat.format(Date(log.timestamp)),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1f %s", economy, displayUnit.economyLabel),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF81C784)
                    )
                    Text(
                        text = String.format(Locale.US, "%.2f %s", distance, displayUnit.distanceLabel),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.1f %s (%.1f + %.1f)",
                            fuelUsed,
                            displayUnit.unitLabel,
                            startFuel,
                            addedFuel
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete Fuel Log",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
