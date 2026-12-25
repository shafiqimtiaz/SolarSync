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
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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

// Metric colours. They follow the theme: deeper shades on white, so each keeps 3:1 against the cards.
val HeartColor: Color @Composable @ReadOnlyComposable get() = LocalSpotlight.current.heart
val StepsColor: Color @Composable @ReadOnlyComposable get() = LocalSpotlight.current.accentInk
val ActiveColor: Color @Composable @ReadOnlyComposable get() = LocalSpotlight.current.active
val BatteryColor: Color @Composable @ReadOnlyComposable get() = LocalSpotlight.current.live
val SleepColor: Color @Composable @ReadOnlyComposable get() = LocalSpotlight.current.light
val WarnColor: Color @Composable @ReadOnlyComposable get() = LocalSpotlight.current.warn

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
    // Screen titles.
    headlineLarge = TextStyle(fontFamily = Onest, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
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
    labelSmall = TextStyle(fontFamily = Onest, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp, fontFeatureSettings = FIGURES)
)

private val SolarShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    // Spotlight's cards.
    large = RoundedCornerShape(26.dp),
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
 * The app's accent: the hero card, the selected tab, buttons, switches and other controls.
 * [SUN] is Spotlight's yellow and the default. [SYSTEM] takes the phone's own accent (Android 12+)
 * and falls back to [SUN] on older phones.
 */
enum class Accent(val label: String, val color: Color) {
    SYSTEM("System", SpotlightPalette.Yellow),
    SUN("Sun", SpotlightPalette.Yellow),
    EMBER("Ember", SolarOrange),
    SUNFLOWER("Sunflower", SolarAmber),
    LIME("Lime", Color(0xFFC6F432)),
    BUBBLEGUM("Bubblegum", Color(0xFFFF6FB5)),
    MINT("Mint", Color(0xFF3DDC97)),
    SKY("Sky", Color(0xFF4DB8FF)),
    GRAPE("Grape", Color(0xFFA98BFF));

    companion object {
        fun from(name: String?): Accent = entries.firstOrNull { it.name == name } ?: SUN
    }
}

/** Material's colour roles, filled from a resolved Spotlight palette. */
internal fun SpotlightPalette.colorScheme(): ColorScheme {
    val roles = if (dark) darkColorScheme() else lightColorScheme()
    return roles.copy(
        primary = selected,
        onPrimary = onSelected,
        primaryContainer = accent,
        onPrimaryContainer = onAccent,
        inversePrimary = accent,
        secondary = selected,
        onSecondary = onSelected,
        secondaryContainer = tile,
        onSecondaryContainer = text,
        tertiary = light,
        onTertiary = bestOn(light),
        tertiaryContainer = tile,
        onTertiaryContainer = text,
        background = ground,
        onBackground = text,
        surface = ground,
        onSurface = text,
        surfaceVariant = tile,
        onSurfaceVariant = muted,
        surfaceTint = Color.Transparent,
        surfaceBright = card,
        surfaceDim = ground,
        surfaceContainerLowest = ground,
        surfaceContainerLow = card,
        surfaceContainer = card,
        surfaceContainerHigh = tile,
        surfaceContainerHighest = tile,
        inverseSurface = text,
        inverseOnSurface = ground,
        outline = muted,
        outlineVariant = tile,
        scrim = Color.Black.copy(alpha = if (dark) 0.6f else 0.32f),
        error = if (dark) Color(0xFFFF6B5E) else Color(0xFFC4281C),
        onError = if (dark) NearInk else Color.White
    )
}

private val NearInk = Color(0xFF0A0A0A)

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
    val fill = if (accent == Accent.SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        // Only the accent comes from the phone; the Spotlight surfaces stay.
        val context = LocalContext.current
        (if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).primary
    } else {
        accent.color
    }
    val palette = (if (dark) SpotlightPalette.Dark else SpotlightPalette.Light).withAccent(fill)
    CompositionLocalProvider(LocalSpotlight provides palette) {
        MaterialExpressiveTheme(
            colorScheme = palette.colorScheme(),
            motionScheme = MotionScheme.expressive(),
            typography = SolarTypography,
            shapes = SolarShapes,
            content = content
        )
    }
}
