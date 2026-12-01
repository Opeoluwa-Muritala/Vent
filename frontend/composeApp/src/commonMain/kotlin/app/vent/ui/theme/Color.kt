package app.vent.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

internal val SessionHeaderBackground = Color(0xFF14161A)
internal val SessionHeaderForeground = Color(0xFFEEF0F4)

// Vent Redesign 1:1 Color Tokens from vent.css
// Light: --bg:#F5F5FB; --card:#FFFFFF; --text:#17152E; --muted:#55536E; --line:#DCDBEA;
//        --soft:#EAE9F5; --pri:#3B32CC; --onpri:#FFFFFF; --priBox:#E6E4FF; --onPriBox:#251E8F;
//        --hero:#1D1856; --onHero:#FFFFFF; --heroMuted:#D3D1F2; --live:#FFC247; --onLive:#2B1D00; --err:#A8261D
internal val VentLightColors =
    lightColorScheme(
        primary = Color(0xFF3B32CC),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE6E4FF),
        onPrimaryContainer = Color(0xFF251E8F),
        secondary = Color(0xFF55536E),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFEAE9F5),
        onSecondaryContainer = Color(0xFF17152E),
        tertiary = Color(0xFFFFC247),
        onTertiary = Color(0xFF2B1D00),
        tertiaryContainer = Color(0xFFFFE066),
        onTertiaryContainer = Color(0xFF756000),
        background = Color(0xFFF5F5FB),
        onBackground = Color(0xFF17152E),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF17152E),
        surfaceVariant = Color(0xFFEAE9F5),
        onSurfaceVariant = Color(0xFF55536E),
        surfaceContainerLowest = Color(0xFFF5F5FB),
        surfaceContainerLow = Color(0xFFF5F5FB),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFEAE9F5),
        surfaceContainerHighest = Color(0xFFDCDBEA),
        outline = Color(0xFFDCDBEA),
        outlineVariant = Color(0xFFDCDBEA),
        error = Color(0xFFA8261D),
        onError = Color(0xFFFFFFFF),
        surfaceTint = Color(0xFF3B32CC),
    )

// Dark: --bg:#0D0C1A; --card:#191830; --text:#F1F0FA; --muted:#B5B3CF; --line:#34324F;
//       --soft:#232240; --pri:#B6B0FF; --onpri:#16123F; --priBox:#2E2A66; --onPriBox:#DCD9FF;
//       --hero:#262066; --onHero:#FFFFFF; --err:#FF9A90
internal val VentDarkColors =
    darkColorScheme(
        primary = Color(0xFFB6B0FF),
        onPrimary = Color(0xFF16123F),
        primaryContainer = Color(0xFF2E2A66),
        onPrimaryContainer = Color(0xFFDCD9FF),
        secondary = Color(0xFFB5B3CF),
        onSecondary = Color(0xFF0D0C1A),
        secondaryContainer = Color(0xFF232240),
        onSecondaryContainer = Color(0xFFF1F0FA),
        tertiary = Color(0xFFFFC247),
        onTertiary = Color(0xFF2B1D00),
        tertiaryContainer = Color(0xFF55204A),
        onTertiaryContainer = Color(0xFFFFD8EF),
        background = Color(0xFF0D0C1A),
        onBackground = Color(0xFFF1F0FA),
        surface = Color(0xFF191830),
        onSurface = Color(0xFFF1F0FA),
        surfaceVariant = Color(0xFF232240),
        onSurfaceVariant = Color(0xFFB5B3CF),
        surfaceContainerLowest = Color(0xFF0D0C1A),
        surfaceContainerLow = Color(0xFF0D0C1A),
        surfaceContainer = Color(0xFF191830),
        surfaceContainerHigh = Color(0xFF232240),
        surfaceContainerHighest = Color(0xFF34324F),
        outline = Color(0xFF34324F),
        outlineVariant = Color(0xFF34324F),
        error = Color(0xFFFF9A90),
        onError = Color(0xFF3D0A30),
        errorContainer = Color(0xFF5B2420),
        onErrorContainer = Color(0xFFFFDAD6),
        surfaceTint = Color(0xFFB6B0FF),
    )

internal val ColorScheme.hero: Color
    get() = if (background == VentDarkColors.background) Color(0xFF262066) else Color(0xFF1D1856)

internal val ColorScheme.onHero: Color
    get() = Color(0xFFFFFFFF)

internal val ColorScheme.heroMuted: Color
    get() = if (background == VentDarkColors.background) Color(0xFFD3D1F2) else Color(0xFFD3D1F2)

internal val ColorScheme.live: Color
    get() = Color(0xFFFFC247)

internal val ColorScheme.onLive: Color
    get() = Color(0xFF2B1D00)

internal val ColorScheme.success: Color
    get() = if (background == VentDarkColors.background) Color(0xFF8FDB9B) else Color(0xFF1E7A34)

internal val ColorScheme.heroTint: Color
    get() = hero

internal val ColorScheme.passCodeSurface: Color
    get() = Color.White

internal val ColorScheme.routeOrange: Color
    get() = Color(0xFFE8613C)
