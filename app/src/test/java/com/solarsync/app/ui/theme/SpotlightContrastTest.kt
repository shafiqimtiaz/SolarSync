package com.solarsync.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.solarsync.app.domain.HrZone
import com.solarsync.app.ui.components.hrZone
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG 2 AA for every accent in both themes: 4.5:1 for text, 3:1 for large text and UI parts. */
class SpotlightContrastTest {

    private val palettes = Accent.entries.flatMap { accent ->
        listOf(SpotlightPalette.Dark, SpotlightPalette.Light).map { "${accent.name}/${if (it.dark) "dark" else "light"}" to it.withAccent(accent.color) }
    } + listOf(
        // A phone's own accent can be anything, dark or pale.
        "system-navy/light" to SpotlightPalette.Light.withAccent(Color(0xFF2B4A80)),
        "system-pale/dark" to SpotlightPalette.Dark.withAccent(Color(0xFFD6E3FF)),
        "system-navy/dark" to SpotlightPalette.Dark.withAccent(Color(0xFF2B4A80))
    )

    private fun check(name: String, what: String, fg: Color, bg: Color, min: Float) {
        val ratio = contrast(fg, bg)
        assertTrue("$name: $what is ${"%.2f".format(ratio)}:1, needs $min:1", ratio >= min)
    }

    @Test
    fun textReadsOnEverySurface() = palettes.forEach { (name, p) ->
        listOf("ground" to p.ground, "card" to p.card, "chip" to p.chip, "tile" to p.tile).forEach { (bg, c) ->
            check(name, "text on $bg", p.text, c, AA_TEXT)
            check(name, "muted on $bg", p.muted, c, AA_TEXT)
        }
        check(name, "nav icons", p.navMuted, p.navBar, AA_TEXT)
    }

    @Test
    fun heroTextAndMeterRead() = palettes.forEach { (name, p) ->
        check(name, "text on the accent", p.onAccent, p.accent, AA_TEXT)
        check(name, "secondary text on the accent", p.onAccentSoft, p.accent, AA_TEXT)
        check(name, "filled vs empty meter capsules", p.onAccent, p.accentDim, AA_UI)
    }

    @Test
    fun accentControlsStandOut() = palettes.forEach { (name, p) ->
        listOf("ground" to p.ground, "card" to p.card, "chip" to p.chip).forEach { (bg, c) ->
            check(name, "accent ink on $bg", p.accentInk, c, AA_TEXT)
        }
        check(name, "accent ink on tile", p.accentInk, p.tile, AA_UI)
        check(name, "text on accent ink", p.onAccentInk, p.accentInk, AA_TEXT)
        listOf("ground" to p.ground, "card" to p.card, "chip" to p.chip).forEach { (bg, c) ->
            check(name, "selected chip on $bg", p.selected, c, AA_UI)
        }
        check(name, "text on a selected chip", p.onSelected, p.selected, AA_TEXT)
        check(name, "selected tab", p.navAccent, p.navBar, AA_UI)
        check(name, "label on selected tab", p.onNavAccent, p.navAccent, AA_TEXT)
    }

    @Test
    fun metricColoursStandOut() = listOf(SpotlightPalette.Dark, SpotlightPalette.Light).forEach { p ->
        val name = if (p.dark) "dark" else "light"
        listOf("heart" to p.heart, "active" to p.active, "live" to p.live, "sleep" to p.light, "warn" to p.warn).forEach { (what, c) ->
            check(name, "$what on card", c, p.card, AA_UI)
            check(name, "$what on ground", c, p.ground, AA_UI)
        }
        // The watch's low-charge ring: the dark theme's red on the graphite track in both themes.
        check(name, "low charge ring", SpotlightPalette.Dark.heart, p.navBar, AA_UI)
        check(name, "active ring vs its track", p.active, p.activeTrack, AA_UI)
        check(name, "warning text on card", p.warn, p.card, AA_TEXT)
        com.solarsync.app.domain.SleepStage.entries.forEach { stage ->
            listOf("card" to p.card, "tile" to p.tile, "ground" to p.ground).forEach { (bg, c) ->
                check(name, "sleep $stage on $bg", p.sleepStage(stage), c, AA_UI)
            }
        }
    }

    @Test
    fun metricSurfacesAndNightPanel() = palettes.forEach { (name, p) ->
        val night = p.nightPanel
        listOf(
            "heartCard" to p.heartCard, "sleepCard" to p.sleepCard, "activeCard" to p.activeCard
        ).forEach { (bg, c) ->
            check(name, "text on $bg", p.text, c, AA_TEXT)
            check(name, "muted on $bg", p.muted, c, AA_TEXT)
        }
        check(name, "heart on its card", p.heart, p.heartCard, AA_UI)
        check(name, "sleep on its card", p.light, p.sleepCard, AA_UI)
        check(name, "active on its card", p.active, p.activeCard, AA_UI)
        listOf("night" to night.card, "night tile" to night.tile).forEach { (bg, c) ->
            check(name, "text on $bg", night.text, c, AA_TEXT)
            check(name, "muted on $bg", night.muted, c, AA_TEXT)
            check(name, "accent ink on $bg", night.accentInk, c, AA_UI)
        }
        com.solarsync.app.domain.SleepStage.entries.forEach { stage ->
            check(name, "sleep $stage on sleepCard", p.sleepStage(stage), p.sleepCard, AA_UI)
            check(name, "sleep $stage on night", night.sleepStage(stage), night.card, AA_UI)
            check(name, "sleep $stage on night tile", night.sleepStage(stage), night.tile, AA_UI)
        }
    }

    @Test
    fun heartZonesAndColumnBarsStandOut() = palettes.forEach { (name, p) ->
        HrZone.entries.forEach { check(name, "zone $it on card", p.hrZone(it), p.card, AA_UI) }
        check(name, "quiet column on the accent", dimmedBar(p.onAccent, p.accent, p.onAccent), p.accent, AA_UI)
        check(name, "heart range capsule on ground", dimmedBar(p.heart, p.ground, p.text), p.ground, AA_UI)
    }

    @Test
    fun bannersAndDimmedBarsRead() = palettes.forEach { (name, p) ->
        listOf("warn" to p.warn, "live" to p.live, "heart" to p.heart, "accent" to p.accentInk).forEach { (what, tone) ->
            check(name, "text on a $what banner", p.text, p.bannerFill(tone), AA_TEXT)
            check(name, "$what banner button", bestOn(tone), tone, AA_TEXT)
            check(name, "dimmed $what bar on card", dimmedBar(tone, p.card, p.text), p.card, AA_UI)
        }
    }
}
