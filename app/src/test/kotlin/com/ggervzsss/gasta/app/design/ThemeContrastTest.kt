package com.ggervzsss.gasta.app.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.ggervzsss.gasta.app.settings.*

class ThemeContrastTest {
    @Test fun classicRestoresDepthWithoutAddingShadowToClearGlass() {
        val classic = ThemeOptions.decode("""{"light":{"dock":{"style":"Classic","shine":true}}}""").light.dock
        assertTrue(classic.shadow)
        assertTrue(!classic.select(Dock.Clear).shadow)
        val manual = classic.copy(shadow = false)
        val saved = kotlinx.serialization.json.Json.encodeToString(ThemeOptions(light = Look(dock = manual)))
        assertEquals(manual, ThemeOptions.decode(saved).light.dock)
    }

    @Test fun onlyClassicHighlightsMoveAndFollowTheDockTint() {
        val classic = Look(accent = Accent.Jade).preset(Style.Classic)
        for (night in listOf(true, false)) {
            fun palette(options: ThemeOptions) = Palette(options, night, Color.Blue)
            val theme = ThemeOptions(light = classic)
            val p = palette(theme)
            assertTrue(p.flowingDock)
            assertEquals(p.accent, p.dockAccent)
            contrast(p.scheme.onSurface, p.dockFill(night).compositeOver(p.background), 3f)
            assertTrue(!palette(theme.copy(opaque = true)).flowingDock)
            assertTrue(!palette(theme.copy(contrast = true)).flowingDock)
            assertTrue(!palette(theme.copy(reduced = true)).flowingDock)
            val still = classic.copy(dock = classic.dock.copy(shine = false))
            assertTrue(!palette(theme.copy(light = still)).flowingDock)
            for (style in Style.entries) {
                assertEquals(style == Style.Classic, palette(theme.copy(light = classic.preset(style))).flowingDock)
            }
        }
    }

    @Test fun dockTintLeavesBothBackgroundsVisibleAndIconsReadable() {
        for ((dark, scheme) in listOf(false to Day, true to Night)) {
            val tint = dockTint(dark)
            assertEquals(.15f, tint.alpha, .002f)
            val plain = tint.compositeOver(scheme.surface)
            contrast(scheme.onSurface, plain, 3f)
            // Model a blurred row where text covers half the sample area.
            val row = scheme.onSurface.copy(alpha = .5f).compositeOver(scheme.surface)
            contrast(scheme.onSurface, tint.compositeOver(row), 3f)
        }
    }

    @Test fun nightAmountsAndActionsRemainLegibleOnCardsAndSheets() {
        for (background in listOf(Night.surface, Night.surfaceContainerLowest, Night.surfaceContainer)) {
            for (text in listOf(Night.primary, Night.onSurfaceVariant, DarkDetails.amount, DarkDetails.debit)) {
                contrast(text, background, 4.5f)
            }
        }
        contrast(Night.onPrimary, Night.primary, 4.5f)
        contrast(Color.White, DarkDetails.button, 4.5f)
    }

    @Test fun accentsKeepFinancialRolesAndReadableButtons() {
        for (night in listOf(false, true)) {
            val base = Palette(ThemeOptions(), night, Color.Blue)
            assertEquals(null, base.artMatrix)
            for (high in listOf(false, true)) {
                val colors = Accent.entries.map { Look(accent = it) } +
                    listOf(0, 0xffffff, 0xffff00, 0x00ff00, 0x0000ff, 0x777777)
                        .map { Look(accent = Accent.Custom, custom = it) }
                for (look in colors) {
                    val theme = ThemeOptions(light = look, contrast = high)
                    val p = Palette(theme, night, Color.Magenta)
                    val minimum = if (high) 7f else 4.5f
                    contrast(p.accent, p.scheme.surfaceContainer, minimum)
                    contrast(p.scheme.onPrimary, p.accent, 4.5f)
                    contrast(p.amount, p.plate, minimum)
                    contrast(Color.White, p.button, minimum)
                    assertEquals(base.scheme.tertiary, p.scheme.tertiary)
                    assertEquals(base.details.debit, p.details.debit)
                    assertEquals(base.scheme.error, p.scheme.error)
                    if (high) assertTrue(p.opaqueDock && !p.glassy)
                }
            }
        }
    }

    private fun contrast(foreground: Color, background: Color, minimum: Float) {
        val a = foreground.luminance()
        val b = background.luminance()
        val ratio = (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
        assertTrue("$foreground on $background has contrast $ratio", ratio >= minimum)
    }
}
