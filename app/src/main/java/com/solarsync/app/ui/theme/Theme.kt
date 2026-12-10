package com.solarsync.app.ui.theme

import android.os.Build
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.solarsync.app.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape

val SolarOrange = Color(0xFFFF8C42)
val SolarOrangeLight = Color(0xFFFFB74D)
val SolarAmber = Color(0xFFFFC107)
val DeepSpace = Color(0xFF110D0B)
val DarkSurface = Color(0xFF1A1512)
val DarkSurfaceVariant = Color(0xFF241D19)
val CardBorder = Color(0xFF2E2621)
val TextPrimary = Color(0xFFF3ECE6)
val TextSecondary = Color(0xFFA89C93)

val HeartColor = Color(0xFFFF5A5F)
val StepsColor = SolarOrange
val ActiveColor = SolarAmber
val BatteryColor = Color(0xFF2ED8A3)
val SleepColor = Color(0xFFA78BFA)

private val DarkColorScheme = darkColorScheme(
    primary = SolarOrange,
    onPrimary = Color(0xFF1A0E00),
    primaryContainer = Color(0xFF4A2800),
    onPrimaryContainer = SolarOrangeLight,
    secondary = SolarAmber,
    onSecondary = Color.Black,
    tertiary = SleepColor,
    tertiaryContainer = Color(0xFF2E2350),
    background = DeepSpace,
    onBackground = TextPrimary,
    surface = DarkSurface,
    onSurface = TextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceVariant,
    outline = Color(0xFF3D332D),
    outlineVariant = CardBorder,
    error = Color(0xFFF85149),
    onError = Color.White
)

// Fraunces (a soft, warm serif) carries headings and the big numbers; Instrument Sans carries everything you read.
// Both are variable fonts bundled in res/font, so every weight below is a real instance, not a synthesised one.
@OptIn(ExperimentalTextApi::class)
private fun fraunces(weight: FontWeight) = Font(
    R.font.fraunces, weight,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight.weight),
        FontVariation.Setting("opsz", 72f),
        FontVariation.Setting("SOFT", 100f),
        FontVariation.Setting("WONK", 0f)
    )
)

@OptIn(ExperimentalTextApi::class)
private fun instrument(weight: FontWeight) = Font(
    R.font.instrument_sans, weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight), FontVariation.width(100f))
)

private val Display = FontFamily(fraunces(FontWeight.Normal), fraunces(FontWeight.Medium), fraunces(FontWeight.SemiBold))
private val Body = FontFamily(instrument(FontWeight.Normal), instrument(FontWeight.Medium), instrument(FontWeight.SemiBold), instrument(FontWeight.Bold))

/** Lining, tabular figures: numbers that update in place don't jitter sideways. */
private const val FIGURES = "lnum, tnum"

private val SolarTypography = Typography(
    displayLarge = TextStyle(fontFamily = Display, fontSize = 68.sp, lineHeight = 70.sp, fontWeight = FontWeight.Medium, letterSpacing = (-2).sp, fontFeatureSettings = FIGURES),
    displayMedium = TextStyle(fontFamily = Display, fontSize = 52.sp, lineHeight = 54.sp, fontWeight = FontWeight.Medium, letterSpacing = (-1.5).sp, fontFeatureSettings = FIGURES),
    displaySmall = TextStyle(fontFamily = Display, fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.8).sp, fontFeatureSettings = FIGURES),
    headlineLarge = TextStyle(fontFamily = Display, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontFamily = Display, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontFamily = Display, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp, fontFeatureSettings = FIGURES),
    titleLarge = TextStyle(fontFamily = Display, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp, fontFeatureSettings = FIGURES),
    titleMedium = TextStyle(fontFamily = Body, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontFamily = Body, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontFamily = Body, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontFamily = Body, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontFamily = Body, fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontFamily = Body, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = FIGURES),
    labelMedium = TextStyle(fontFamily = Body, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp, fontFeatureSettings = FIGURES),
    labelSmall = TextStyle(fontFamily = Body, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp, fontFeatureSettings = FIGURES)
)

private val SolarShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SolarSyncTheme(dynamicColor: Boolean = true, content: @Composable () -> Unit) {
    val colorScheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(LocalContext.current)
    } else {
        DarkColorScheme
    }
    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        typography = SolarTypography,
        shapes = SolarShapes,
        content = content
    )
}
