package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.presets.PresetsScreen
import com.ggervzsss.gasta.app.settings.Appearance
import com.ggervzsss.gasta.app.settings.ApplyPreferences
import com.ggervzsss.gasta.app.settings.Feedback
import com.ggervzsss.gasta.app.settings.SettingsScreen
import com.ggervzsss.gasta.app.settings.TextSize
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SettingsJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private fun icon(label: String) = node(hasContentDescription(label)).performClick()
    private fun click(label: String) = node(hasText(label) and hasClickAction()).performClick()
    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("$label-$theme")
    }

    @Test fun displayHapticsAndEditorPreferencesPersist() {
        show(dark = theme == "dark") { h, busy ->
            val style by model.appearance.collectAsState()
            var route by remember { mutableStateOf("") }
            Surface {
                val current = style
                if (current != null) ApplyPreferences(current) {
                    if (route.isEmpty()) SettingsScreen(current, model, h.position.catalog, {},
                        { route = "Categories" }, { route = "Presets" }, {}, {})
                    else PresetsScreen(h.position, { catalog, done ->
                        model.submit(h.command(add = listOf(entry(ChangeCatalog(catalog)))), done)
                    }, {}, { route = "" }, busy, model, h, categories = route == "Categories", history = {}, start = {})
                }
            }
        }
        node(hasText("Appearance"))
        capture("settings")
        tap("Appearance")
        node(hasText("Text size"))
        capture("display")
        tap("Schedule dark mode")
        field("Dark from", "06:00")
        node(hasText("Apply schedule")).assertIsNotEnabled()
        field("Dark from", "19:00")
        capture("schedule")
        tap("Apply schedule")
        node(hasText("19:00 – 06:00"))
        tap("Text size")
        tap("Large")
        ui.waitUntil(10000) { model.appearance.value?.textSize == TextSize.Large }
        capture("text")
        tap("Done")
        icon("Back")
        tap("Haptic feedback")
        tap("Amount keypad")
        ui.waitUntil(10000) { model.appearance.value?.allows(Feedback.Keypad) == true }
        capture("feedback")
        tap("Choose actions")
        tap("Manual expenses")
        ui.waitUntil(10000) { model.appearance.value?.allows(Feedback.Manual) == false }
        tap("Done")
        icon("Back")
        tap("Categories")
        node(hasText("Food"))
        capture("categories")
        icon("New category")
        field("Category name", "Bus fares")
        capture("category")
        val updated = save("Save category")
        assertTrue(updated.catalog.categories.any { it.name == "Bus fares" })
        icon("Back")
        tap("Quick Add presets")
        icon("Create preset")
        field("Preset name", "Bus")
        field("Usual amount", "15")
        tap("Quick Add position")
        tap("Position 2")
        capture("editor")
        val catalog = save("Save preset").catalog
        assertEquals(catalog.presets.single().id, catalog.pins[1])
        click("Pinned")
        node(hasText("Bus"))
        capture("pins")
        assertEquals(0L, runBlocking { store.report(day) }.spending)
    }
}
