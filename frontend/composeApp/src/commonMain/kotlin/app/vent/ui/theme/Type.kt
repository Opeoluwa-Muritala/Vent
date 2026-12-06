package app.vent.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import app.vent.composeapp.generated.resources.Res
import app.vent.composeapp.generated.resources.inter_variable
import org.jetbrains.compose.resources.Font as ComposeResourceFont

@Composable
internal fun ventTypography(): Typography {
    val ventFontFamily = FontFamily(
        ComposeResourceFont(Res.font.inter_variable, FontWeight.Normal),
        ComposeResourceFont(Res.font.inter_variable, FontWeight.Medium),
        ComposeResourceFont(Res.font.inter_variable, FontWeight.SemiBold),
        ComposeResourceFont(Res.font.inter_variable, FontWeight.Bold),
    )
    // JetBrains Mono is represented by the platform monospace family here so
    // every target can render ticket IDs without shipping a second binary font.
    return Typography(
        displayLarge = TextStyle(fontFamily = ventFontFamily, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-0.5).sp),
        displayMedium = TextStyle(fontFamily = ventFontFamily, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
        displaySmall = TextStyle(fontFamily = ventFontFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
        headlineLarge = TextStyle(fontFamily = ventFontFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp), // H1
        headlineMedium = TextStyle(fontFamily = ventFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
        headlineSmall = TextStyle(fontFamily = ventFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
        titleLarge = TextStyle(fontFamily = ventFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 24.sp), // H2
        titleMedium = TextStyle(fontFamily = ventFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 22.sp), // Title item
        titleSmall = TextStyle(fontFamily = ventFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
        bodyLarge = TextStyle(fontFamily = ventFontFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp), // Standard input / body
        bodyMedium = TextStyle(fontFamily = ventFontFamily, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 20.sp), // Sub text
        bodySmall = TextStyle(fontFamily = ventFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp), // Tag / badge
        labelLarge = TextStyle(fontFamily = ventFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 22.sp), // Button
        labelMedium = TextStyle(fontFamily = ventFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp), // Seg button
        labelSmall = TextStyle(fontFamily = ventFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, lineHeight = 14.sp), // Hall seat mark
    )
}

val Typography.codePin: TextStyle
    get() = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        letterSpacing = 12.sp,
        textAlign = TextAlign.Center,
    )

val Typography.codePinPlaceholder: TextStyle
    get() = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 24.sp,
        letterSpacing = 12.sp,
        textAlign = TextAlign.Center,
    )

val Typography.seatDisplayNumber: TextStyle
    get() = TextStyle(
        fontFamily = displaySmall.fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 42.sp,
        lineHeight = 46.sp,
    )

val Typography.statBigNumber: TextStyle
    get() = TextStyle(
        fontFamily = displaySmall.fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 48.sp,
        lineHeight = 52.sp,
    )

val Typography.wrappedGiantNumber: TextStyle
    get() = TextStyle(
        fontFamily = displaySmall.fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 64.sp,
        lineHeight = 68.sp,
    )
