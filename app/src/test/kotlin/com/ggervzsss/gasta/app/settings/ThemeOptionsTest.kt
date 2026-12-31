package com.ggervzsss.gasta.app.settings

import androidx.datastore.preferences.core.*
import org.junit.Assert.*
import org.junit.Test

class ThemeOptionsTest {
    @Test fun upgradesKeepDisplayAndPersonalSettings() {
        val p = mutablePreferencesOf(
            stringPreferencesKey("appearance") to "Schedule",
            stringPreferencesKey("textSize") to "Largest",
            stringPreferencesKey("accountOrder") to """["a","b"]""",
            booleanPreferencesKey("budgetMask") to true,
            booleanPreferencesKey("expenseSuggestions") to false,
        )
        val before = DisplayPreferences.read(p)
        assertEquals(Style.Azure, before.theme.active(true).style)
        assertEquals(TextSize.Largest, before.textSize)
        val saved = Look().preset(Style.Classic).copy(custom = 1, accent = Accent.Custom)
        val after = before.copy(theme = ThemeOptions(
            dark = saved, widgets = WidgetFinish.Glass, widgetMode = WidgetMode.Dark,
            saved = listOf(SavedLook("Night", saved))))
        DisplayPreferences.write(p, after)
        assertEquals(after, DisplayPreferences.read(p))
        p[stringPreferencesKey("visualTheme")] = """{"light":{"intensity":101}}"""
        assertEquals(before, DisplayPreferences.read(p))
        assertEquals(ThemeOptions(), ThemeOptions.decode("broken"))
        assertTrue(ThemeOptions.decode("""{"black":true,"unknown":42}""").black)
    }

    @Test fun separateStylesOnlyChangeTheTargetAndResetKeepsAccessOptionsAndLibrary() {
        val base = ThemeOptions(contrast = true, opaque = true, reduced = true, saved = emptyList())
        val violet = Look(accent = Accent.Violet, icons = Icons.Mono)
        for (preset in Style.entries) {
            val look = violet.preset(preset)
            assertEquals(preset, look.style)
            assertEquals(Accent.Violet, look.accent)
            assertEquals(Icons.Mono, look.icons)
            val shared = base.change(true, look)
            assertEquals(look, shared.active(false))
            val split = base.copy(dark = Look()).change(true, look)
            assertEquals(Look(), split.active(false))
            assertEquals(look, split.active(true))
            assertEquals(base, split.reset())
        }
    }
}
