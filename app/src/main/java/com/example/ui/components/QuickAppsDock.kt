package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun QuickAppsDock(
    onOpenSettings: () -> Unit,
    onOpenTripHistory: () -> Unit,
    onOpenAllApps: () -> Unit,
    onOpenVolume: () -> Unit,
    onOpenFuelCalculator: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Surface(
        modifier = modifier.testTag("quick_apps_dock"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        tonalElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DockItem(
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                label = "Volume",
                color = MaterialTheme.colorScheme.primary,
                onClick = onOpenVolume,
                testTag = "dock_volume_button"
            )
            DockItem(
                icon = Icons.Default.Apps,
                label = "Apps",
                color = MaterialTheme.colorScheme.secondary,
                onClick = onOpenAllApps,
                testTag = "dock_all_apps_button"
            )
            DockItem(
                icon = Icons.Default.Map,
                label = "Maps",
                color = MaterialTheme.colorScheme.primary,
                onClick = { launchGoogleMapsApp(context) },
                testTag = "dock_maps_button"
            )
            DockItem(
                icon = Icons.Default.SmartDisplay,
                label = "YouTube",
                color = Color(0xFFFF3333),
                onClick = { launchYouTubeApp(context) },
                testTag = "dock_youtube_button"
            )
            DockItem(
                icon = Icons.Default.Headphones,
                label = "Spotify",
                color = Color(0xFF1DB954),
                onClick = { launchAppOrPlayStore(context, "com.spotify.music") },
                testTag = "dock_spotify_button"
            )
            DockItem(
                icon = Icons.Default.History,
                label = "Trips",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = onOpenTripHistory,
                testTag = "dock_history_button"
            )
            if (onOpenFuelCalculator != null) {
                DockItem(
                    icon = Icons.Default.LocalGasStation,
                    label = "Fuel",
                    color = Color(0xFFFFB300),
                    onClick = onOpenFuelCalculator,
                    testTag = "dock_fuel_button"
                )
            }
            DockItem(
                icon = Icons.Default.Settings,
                label = "Config",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = onOpenSettings,
                testTag = "dock_settings_button"
            )
        }
    }
}

@Composable
private fun DockItem(
    icon: ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = color,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

fun launchAppOrPlayStore(context: Context, packageName: String) {
    try {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } else {
            val storeIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(storeIntent)
        }
    } catch (_: Exception) {
        val webStore = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(webStore)
    }
}
