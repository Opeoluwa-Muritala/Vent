package app.vent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class VentSpacing(
    val none: Dp = 0.dp,
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val gap: Dp = 14.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 18.dp,
    val xxl: Dp = 20.dp,
    val xxxl: Dp = 24.dp,
    val gutter: Dp = 28.dp,
    val huge: Dp = 32.dp,
    val giant: Dp = 40.dp,
    val actionHeight: Dp = 44.dp,
    val touch: Dp = 48.dp,
    val buttonMinHeight: Dp = 50.dp,
    val action: Dp = 56.dp,
    val avatarStandard: Dp = 36.dp,
    val avatarLarge: Dp = 64.dp,
    val heroIcon: Dp = 72.dp,
    val sidebarWidth: Dp = 220.dp,
    val dialogDesktopWidth: Dp = 520.dp,
    val narrowMaxWidth: Dp = 640.dp,
    val contentMax: Dp = 1280.dp,
    val compactBreakpoint: Dp = 600.dp,
    val detailBreakpoint: Dp = 720.dp,
    val expandedBreakpoint: Dp = 840.dp,
)

internal val LocalVentSpacing = staticCompositionLocalOf { VentSpacing() }

val MaterialTheme.spacing: VentSpacing
    @Composable @ReadOnlyComposable
    get() = LocalVentSpacing.current
