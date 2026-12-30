package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.datastore.preferences.core.edit
import com.ggervzsss.gasta.app.settings.DisplayPreferences
import kotlinx.coroutines.flow.first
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
        val original = runBlocking { DisplayPreferences.read(context.preferences.data.first()) }
        try {
            runBlocking { context.preferences.edit { DisplayPreferences.write(it, Appearance()) } }
            checkPreferences()
        } finally {
            runBlocking { context.preferences.edit { DisplayPreferences.write(it, original) } }
        }
    }

    private fun checkPreferences() {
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
        tap("Dark from")
        tap("AM")
        tap("Use time", true)
        node(hasText("Apply schedule")).assertIsNotEnabled()
        tap("Dark from")
        field("Hour", "07")
        tap("PM")
        tap("Use time", true)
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
        val preview = "Test save vibration"
        val hasMotor = context.getSystemService(android.os.VibratorManager::class.java).defaultVibrator.hasVibrator()
        if (hasMotor) tap(preview)
        capture("feedback")
        tap("Transactions")
        ui.waitUntil(10000) { Feedback.saves.none(requireNotNull(model.appearance.value)::allows) }
        ui.onNodeWithText(preview).assertDoesNotExist()
        tap("Transactions")
        ui.waitUntil(10000) { Feedback.saves.all(requireNotNull(model.appearance.value)::allows) }
        tap("Choose actions")
        tap("Manual expenses")
        ui.waitUntil(10000) { model.appearance.value?.allows(Feedback.Manual) == false }
        tap("Done")
        tap("Haptic feedback")
        ui.waitUntil(10000) { model.appearance.value?.haptic == false }
        ui.onNodeWithText(preview).assertDoesNotExist()
        tap("Haptic feedback")
        ui.waitUntil(10000) { model.appearance.value?.haptic == true }
        assertTrue(requireNotNull(model.appearance.value).allows(Feedback.Keypad))
        assertFalse(requireNotNull(model.appearance.value).allows(Feedback.Manual))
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
        click("Library")
        node(hasText("Bus")).assertIsDisplayed()
        capture("library")
        click("Pinned")
        node(hasText("Bus"))
        capture("pins")
        assertEquals(0L, runBlocking { store.report(day) }.spending)
    }
}
