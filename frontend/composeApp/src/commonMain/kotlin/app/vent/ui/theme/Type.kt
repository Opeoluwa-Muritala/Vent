package app.vent.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import app.vent.composeapp.generated.resources.Res
import app.vent.composeapp.generated.resources.inter_variable
import org.jetbrains.compose.resources.Font as ComposeResourceFont

private val VentFontFamily = FontFamily(
    ComposeResourceFont(Res.font.inter_variable, FontWeight.Normal),
    ComposeResourceFont(Res.font.inter_variable, FontWeight.Medium),
    ComposeResourceFont(Res.font.inter_variable, FontWeight.SemiBold),
    ComposeResourceFont(Res.font.inter_variable, FontWeight.Bold),
)

internal val VentTypography =
    Typography(
        displayLarge = TextStyle(fontFamily = VentFontFamily, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-0.5).sp),
        displayMedium = TextStyle(fontFamily = VentFontFamily, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
        displaySmall = TextStyle(fontFamily = VentFontFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
        headlineLarge = TextStyle(fontFamily = VentFontFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp), // H1
        headlineMedium = TextStyle(fontFamily = VentFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
        headlineSmall = TextStyle(fontFamily = VentFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
        titleLarge = TextStyle(fontFamily = VentFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 24.sp), // H2
        titleMedium = TextStyle(fontFamily = VentFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 22.sp), // Title item
        titleSmall = TextStyle(fontFamily = VentFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
        bodyLarge = TextStyle(fontFamily = VentFontFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp), // Standard input / body
        bodyMedium = TextStyle(fontFamily = VentFontFamily, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 20.sp), // Sub text
        bodySmall = TextStyle(fontFamily = VentFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp), // Tag / badge
        labelLarge = TextStyle(fontFamily = VentFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 22.sp), // Button
        labelMedium = TextStyle(fontFamily = VentFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp), // Seg button
        labelSmall = TextStyle(fontFamily = VentFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, lineHeight = 14.sp), // Hall seat mark
    )

val Typography.codePin: TextStyle
    get() = TextStyle(
        fontFamily = VentFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        letterSpacing = 12.sp,
        textAlign = TextAlign.Center,
    )

val Typography.codePinPlaceholder: TextStyle
    get() = TextStyle(
        fontFamily = VentFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 24.sp,
        letterSpacing = 12.sp,
        textAlign = TextAlign.Center,
    )

val Typography.seatDisplayNumber: TextStyle
    get() = TextStyle(
        fontFamily = VentFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 42.sp,
        lineHeight = 46.sp,
    )

val Typography.statBigNumber: TextStyle
    get() = TextStyle(
        fontFamily = VentFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 48.sp,
        lineHeight = 52.sp,
    )

val Typography.wrappedGiantNumber: TextStyle
    get() = TextStyle(
        fontFamily = VentFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 64.sp,
        lineHeight = 68.sp,
    )
