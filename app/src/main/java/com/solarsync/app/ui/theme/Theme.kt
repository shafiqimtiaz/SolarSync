package com.solarsync.app.ui.theme

import android.os.Build
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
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

// Sun colours. The paper and ink tones are kept for the home-screen widget.
val SolarOrange = Color(0xFFFF6B1A)
val SolarOrangeLight = Color(0xFFFFB27A)
val SolarAmber = Color(0xFFFFC727)
val CardPaper = Color(0xFFFFFCF6)
val Ink = Color(0xFF1F1A17)
val InkSoft = Color(0xFF6B5E55)

// Metric colours, bright enough to glow on the carbon surfaces.
val HeartColor = Color(0xFFFF4D5E)
val StepsColor = SolarOrange
val ActiveColor = SolarAmber
val BatteryColor = Color(0xFF1ED98A)
val SleepColor = Color(0xFF8B7CFF)

// Light mode (Daylight): white cards on warm paper, black ink.
val Mist = Daylight.Ground
val MistCard = Daylight.Card
val MistDeep = Daylight.Track
val Slate = Daylight.Ink
val SlateSoft = Daylight.Muted

private val PopColorScheme = lightColorScheme(
    primary = SolarOrange,
    onPrimary = Ink,
    primaryContainer = SolarOrangeLight,
    onPrimaryContainer = Slate,
    secondary = SolarAmber,
    onSecondary = Ink,
    secondaryContainer = Color(0xFFFFE08A),
    onSecondaryContainer = Slate,
    tertiary = SleepColor,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD9DDFF),
    background = Mist,
    onBackground = Slate,
    surface = Mist,
    onSurface = Slate,
    surfaceVariant = MistDeep,
    onSurfaceVariant = SlateSoft,
    surfaceContainerLowest = MistCard,
    surfaceContainerLow = MistCard,
    surfaceContainer = MistCard,
    surfaceContainerHigh = MistDeep,
    surfaceContainerHighest = MistDeep,
    outline = MistDeep,
    scrim = Slate.copy(alpha = 0.32f),
    outlineVariant = Daylight.MeterOff,
    error = Color(0xFFD92D20),
    onError = Color.White
)

// Onest throughout: a clean grotesque, heavy for the numbers and titles, regular for everything you read.
// It is a variable font bundled in res/font.
@OptIn(ExperimentalTextApi::class)
private fun onest(weight: FontWeight) = Font(
    R.font.onest, weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

private val Onest = FontFamily(
    onest(FontWeight.Normal), onest(FontWeight.Medium), onest(FontWeight.SemiBold), onest(FontWeight.Bold), onest(FontWeight.ExtraBold)
)

/** Lining, proportional figures: Onest's tabular 1 leaves a visible gap in numbers like 124. */
private const val FIGURES = "lnum, pnum"

private val SolarTypography = Typography(
    // The home numerals: heavy and tightly tracked.
    displayLarge = TextStyle(fontFamily = Onest, fontSize = 64.sp, lineHeight = 70.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-2.6).sp, fontFeatureSettings = FIGURES),
    displayMedium = TextStyle(fontFamily = Onest, fontSize = 48.sp, lineHeight = 54.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.8).sp, fontFeatureSettings = FIGURES),
    displaySmall = TextStyle(fontFamily = Onest, fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.2).sp, fontFeatureSettings = FIGURES),
    // Screen titles, like Daylight's "Today".
    headlineLarge = TextStyle(fontFamily = Onest, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontFamily = Onest, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontFamily = Onest, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp, fontFeatureSettings = FIGURES),
    titleLarge = TextStyle(fontFamily = Onest, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, fontFeatureSettings = FIGURES),
    titleMedium = TextStyle(fontFamily = Onest, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontFamily = Onest, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontFamily = Onest, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontFamily = Onest, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontFamily = Onest, fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal, fontFeatureSettings = FIGURES),
    labelLarge = TextStyle(fontFamily = Onest, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = FIGURES),
    labelMedium = TextStyle(fontFamily = Onest, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp, fontFeatureSettings = FIGURES),
    labelSmall = TextStyle(fontFamily = Onest, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp, fontFeatureSettings = FIGURES)
)

private val SolarShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    // Cards: 24 dp, as on Today (Spotlight's cards are 26 dp; SolarCard picks that in the dark theme).
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/** Light, dark, or whatever the phone is set to. */
enum class ThemeMode(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark");

    companion object {
        fun from(name: String?): ThemeMode = entries.firstOrNull { it.name == name } ?: DARK
    }
}

/**
 * The app's accent: buttons, switches, the selected tab and other controls. Metric colours stay fixed.
 * [SYSTEM] takes the phone's own accent (Android 12+) and falls back to [SUN] on older phones.
 */
enum class Accent(val label: String, val color: Color) {
    SYSTEM("System", SolarOrange),
    SUN("Sun", SolarOrange),
    SUNFLOWER("Sunflower", SolarAmber),
    BUBBLEGUM("Bubblegum", Color(0xFFFF6FB5)),
    MINT("Mint", Color(0xFF3DDC97)),
    SKY("Sky", Color(0xFF4DB8FF)),
    GRAPE("Grape", Color(0xFFA98BFF));

    companion object {
        fun from(name: String?): Accent = entries.firstOrNull { it.name == name } ?: SUN
    }
}

// Spotlight: near-black ground, graphite cards and pills, white numbers, grey secondary text.
// The app's default look.
val NightPaper = Spotlight.Ground
val NightCard = Spotlight.Card
val NightDeep = Spotlight.Tile
val Cream = Spotlight.Text
val CreamSoft = Spotlight.Muted
val NightRule = Spotlight.Tile

private val NightColorScheme = darkColorScheme(
    primary = SolarOrange,
    onPrimary = Ink,
    primaryContainer = Color(0xFF4A2410),
    onPrimaryContainer = Cream,
    secondary = SolarAmber,
    onSecondary = Ink,
    secondaryContainer = Color(0xFF4A3A10),
    onSecondaryContainer = Cream,
    tertiary = SleepColor,
    onTertiary = Ink,
    tertiaryContainer = Color(0xFF262C5A),
    background = NightPaper,
    onBackground = Cream,
    surface = NightPaper,
    onSurface = Cream,
    surfaceVariant = NightDeep,
    onSurfaceVariant = CreamSoft,
    surfaceContainerLowest = NightCard,
    surfaceContainerLow = NightCard,
    surfaceContainer = NightCard,
    surfaceContainerHigh = NightDeep,
    surfaceContainerHighest = NightDeep,
    outline = NightDeep,
    scrim = Color.Black.copy(alpha = 0.60f),
    outlineVariant = NightRule,
    error = Color(0xFFFF6B5E),
    onError = Ink
)

private fun ColorScheme.withAccent(accent: Color, onAccent: Color, dark: Boolean): ColorScheme = copy(
    primary = accent,
    onPrimary = onAccent,
    primaryContainer = if (dark) lerp(NightCard, accent, 0.30f) else lerp(MistCard, accent, 0.35f),
    onPrimaryContainer = if (dark) Cream else Slate,
    secondary = accent,
    onSecondary = onAccent
)

/** True when the app is drawn in its dark theme, after [ThemeMode.SYSTEM] is resolved. */
val LocalDarkTheme = staticCompositionLocalOf { true }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SolarSyncTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accent: Accent = Accent.SUN,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val base = if (dark) NightColorScheme else PopColorScheme
    val colorScheme = if (accent == Accent.SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        // Only the accent comes from the phone; the carbon or mist surfaces stay.
        val context = LocalContext.current
        val system = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        base.withAccent(system.primary, system.onPrimary, dark)
    } else {
        // Sun is each design's own accent: Spotlight yellow, Daylight orange.
        val color = when (accent) {
            Accent.SYSTEM, Accent.SUN -> if (dark) Spotlight.Yellow else Daylight.Orange
            else -> accent.color
        }
        base.withAccent(color, if (color.luminance() > 0.4f) Ink else Color.White, dark)
    }
    CompositionLocalProvider(LocalDarkTheme provides dark) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            typography = SolarTypography,
            shapes = SolarShapes,
            content = content
        )
    }
}
