package com.solarsync.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * Spotlight, the app's one design: graphite cards on a plain ground and one accent.
 * It comes in a dark and a white theme. The accent is the user's choice, so what goes with it
 * (text on it, its shade for icons and selected controls) is worked out per accent to keep WCAG AA contrast.
 */
@Immutable
data class SpotlightPalette(
    val dark: Boolean,
    val ground: Color,
    val card: Color,
    val chip: Color,
    val tile: Color,
    /** The floating tab bar: a graphite pill in both themes. */
    val navBar: Color,
    val navMuted: Color,
    val text: Color,
    val muted: Color,
    val heart: Color,
    val active: Color,
    val activeTrack: Color,
    val live: Color,
    /** Warnings: "Off", "Ringing", the amber banners. */
    val warn: Color,
    val awake: Color,
    val light: Color,
    val deep: Color,
    val rem: Color,
    /** Tinted surfaces for the heart, sleep and active metric tiles. */
    val heartCard: Color,
    val sleepCard: Color,
    val activeCard: Color,
    /** The Sleep hero panel: deep indigo in both themes. */
    val night: Color,
    /** The accent as a large fill: the hero card. */
    val accent: Color = Color.Unspecified,
    val onAccent: Color = Color.Unspecified,
    /** Secondary text on the accent fill. */
    val onAccentSoft: Color = Color.Unspecified,
    /** The hero meter's unfilled capsules. */
    val accentDim: Color = Color.Unspecified,
    /** The accent as a foreground or a selected control on the ground and cards: icons, rings, chips, thumbs. */
    val accentInk: Color = Color.Unspecified,
    val onAccentInk: Color = Color.Unspecified,
    /**
     * A selected chip or toggle thumb, and Material's primary (buttons, switches, sliders, links). Dark theme: the accent itself. White theme: a black pill with the accent
     * as its text, like the hero's "% of goal" pill, so the selection stands out without darkening the accent.
     */
    val selected: Color = Color.Unspecified,
    val onSelected: Color = Color.Unspecified,
    /** The selected tab's disc on [navBar]. */
    val navAccent: Color = Color.Unspecified,
    val onNavAccent: Color = Color.Unspecified
) {
    fun withAccent(fill: Color): SpotlightPalette {
        val on = bestOn(fill)
        val ink = ensureContrast(fill, listOf(card, ground, chip), AA_TEXT, toward = text)
        val nav = ensureContrast(fill, listOf(navBar), AA_UI, toward = Color.White)
        val selected = if (dark) ensureContrast(fill, listOf(card, ground, chip), AA_TEXT, toward = text) else text
        return copy(
            accent = fill,
            onAccent = on,
            onAccentSoft = softest(on, fill, AA_TEXT),
            accentDim = lerp(fill, on, 0.14f),
            accentInk = ink,
            onAccentInk = bestOn(ink),
            selected = selected,
            onSelected = if (dark) bestOn(selected) else ensureContrast(fill, listOf(text), AA_TEXT, toward = ground),
            navAccent = nav,
            onNavAccent = bestOn(nav)
        )
    }

    companion object {
        val Dark = SpotlightPalette(
            dark = true,
            ground = Color(0xFF0A0A0A),
            card = Color(0xFF171717),
            chip = Color(0xFF141414),
            tile = Color(0xFF262626),
            navBar = Color(0xFF1C1C1C),
            navMuted = Color(0xFF8F8F8F),
            text = Color(0xFFFAFAFA),
            muted = Color(0xFF8F8F8F),
            heart = Color(0xFFFF4D5E),
            active = Color(0xFFFF6B1A),
            activeTrack = Color(0xFF3A2414),
            live = Color(0xFF3DDC84),
            warn = Color(0xFFFFC727),
            awake = Color(0xFFE9E6FF),
            light = Color(0xFF8B7CFF),
            deep = Color(0xFF4C40D6),
            rem = Color(0xFFB9A8FF),
            heartCard = Color(0xFF2A1216),
            sleepCard = Color(0xFF1A1738),
            activeCard = Color(0xFF2B1708),
            night = Color(0xFF1D1842)
        )

        /** The same design on white: pale grey cards, near-black type, deeper metric colours. */
        val Light = SpotlightPalette(
            dark = false,
            ground = Color(0xFFFFFFFF),
            card = Color(0xFFF2F2F2),
            chip = Color(0xFFF2F2F2),
            tile = Color(0xFFE4E4E4),
            navBar = Color(0xFF141414),
            navMuted = Color(0xFF9A9A9A),
            text = Color(0xFF0A0A0A),
            muted = Color(0xFF636363),
            heart = Color(0xFFD7263D),
            active = Color(0xFFD9480F),
            activeTrack = Color(0xFFF6D9CB),
            live = Color(0xFF1B9450),
            warn = Color(0xFF8A5C00),
            awake = Color(0xFFB8AEFF),
            light = Color(0xFF7B6BF5),
            deep = Color(0xFF4C40D6),
            rem = Color(0xFF6E5CF0),
            heartCard = Color(0xFFFFE6E8),
            sleepCard = Color(0xFFECE9FF),
            activeCard = Color(0xFFFFEADF),
            night = Color(0xFF17133A)
        )

        /** The default accent: Spotlight's yellow. */
        val Yellow = Color(0xFFFFD23F)
    }
}

/** The resolved Spotlight palette, accent included; [SolarSyncTheme] provides it. */
val LocalSpotlight = staticCompositionLocalOf { SpotlightPalette.Dark.withAccent(SpotlightPalette.Yellow) }

const val AA_TEXT = 4.5f
const val AA_UI = 3f

private val NearBlack = Color(0xFF0A0A0A)

/** WCAG 2 contrast ratio between two opaque colours. */
fun contrast(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

/** Near-black or white, whichever reads better on [fill]. */
fun bestOn(fill: Color): Color = if (contrast(NearBlack, fill) >= contrast(Color.White, fill)) NearBlack else Color.White

/**
 * [color], made darker (when [toward] is dark) or lighter only as far as needed to reach [min] against every
 * colour in [against]. Only the HSL lightness moves, so a yellow deepens to gold rather than greying to olive.
 */
fun ensureContrast(color: Color, against: List<Color>, min: Float, toward: Color): Color {
    if (against.all { contrast(color, it) >= min }) return color
    val (h, s, l) = hsl(color)
    val target = if (toward.luminance() < color.luminance()) 0f else 1f
    var t = 0.02f
    while (t <= 1f) {
        val c = Color.hsl(h, s, l + (target - l) * t)
        if (against.all { contrast(c, it) >= min }) return c
        t += 0.02f
    }
    return toward
}

private fun hsl(c: Color): Triple<Float, Float, Float> {
    val max = maxOf(c.red, c.green, c.blue)
    val min = minOf(c.red, c.green, c.blue)
    val l = (max + min) / 2f
    if (max == min) return Triple(0f, 0f, l)
    val d = max - min
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h = when (max) {
        c.red -> ((c.green - c.blue) / d + (if (c.green < c.blue) 6f else 0f))
        c.green -> (c.blue - c.red) / d + 2f
        else -> (c.red - c.green) / d + 4f
    } * 60f
    return Triple(h, s, l)
}

/** [on] moved toward [fill] as far as it can go while still reaching [min] on it. */
private fun softest(on: Color, fill: Color, min: Float): Color {
    var t = 0.5f
    while (t > 0f) {
        val c = lerp(on, fill, t)
        if (contrast(c, fill) >= min) return c
        t -= 0.02f
    }
    return on
}

/** The palette to use inside the night panel: the dark theme with the user's accent, on indigo. */
val SpotlightPalette.nightPanel: SpotlightPalette
    get() = SpotlightPalette.Dark.copy(
        ground = night, card = night, chip = night, tile = Color(0xFF2E2860), muted = Color(0xFFA9A5C9), night = night,
        // Apart by hue as well as lightness: warm dawn, orchid, lavender, blue.
        awake = Color(0xFFFFE3B0), rem = Color(0xFFEC8FDB), light = Color(0xFFB4A9FF), deep = Color(0xFF6A6CF0)
    ).withAccent(accent)

/** A status banner's solid surface: the ground washed with its tone. */
fun SpotlightPalette.bannerFill(tone: Color): Color = lerp(ground, tone, 0.14f)

/** The bars that are not the peak: the colour mixed halfway into the card, moved back only until it keeps 3:1. */
fun dimmedBar(color: Color, card: Color, text: Color): Color = ensureContrast(lerp(card, color, 0.5f), listOf(card), AA_UI, text)

/** A sleep stage's colour, deepened or lightened only as far as needed to read 3:1 on cards, tiles and the ground. */
fun SpotlightPalette.sleepStage(stage: com.solarsync.app.domain.SleepStage): Color {
    val base = when (stage) {
        com.solarsync.app.domain.SleepStage.AWAKE -> awake
        com.solarsync.app.domain.SleepStage.REM -> rem
        com.solarsync.app.domain.SleepStage.LIGHT -> light
        com.solarsync.app.domain.SleepStage.DEEP -> deep
    }
    return ensureContrast(base, listOf(card, tile, ground, sleepCard), AA_UI, text)
}
