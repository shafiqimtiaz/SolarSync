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
import androidx.compose.material3.lightColorScheme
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

// "Solar Pop": warm paper, ink outlines and saturated sun colours.
val SolarOrange = Color(0xFFFF6B1A)
val SolarOrangeLight = Color(0xFFFFB27A)
val SolarAmber = Color(0xFFFFC727)
val Paper = Color(0xFFFFF3E0)
val CardPaper = Color(0xFFFFFCF6)
val PaperDeep = Color(0xFFFBE6C6)
val Ink = Color(0xFF1F1A17)
val InkSoft = Color(0xFF6B5E55)
val Rule = Color(0xFFEAD7B8)

val HeartColor = Color(0xFFFF3D6E)
val StepsColor = SolarOrange
val ActiveColor = SolarAmber
val BatteryColor = Color(0xFF17B978)
val SleepColor = Color(0xFF6C7BFF)

private val PopColorScheme = lightColorScheme(
    primary = SolarOrange,
    onPrimary = Ink,
    primaryContainer = SolarOrangeLight,
    onPrimaryContainer = Ink,
    secondary = SolarAmber,
    onSecondary = Ink,
    secondaryContainer = Color(0xFFFFE08A),
    onSecondaryContainer = Ink,
    tertiary = SleepColor,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD9DDFF),
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = PaperDeep,
    onSurfaceVariant = InkSoft,
    surfaceContainerLowest = CardPaper,
    surfaceContainerLow = CardPaper,
    surfaceContainer = CardPaper,
    surfaceContainerHigh = PaperDeep,
    surfaceContainerHighest = PaperDeep,
    outline = Color(0xFFDDCBB3),
    scrim = Ink.copy(alpha = 0.10f),
    outlineVariant = Rule,
    error = Color(0xFFD92D20),
    onError = Color.White
)

// Bricolage Grotesque (chunky, a little quirky at large optical sizes) for titles and the big numbers;
// Onest for everything you read. Both are variable fonts bundled in res/font.
@OptIn(ExperimentalTextApi::class)
private fun bricolage(weight: FontWeight, opticalSize: Float) = Font(
    R.font.bricolage_grotesque, weight,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight.weight),
        FontVariation.Setting("opsz", opticalSize),
        FontVariation.width(100f)
    )
)

private val Chunky = FontFamily(bricolage(FontWeight.Bold, 72f), bricolage(FontWeight.SemiBold, 36f))

@OptIn(ExperimentalTextApi::class)
private fun onest(weight: FontWeight) = Font(
    R.font.onest, weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

private val Onest = FontFamily(onest(FontWeight.Normal), onest(FontWeight.Medium), onest(FontWeight.SemiBold))

/** Lining, proportional figures: Onest's tabular 1 leaves a visible gap in numbers like 124. */
private const val FIGURES = "lnum, pnum"

private val SolarTypography = Typography(
    displayLarge = TextStyle(fontFamily = Chunky, fontSize = 68.sp, lineHeight = 68.sp, fontWeight = FontWeight.Bold, letterSpacing = (-2).sp, fontFeatureSettings = FIGURES),
    displayMedium = TextStyle(fontFamily = Chunky, fontSize = 52.sp, lineHeight = 54.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.5).sp, fontFeatureSettings = FIGURES),
    displaySmall = TextStyle(fontFamily = Chunky, fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp, fontFeatureSettings = FIGURES),
    headlineLarge = TextStyle(fontFamily = Chunky, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontFamily = Chunky, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = Chunky, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, fontFeatureSettings = FIGURES),
    titleLarge = TextStyle(fontFamily = Chunky, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, fontFeatureSettings = FIGURES),
    titleMedium = TextStyle(fontFamily = Onest, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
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
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/** Light, dark, or whatever the phone is set to. */
enum class ThemeMode(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark");

    companion object {
        fun from(name: String?): ThemeMode = entries.firstOrNull { it.name == name } ?: SYSTEM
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

// Dark Solar Pop: warm charcoal paper with cream outlines and cream shadows, so cards still read as stickers.
val NightPaper = Color(0xFF181411)
val NightCard = Color(0xFF241E19)
val NightDeep = Color(0xFF302821)
val Cream = Color(0xFFF6E7D2)
val CreamSoft = Color(0xFFBDAE9C)
val NightRule = Color(0xFF3D332B)

private val NightColorScheme = darkColorScheme(
    primary = SolarOrange,
    onPrimary = Ink,
    primaryContainer = Color(0xFF5A2A0C),
    onPrimaryContainer = Cream,
    secondary = SolarAmber,
    onSecondary = Ink,
    secondaryContainer = Color(0xFF5A4410),
    onSecondaryContainer = Cream,
    tertiary = SleepColor,
    onTertiary = Ink,
    tertiaryContainer = Color(0xFF2E3466),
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
    outline = Color(0xFF4A3F36),
    scrim = Color.Black.copy(alpha = 0.40f),
    outlineVariant = NightRule,
    error = Color(0xFFFF6B5E),
    onError = Ink
)

private fun ColorScheme.withAccent(accent: Color, onAccent: Color, dark: Boolean): ColorScheme = copy(
    primary = accent,
    onPrimary = onAccent,
    primaryContainer = if (dark) lerp(NightCard, accent, 0.35f) else lerp(CardPaper, accent, 0.45f),
    onPrimaryContainer = if (dark) Cream else Ink,
    secondary = accent,
    onSecondary = onAccent
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SolarSyncTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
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
        // Only the accent comes from the phone; the paper surfaces stay.
        val context = LocalContext.current
        val system = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        base.withAccent(system.primary, system.onPrimary, dark)
    } else {
        val color = if (accent == Accent.SYSTEM) Accent.SUN.color else accent.color
        base.withAccent(color, Ink, dark)
    }
    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        typography = SolarTypography,
        shapes = SolarShapes,
        content = content
    )
}
