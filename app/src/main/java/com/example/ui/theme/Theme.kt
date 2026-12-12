package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.data.CockpitThemeOption

fun getCockpitColorScheme(option: CockpitThemeOption): ColorScheme {
    return when (option) {
        CockpitThemeOption.CYAN_NEON -> darkColorScheme(
            primary = CyanNeonPrimary,
            onPrimary = Color.Black,
            secondary = CyanNeonSecondary,
            onSecondary = Color.Black,
            tertiary = CyanNeonTertiary,
            background = CockpitDarkBackground,
            onBackground = CockpitTextPrimary,
            surface = CockpitCardBackground,
            onSurface = CockpitTextPrimary,
            surfaceVariant = CockpitCardElevated,
            onSurfaceVariant = CockpitTextSecondary,
            outline = CockpitBorder
        )
        CockpitThemeOption.AMBER_VINTAGE -> darkColorScheme(
            primary = AmberGlowPrimary,
            onPrimary = Color.Black,
            secondary = AmberGlowSecondary,
            onSecondary = Color.Black,
            tertiary = AmberGlowTertiary,
            background = Color(0xFF0C0A08),
            onBackground = Color(0xFFFFF3E0),
            surface = Color(0xFF181410),
            onSurface = Color(0xFFFFF3E0),
            surfaceVariant = Color(0xFF241D17),
            onSurfaceVariant = Color(0xFFFFB74D),
            outline = Color(0xFF3E3126)
        )
        CockpitThemeOption.RACING_RED -> darkColorScheme(
            primary = RacingRedPrimary,
            onPrimary = Color.White,
            secondary = RacingRedSecondary,
            onSecondary = Color.White,
            tertiary = RacingRedTertiary,
            background = Color(0xFF0F080A),
            onBackground = Color(0xFFFFEBEE),
            surface = Color(0xFF1B1114),
            onSurface = Color(0xFFFFEBEE),
            surfaceVariant = Color(0xFF28191E),
            onSurfaceVariant = Color(0xFFFF8A80),
            outline = Color(0xFF45222A)
        )
        CockpitThemeOption.EMERALD_GREEN -> darkColorScheme(
            primary = EmeraldPrimary,
            onPrimary = Color.Black,
            secondary = EmeraldSecondary,
            onSecondary = Color.Black,
            tertiary = EmeraldTertiary,
            background = Color(0xFF060E0A),
            onBackground = Color(0xFFE8F5E9),
            surface = Color(0xFF0E1B15),
            onSurface = Color(0xFFE8F5E9),
            surfaceVariant = Color(0xFF152920),
            onSurfaceVariant = Color(0xFFA7F3D0),
            outline = Color(0xFF234435)
        )
        CockpitThemeOption.AMOLED_STEALTH -> darkColorScheme(
            primary = Color(0xFF38BDF8),
            onPrimary = Color.Black,
            secondary = Color(0xFF818CF8),
            onSecondary = Color.Black,
            tertiary = Color(0xFFA78BFA),
            background = CockpitPureBlack,
            onBackground = Color(0xFFF8FAFC),
            surface = Color(0xFF0F172A),
            onSurface = Color(0xFFF8FAFC),
            surfaceVariant = Color(0xFF1E293B),
            onSurfaceVariant = Color(0xFF94A3B8),
            outline = Color(0xFF334155)
        )
    }
}

@Composable
fun DashPlayerTheme(
    cockpitThemeOption: CockpitThemeOption = CockpitThemeOption.CYAN_NEON,
    content: @Composable () -> Unit
) {
    val colorScheme = getCockpitColorScheme(cockpitThemeOption)
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
