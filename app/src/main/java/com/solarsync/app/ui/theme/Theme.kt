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
val DeepSpace = Color(0xFF121110)
val DarkSurface = Color(0xFF1B1A18)
val DarkSurfaceVariant = Color(0xFF252321)
val CardBorder = Color(0xFF2C2A27)
val TextPrimary = Color(0xFFF2EFEC)
val TextSecondary = Color(0xFFA19D98)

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
    outline = Color(0xFF3A3734),
    outlineVariant = CardBorder,
    error = Color(0xFFF85149),
    onError = Color.White
)

// Onest for everything: one sans with open, even figures, so headings, numbers and body text read as one voice.
// It is a variable font bundled in res/font, so every weight below is a real instance, not a synthesised one.
@OptIn(ExperimentalTextApi::class)
private fun onest(weight: FontWeight) = Font(
    R.font.onest, weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

private val Onest = FontFamily(onest(FontWeight.Normal), onest(FontWeight.Medium), onest(FontWeight.SemiBold))

/** Lining, proportional figures: Onest's tabular 1 leaves a visible gap in numbers like 124. */
private const val FIGURES = "lnum, pnum"

private val SolarTypography = Typography(
    displayLarge = TextStyle(fontFamily = Onest, fontSize = 64.sp, lineHeight = 68.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-2).sp, fontFeatureSettings = FIGURES),
    displayMedium = TextStyle(fontFamily = Onest, fontSize = 48.sp, lineHeight = 52.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1.5).sp, fontFeatureSettings = FIGURES),
    displaySmall = TextStyle(fontFamily = Onest, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.8).sp, fontFeatureSettings = FIGURES),
    headlineLarge = TextStyle(fontFamily = Onest, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontFamily = Onest, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontFamily = Onest, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp, fontFeatureSettings = FIGURES),
    titleLarge = TextStyle(fontFamily = Onest, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp, fontFeatureSettings = FIGURES),
    titleMedium = TextStyle(fontFamily = Onest, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontFamily = Onest, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontFamily = Onest, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontFamily = Onest, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontFamily = Onest, fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontFamily = Onest, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = FIGURES),
    labelMedium = TextStyle(fontFamily = Onest, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp, fontFeatureSettings = FIGURES),
    labelSmall = TextStyle(fontFamily = Onest, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp, fontFeatureSettings = FIGURES)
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
