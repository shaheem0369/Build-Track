package com.shaheem.buildtrack.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val PrimaryTeal = Color(0xFF087F8C)
val DarkTeal = Color(0xFF075E68)
val ConstructionOrange = Color(0xFFF97316)
val SuccessGreen = Color(0xFF2EAD85)
val WarningAmber = Color(0xFFFFB547)
val DangerRed = Color(0xFFE5484D)
val AppBackground = Color(0xFFF5F7FA)
val SurfaceWhite = Color(0xFFFFFFFF)
val TextDarkNavy = Color(0xFF172B4D)
val MutedCaption = Color(0xFF667085)
val BorderDivider = Color(0xFFE4E7EC)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryTeal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F4F7),
    onPrimaryContainer = DarkTeal,
    secondary = ConstructionOrange,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE8D6),
    onSecondaryContainer = Color(0xFF7C2D12),
    tertiary = SuccessGreen,
    onTertiary = Color.White,
    background = AppBackground,
    onBackground = TextDarkNavy,
    surface = SurfaceWhite,
    onSurface = TextDarkNavy,
    surfaceVariant = Color(0xFFEEF2F6),
    onSurfaceVariant = MutedCaption,
    error = DangerRed,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF4DD0E1),
    onPrimary = Color(0xFF00363D),
    primaryContainer = DarkTeal,
    onPrimaryContainer = Color(0xFFB2EBF2),
    secondary = Color(0xFFFB923C),
    onSecondary = Color(0xFF431407),
    secondaryContainer = Color(0xFF9A3412),
    onSecondaryContainer = Color(0xFFFFDBC8),
    tertiary = Color(0xFF66BB6A),
    onTertiary = Color.Black,
    background = Color(0xFF0F172A),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF1E293B),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF334155),
    onSurfaceVariant = Color(0xFF94A3B8),
    error = Color(0xFFF87171),
    onError = Color.Black
)

@Composable
fun BuildTrackTheme(
    preference: String = "System",
    content: @Composable () -> Unit
) {
    val darkTheme = preference == "Dark" || (preference == "System" && isSystemInDarkTheme())
    val colors = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colors,
        content = content
    )
}
