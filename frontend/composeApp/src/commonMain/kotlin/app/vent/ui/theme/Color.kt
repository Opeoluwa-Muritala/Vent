package app.vent.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Semantic palette: Ticket Provider Integration, pages 11–13.
internal val VentLightColors = lightColorScheme(
    primary = Color(0xFF1D3FB8), onPrimary = Color.White,
    primaryContainer = Color(0xFFEEEDE8), onPrimaryContainer = Color(0xFF12182B),
    secondary = Color(0xFF4B5468), onSecondary = Color.White,
    secondaryContainer = Color(0xFFEEEDE8), onSecondaryContainer = Color(0xFF12182B),
    tertiary = Color(0xFFFF7A00), onTertiary = Color(0xFF111111),
    tertiaryContainer = Color(0xFFFF7A00), onTertiaryContainer = Color(0xFF111111),
    background = Color(0xFFF8F7F4), onBackground = Color(0xFF12182B),
    surface = Color.White, onSurface = Color(0xFF12182B),
    surfaceVariant = Color(0xFFEEEDE8), onSurfaceVariant = Color(0xFF4B5468),
    surfaceContainerLowest = Color(0xFFF8F7F4), surfaceContainerLow = Color(0xFFF8F7F4),
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFEEEDE8), surfaceContainerHighest = Color(0xFFEEEDE8),
    outline = Color(0xFF8A8F9C), outlineVariant = Color(0xFFD9D7CF),
    error = Color(0xFFB42318), onError = Color.White,
    errorContainer = Color(0xFFB42318), onErrorContainer = Color.White,
    surfaceTint = Color(0xFF1D3FB8),
)

internal val VentDarkColors = darkColorScheme(
    primary = Color(0xFF6FA8FF), onPrimary = Color(0xFF0A101C),
    primaryContainer = Color(0xFF1A2438), onPrimaryContainer = Color(0xFFF2F5FA),
    secondary = Color(0xFFA3AEC4), onSecondary = Color(0xFF0A101C),
    secondaryContainer = Color(0xFF1A2438), onSecondaryContainer = Color(0xFFF2F5FA),
    tertiary = Color(0xFFFF7A00), onTertiary = Color(0xFF111111),
    tertiaryContainer = Color(0xFFFF7A00), onTertiaryContainer = Color(0xFF111111),
    background = Color(0xFF0A101C), onBackground = Color(0xFFF2F5FA),
    surface = Color(0xFF121A2B), onSurface = Color(0xFFF2F5FA),
    surfaceVariant = Color(0xFF1A2438), onSurfaceVariant = Color(0xFFA3AEC4),
    surfaceContainerLowest = Color(0xFF0A101C), surfaceContainerLow = Color(0xFF0A101C),
    surfaceContainer = Color(0xFF121A2B), surfaceContainerHigh = Color(0xFF1A2438), surfaceContainerHighest = Color(0xFF1A2438),
    outline = Color(0xFF6B7690), outlineVariant = Color(0xFF2A3652),
    error = Color(0xFFFF7A70), onError = Color(0xFF0A101C),
    errorContainer = Color(0xFFFF7A70), onErrorContainer = Color(0xFF0A101C),
    surfaceTint = Color(0xFF6FA8FF),
)

private val ColorScheme.isVentDark get() = background == VentDarkColors.background
internal val ColorScheme.hero: Color get() = primary
internal val ColorScheme.onHero: Color get() = onPrimary
internal val ColorScheme.heroMuted: Color get() = onPrimary
internal val ColorScheme.live: Color get() = tertiary
internal val ColorScheme.onLive: Color get() = onTertiary
internal val ColorScheme.success: Color get() = if (isVentDark) Color(0xFF4ADE9A) else Color(0xFF1F7A52)
internal val ColorScheme.warning: Color get() = if (isVentDark) Color(0xFFF5B942) else Color(0xFF9A5B00)
internal val ColorScheme.info: Color get() = if (isVentDark) Color(0xFF5CC8F0) else Color(0xFF0B6E99)
internal val ColorScheme.onStatus: Color get() = if (isVentDark) Color(0xFF0A101C) else Color.White
internal val ColorScheme.heroTint: Color get() = hero
internal val ColorScheme.passCodeSurface: Color get() = Color.White
internal val ColorScheme.routeOrange: Color get() = tertiary
internal val SessionHeaderBackground = Color(0xFF121A2B)
internal val SessionHeaderForeground = Color(0xFFF2F5FA)
