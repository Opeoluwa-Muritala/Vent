package app.vent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

@Composable
fun VentTheme(
    darkTheme: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    accent: androidx.compose.ui.graphics.Color? = null,
    content: @Composable () -> Unit,
) {
    val base = if (darkTheme) VentDarkColors else VentLightColors
    val candidate = accent?.takeIf { it.alpha == 1f && validPrimary(it, base.onPrimary, base.background, base.surface, base.surfaceVariant) }
    val palette = if (candidate == null) base else base.copy(primary = candidate, surfaceTint = candidate)
    CompositionLocalProvider(LocalVentSpacing provides VentSpacing()) {
        MaterialTheme(
            colorScheme = palette,
            typography = ventTypography(),
            shapes = VentShapes,
            content = content,
        )
    }
}

internal fun contrast(a: Color, b: Color): Float =
    (maxOf(a.luminance(), b.luminance()) + .05f) / (minOf(a.luminance(), b.luminance()) + .05f)

internal fun validPrimary(
    primary: Color,
    onPrimary: Color,
    background: Color,
    surface: Color,
    surfaceVariant: Color,
): Boolean =
    contrast(primary, onPrimary) >= 4.5f &&
        contrast(primary, background) >= 4.5f &&
        contrast(primary, surface) >= 4.5f &&
        contrast(primary, surfaceVariant) >= 4.5f
