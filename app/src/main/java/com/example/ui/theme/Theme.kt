package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nrsuite.pro.core.model.AppThemeMode

@Immutable
data class NrAccents(
    val cyan: Color,
    val lime: Color,
    val blue: Color,
    val orange: Color,
    val magenta: Color,
    val teal: Color,
    val danger: Color,
    val isDark: Boolean
)

val LocalNrAccents = staticCompositionLocalOf {
    NrAccents(
        cyan = CyberCyan,
        lime = CyberLime,
        blue = CyberBlue,
        orange = CyberOrange,
        magenta = CyberMagenta,
        teal = CyberTeal,
        danger = CyberRed,
        isDark = true
    )
}

private val ObsidianColorScheme = darkColorScheme(
    primary = CyberCyan,
    onPrimary = Color(0xFF002028),
    primaryContainer = Color(0xFF003B4A),
    onPrimaryContainer = Color(0xFFB5F5FF),
    secondary = CyberTeal,
    onSecondary = Color(0xFF00201C),
    secondaryContainer = Color(0xFF0B3B36),
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = CyberLime,
    onTertiary = Color(0xFF142400),
    tertiaryContainer = Color(0xFF243D00),
    onTertiaryContainer = Color(0xFFD9FF8C),
    background = ObsidianBackground,
    onBackground = ObsidianOnBackground,
    surface = ObsidianSurface,
    onSurface = ObsidianOnBackground,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ObsidianOnSurfaceVariant,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceVariant,
    surfaceContainerHigh = ObsidianSurfaceContainerHigh,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1E293B),
    error = CyberRed,
    onError = Color(0xFF33000B)
)

private val BlackColorScheme = darkColorScheme(
    primary = CyberCyan,
    onPrimary = Color(0xFF002028),
    primaryContainer = Color(0xFF003440),
    onPrimaryContainer = Color(0xFFB5F5FF),
    secondary = CyberTeal,
    onSecondary = Color(0xFF00201C),
    secondaryContainer = Color(0xFF082E2A),
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = CyberLime,
    onTertiary = Color(0xFF142400),
    tertiaryContainer = Color(0xFF1E3400),
    onTertiaryContainer = Color(0xFFD9FF8C),
    background = BlackBackground,
    onBackground = ObsidianOnBackground,
    surface = BlackSurface,
    onSurface = ObsidianOnBackground,
    surfaceVariant = BlackSurfaceVariant,
    onSurfaceVariant = ObsidianOnSurfaceVariant,
    surfaceContainerLow = BlackSurface,
    surfaceContainer = BlackSurfaceVariant,
    surfaceContainerHigh = BlackSurfaceContainerHigh,
    outline = BlackOutline,
    outlineVariant = Color(0xFF171E2C),
    error = CyberRed,
    onError = Color(0xFF33000B)
)

private val DaylightColorScheme = lightColorScheme(
    primary = DaylightBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF0F295E),
    secondary = DaylightTeal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF083A35),
    tertiary = DaylightLime,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE4F7C5),
    onTertiaryContainer = Color(0xFF1D3B00),
    background = DaylightBackground,
    onBackground = DaylightOnBackground,
    surface = DaylightSurface,
    onSurface = DaylightOnBackground,
    surfaceVariant = DaylightSurfaceVariant,
    onSurfaceVariant = DaylightOnSurfaceVariant,
    surfaceContainerLow = DaylightSurface,
    surfaceContainer = DaylightSurfaceVariant,
    surfaceContainerHigh = DaylightSurfaceContainerHigh,
    outline = DaylightOutline,
    outlineVariant = Color(0xFFD5DFEE),
    error = DaylightRed,
    onError = Color.White
)

private val NrShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NrSuiteTheme(
    themeMode: AppThemeMode = AppThemeMode.OBSIDIAN,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.OBSIDIAN, AppThemeMode.BLACK -> true
        AppThemeMode.DAYLIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
    }

    val colorScheme = when {
        dynamicColor && themeMode == AppThemeMode.SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        themeMode == AppThemeMode.BLACK -> BlackColorScheme
        themeMode == AppThemeMode.DAYLIGHT -> DaylightColorScheme
        themeMode == AppThemeMode.SYSTEM && !useDark -> DaylightColorScheme
        else -> ObsidianColorScheme
    }

    val accents = if (useDark) {
        NrAccents(
            cyan = CyberCyan,
            lime = CyberLime,
            blue = CyberBlue,
            orange = CyberOrange,
            magenta = CyberMagenta,
            teal = CyberTeal,
            danger = CyberRed,
            isDark = true
        )
    } else {
        NrAccents(
            cyan = DaylightCyan,
            lime = DaylightLime,
            blue = DaylightBlue,
            orange = DaylightOrange,
            magenta = DaylightMagenta,
            teal = DaylightTeal,
            danger = DaylightRed,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalNrAccents provides accents) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = NrShapes,
            content = content
        )
    }
}
