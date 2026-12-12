package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SpeedUnit
import com.example.speedometer.SpeedometerState
import com.example.ui.theme.GpsLockGreen
import com.example.ui.theme.GpsSearchingAmber
import com.example.ui.theme.SpeedLimitWarningRed
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class DialTickConfig(
    val maxSpeed: Int,
    val majorStep: Int,
    val majorCount: Int,
    val subDivisions: Int
)

fun calculateDialTickConfig(maxSpeed: Int): DialTickConfig {
    val safeMax = maxSpeed.coerceIn(40, 400)
    val majorStep = when {
        safeMax <= 100 -> 10
        safeMax <= 220 -> 20
        safeMax % 30 == 0 -> 30
        safeMax % 40 == 0 -> 40
        else -> 20
    }
    val subDivisions = when {
        majorStep == 10 -> 2
        majorStep == 20 && safeMax <= 220 -> 4
        majorStep == 30 -> 3
        majorStep == 40 -> 4
        else -> 2
    }
    val majorCount = (safeMax / majorStep).coerceAtLeast(1)
    return DialTickConfig(
        maxSpeed = majorCount * majorStep,
        majorStep = majorStep,
        majorCount = majorCount,
        subDivisions = subDivisions
    )
}

@Composable
fun SpeedometerGauge(
    speedState: SpeedometerState,
    speedUnit: SpeedUnit,
    speedLimitKmh: Int,
    isHudMode: Boolean,
    onToggleHud: () -> Unit,
    onResetTrip: () -> Unit,
    modifier: Modifier = Modifier,
    maxSpeed: Int = if (speedUnit == SpeedUnit.KMH) 200 else 140,
    sizeDp: Dp = 340.dp
) {
    val dialConfig = calculateDialTickConfig(maxSpeed)
    val displaySpeed = (speedState.currentSpeedKmh * speedUnit.factorFromKmh).coerceAtLeast(0f)
    val maxDisplaySpeed = dialConfig.maxSpeed.toFloat()
    val speedProgress = (displaySpeed / maxDisplaySpeed).coerceIn(0f, 1f)

    val animatedSpeedProgress by animateFloatAsState(
        targetValue = speedProgress,
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = Spring.StiffnessLow
        ),
        label = "speedNeedleProgress"
    )

    val isOverSpeedLimit = speedLimitKmh > 0 && displaySpeed > speedLimitKmh
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val gaugeColor by animateColorAsState(
        targetValue = if (isOverSpeedLimit) SpeedLimitWarningRed else MaterialTheme.colorScheme.primary,
        animationSpec = tween(250),
        label = "gaugeColor"
    )
    val needleColor by animateColorAsState(
        targetValue = if (isOverSpeedLimit) SpeedLimitWarningRed else Color(0xFFFF3B30),
        animationSpec = tween(200),
        label = "needleColor"
    )

    val hudModifier = if (isHudMode) {
        modifier.scale(scaleX = -1f, scaleY = 1f)
    } else {
        modifier
    }

    val textMeasurer = rememberTextMeasurer()

    Box(
        modifier = hudModifier
            .testTag("speedometer_gauge_container")
            .size(sizeDp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(2.dp)
        ) {
            val radius = size.minDimension / 2f
            val strokeWidth = (radius * 0.08f).coerceIn(7.dp.toPx(), 15.dp.toPx())
            val arcRadius = radius - strokeWidth / 2f - 2.dp.toPx()
            val arcDiameter = arcRadius * 2f
            val topLeft = Offset(center.x - arcRadius, center.y - arcRadius)
            val arcSize = Size(arcDiameter, arcDiameter)

            val startAngle = 135f
            val totalSweep = 270f // 3/4 circle gauge (90-degree bottom opening)

            // 1. 3/4-circle cockpit dial backdrop
            val sectorPath = Path().apply {
                moveTo(center.x, center.y)
                arcTo(
                    rect = Rect(center = center, radius = radius),
                    startAngleDegrees = startAngle,
                    sweepAngleDegrees = totalSweep,
                    forceMoveTo = false
                )
                close()
            }
            drawPath(
                path = sectorPath,
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF1A2230),
                        Color(0xFF0D121A),
                        Color(0xFF05070B)
                    ),
                    center = center,
                    radius = radius
                )
            )

            // Subtle inner dark core behind hub & bottom wedge readout
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF141A24).copy(alpha = 0.92f),
                        Color(0xFF090C12).copy(alpha = 0.72f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = arcRadius * 0.62f
                ),
                radius = arcRadius * 0.62f,
                center = center
            )

            // Outer 3/4-circle metallic bezel arc
            val bezelRadius = radius - 1.5.dp.toPx()
            drawArc(
                color = Color.White.copy(alpha = 0.18f),
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = Offset(center.x - bezelRadius, center.y - bezelRadius),
                size = Size(bezelRadius * 2f, bezelRadius * 2f),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // Subtle inner 3/4-circle guide arc
            val guideRadius = arcRadius * 0.58f
            drawArc(
                color = Color.White.copy(alpha = 0.06f),
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = Offset(center.x - guideRadius, center.y - guideRadius),
                size = Size(guideRadius * 2f, guideRadius * 2f),
                style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
            )

            // 2. Speedometer arc track
            drawArc(
                color = Color.White.copy(alpha = 0.08f),
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Speed limit warning zone on dial arc
            if (speedLimitKmh > 0) {
                val limitFraction = (speedLimitKmh / maxDisplaySpeed).coerceIn(0f, 1f)
                if (limitFraction < 1f) {
                    val limitStart = startAngle + totalSweep * limitFraction
                    val limitSweep = totalSweep * (1f - limitFraction)
                    drawArc(
                        color = SpeedLimitWarningRed.copy(alpha = 0.28f),
                        startAngle = limitStart,
                        sweepAngle = limitSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }

            // Active speed trail behind the needle
            val activeSweep = totalSweep * animatedSpeedProgress
            if (activeSweep > 0.5f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            gaugeColor.copy(alpha = 0.35f),
                            gaugeColor.copy(alpha = 0.85f),
                            if (isOverSpeedLimit) SpeedLimitWarningRed else secondaryColor
                        ),
                        center = center
                    ),
                    startAngle = startAngle,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth * 0.65f, cap = StrokeCap.Round)
                )
            }

            // 3. Major, half & minor tick marks + dial speed numbers
            val step = dialConfig.majorStep
            val majorCount = dialConfig.majorCount
            val subDivisions = dialConfig.subDivisions
            val totalTicks = majorCount * subDivisions
            val numberFontSize = (radius.toDp().value * 0.105f).coerceIn(11f, 16f).sp

            for (i in 0..totalTicks) {
                val fraction = i.toFloat() / totalTicks
                val tickAngle = startAngle + totalSweep * fraction
                val rad = Math.toRadians(tickAngle.toDouble())

                val isMajor = i % subDivisions == 0
                val isMedium = subDivisions == 4 && i % 2 == 0
                val outerR = arcRadius - strokeWidth * 0.45f
                val tickLen = when {
                    isMajor -> radius * 0.115f
                    isMedium -> radius * 0.072f
                    else -> radius * 0.042f
                }
                val innerR = outerR - tickLen

                val startX = center.x + (innerR * cos(rad)).toFloat()
                val startY = center.y + (innerR * sin(rad)).toFloat()
                val endX = center.x + (outerR * cos(rad)).toFloat()
                val endY = center.y + (outerR * sin(rad)).toFloat()

                val isPassed = fraction <= animatedSpeedProgress + 0.005f
                val isZoneOverLimit = speedLimitKmh > 0 && fraction * maxDisplaySpeed > speedLimitKmh
                val tickColor = when {
                    isPassed && isZoneOverLimit -> SpeedLimitWarningRed
                    isPassed -> gaugeColor
                    isZoneOverLimit -> SpeedLimitWarningRed.copy(alpha = 0.45f)
                    isMajor -> Color.White.copy(alpha = 0.85f)
                    isMedium -> Color.White.copy(alpha = 0.45f)
                    else -> Color.White.copy(alpha = 0.22f)
                }

                drawLine(
                    color = tickColor,
                    start = Offset(startX, startY),
                    end = Offset(endX, endY),
                    strokeWidth = when {
                        isMajor -> 2.6.dp.toPx()
                        isMedium -> 1.6.dp.toPx()
                        else -> 1.dp.toPx()
                    },
                    cap = StrokeCap.Round
                )

                if (isMajor) {
                    val valueLabel = ((i / subDivisions) * step).toString()
                    val labelColor = when {
                        isPassed && isZoneOverLimit -> SpeedLimitWarningRed
                        isPassed -> Color.White
                        isZoneOverLimit -> SpeedLimitWarningRed.copy(alpha = 0.65f)
                        else -> Color.White.copy(alpha = 0.62f)
                    }
                    val textLayout = textMeasurer.measure(
                        text = valueLabel,
                        style = TextStyle(
                            color = labelColor,
                            fontSize = numberFontSize,
                            fontWeight = if (isPassed) FontWeight.ExtraBold else FontWeight.SemiBold,
                            fontFamily = FontFamily.SansSerif
                        )
                    )
                    val labelR = outerR - radius * 0.20f
                    val labelX = center.x + (labelR * cos(rad)).toFloat() - textLayout.size.width / 2f
                    val labelY = center.y + (labelR * sin(rad)).toFloat() - textLayout.size.height / 2f
                    drawText(textLayoutResult = textLayout, topLeft = Offset(labelX, labelY))
                }
            }

            // 4. Tapered Analog Needle
            val needleAngle = startAngle + totalSweep * animatedSpeedProgress
            val needleTipLength = arcRadius - radius * 0.06f
            val needleTailLength = radius * 0.16f
            val baseHalfWidth = (radius * 0.034f).coerceIn(2.5.dp.toPx(), 6.dp.toPx())
            val tipHalfWidth = 0.9.dp.toPx()

            rotate(degrees = needleAngle, pivot = center) {
                // Soft glow under needle
                val glowPath = Path().apply {
                    moveTo(center.x - needleTailLength - 2.dp.toPx(), center.y - baseHalfWidth * 1.8f)
                    lineTo(center.x + needleTipLength + 2.dp.toPx(), center.y - tipHalfWidth * 2f)
                    lineTo(center.x + needleTipLength + 2.dp.toPx(), center.y + tipHalfWidth * 2f)
                    lineTo(center.x - needleTailLength - 2.dp.toPx(), center.y + baseHalfWidth * 1.8f)
                    close()
                }
                drawPath(path = glowPath, color = needleColor.copy(alpha = 0.28f))

                // Main tapered needle body
                val needlePath = Path().apply {
                    moveTo(center.x - needleTailLength, center.y - baseHalfWidth)
                    lineTo(center.x + needleTipLength, center.y - tipHalfWidth)
                    lineTo(center.x + needleTipLength, center.y + tipHalfWidth)
                    lineTo(center.x - needleTailLength, center.y + baseHalfWidth)
                    close()
                }
                drawPath(
                    path = needlePath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            needleColor.copy(alpha = 0.85f),
                            needleColor,
                            Color(0xFFFF8A80)
                        ),
                        startX = center.x - needleTailLength,
                        endX = center.x + needleTipLength
                    )
                )

                // Crisp central needle highlight spine
                drawLine(
                    color = Color.White.copy(alpha = 0.7f),
                    start = Offset(center.x + radius * 0.06f, center.y),
                    end = Offset(center.x + needleTipLength - 2.dp.toPx(), center.y),
                    strokeWidth = 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // 5. Center Pivot Hub Cap
            val hubRadius = (radius * 0.115f).coerceIn(10.dp.toPx(), 20.dp.toPx())
            drawCircle(
                color = Color.Black.copy(alpha = 0.6f),
                radius = hubRadius + 3.dp.toPx(),
                center = center
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF3E4656),
                        Color(0xFF1A1F29),
                        Color(0xFF0D1016)
                    ),
                    center = Offset(center.x - hubRadius * 0.25f, center.y - hubRadius * 0.25f),
                    radius = hubRadius * 1.4f
                ),
                radius = hubRadius,
                center = center
            )
            drawCircle(
                color = gaugeColor.copy(alpha = 0.85f),
                radius = hubRadius,
                center = center,
                style = Stroke(width = 1.8.dp.toPx())
            )
            drawCircle(
                color = needleColor,
                radius = hubRadius * 0.34f,
                center = center
            )
        }

        // Top-Center GPS & Speed Limit Badge (above center pivot hub)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = sizeDp * 0.23f)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (speedState.hasGpsFix) GpsLockGreen else GpsSearchingAmber)
                    )
                    Text(
                        text = if (speedState.hasGpsFix && speedState.accuracyMeters > 0f) {
                            "GPS ±${speedState.accuracyMeters.roundToInt()}m"
                        } else if (speedState.hasGpsFix) {
                            "GPS 3D"
                        } else {
                            "SEARCH"
                        },
                        color = if (speedState.hasGpsFix) GpsLockGreen else GpsSearchingAmber,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "${speedState.cardinalDirection} ${speedState.bearingDegrees.roundToInt()}°",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            if (isOverSpeedLimit) {
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    color = SpeedLimitWarningRed.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, SpeedLimitWarningRed)
                ) {
                    Text(
                        text = "LIMIT $speedLimitKmh ${speedUnit.label}",
                        color = SpeedLimitWarningRed,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Bottom Wedge: Compact Digital Speed Readout + HUD / Reset Controls inside 90° opening
        val digitalFontSize = (sizeDp.value * 0.12f).coerceIn(26f, 44f).sp
        val actionBtnSize = (sizeDp.value * 0.105f).coerceIn(28f, 38.dp.value).dp
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${displaySpeed.roundToInt()}",
                    color = if (isOverSpeedLimit) SpeedLimitWarningRed else MaterialTheme.colorScheme.onBackground,
                    fontSize = digitalFontSize,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.SansSerif,
                    modifier = Modifier.testTag("digital_speed_text")
                )
                Text(
                    text = speedUnit.label.uppercase(),
                    color = gaugeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            val secondarySpeedText = if (speedUnit == SpeedUnit.KMH) {
                "${speedState.currentSpeedMph.roundToInt()} MPH"
            } else {
                "${speedState.currentSpeedKmh.roundToInt()} KM/H"
            }
            Text(
                text = secondarySpeedText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(3.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = onToggleHud,
                    modifier = Modifier
                        .size(actionBtnSize)
                        .testTag("hud_toggle_button"),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (isHudMode) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.1f)
                    )
                ) {
                    Icon(
                        imageVector = if (isHudMode) Icons.Default.FlipToBack else Icons.Default.Visibility,
                        contentDescription = "Toggle HUD Mode",
                        tint = if (isHudMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                }

                FilledTonalIconButton(
                    onClick = onResetTrip,
                    modifier = Modifier
                        .size(actionBtnSize)
                        .testTag("reset_trip_button"),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.White.copy(alpha = 0.1f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Reset Trip",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
