package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.settings.*
import org.junit.Assert.*
import org.junit.Test

class AppearanceJourneyTest : LedgerScreenFixture() {
    private val mode = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private val night = mode == "dark"
    private var prefs by mutableStateOf(Appearance())
    private val look get() = prefs.theme.active(night)
    private fun icon(name: String) = node(hasContentDescription(name)).performClick()
    private fun capture(name: String) {
        ui.waitForIdle()
        captureFixtureWindow("look-$name-$mode")
    }

    private fun open() = show(dark = night) { _, _ ->
        ApplyPreferences(prefs) {
            GastaTheme(night, prefs.systemFont) {
                Surface { DisplaySettings(prefs, {}) { prefs = it } }
            }
        }
    }

    @Test fun previewAndCustomizeIndependentLooks() {
        open()
        tap("Style")
        tap("Separate styles")
        tap("Classic")
        ui.waitForIdle()
        assertEquals(Style.Classic, look.style)
        assertEquals(Style.Azure, prefs.theme.active(!night).style)
        icon("Back")
        tap("Colors")
        tap("Jade")
        capture("colors")
        tap("Custom")
        field("Hex color", "#FF")
        node(hasText("Apply color")).assertIsNotEnabled()
        field("Hex color", "#AC38EB")
        tap("Apply color")
        ui.waitUntil(5000) { look.custom == 0xAC38EB }
        icon("Back")
        tap("Background")
        tap("Soft")
        tap("Blue")
        icon("Back")
        tap("Cards & surfaces")
        tap("Minimal glass")
        tap("Soft")
        icon("Back")
        tap("Floating dock")
        tap("Frosted")
        node(hasContentDescription("Tint opacity")).performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(37f)) }
        tap("Soft shadow")
        capture("dock")
        assertEquals(37, look.dock.opacity)
        icon("Back")
        tap("Icons")
        tap("Monochrome")
        icon("Back")
        tap("Full preview")
        repeat(5) { icon("Next preview") }
        capture("preview")
        icon("Back")
        tap("Widgets")
        tap("Solid")
        tap("Dark")
        capture("widgets")
        assertEquals(WidgetMode.Dark, prefs.theme.widgetMode)
        icon("Back")
        tap("Visual effects")
        tap("Higher contrast")
        tap("Reduce motion")
        icon("Back")
        tap("Text")
        tap("Largest")
        icon("Back")
        capture("large")
        tap("Restore defaults")
        node(hasText("Restore appearance?"))
        ui.onAllNodesWithText("Restore defaults").onLast().performClick()
        ui.waitUntil(5000) { prefs.theme.dark == null }
        assertTrue(prefs.theme.contrast && prefs.theme.reduced)
        assertEquals(TextSize.Largest, prefs.textSize)
        assertEquals(Style.Azure, look.style)
    }

    @Test fun manageThemesWithoutChangingActiveStyle() {
        open()
        tap("My themes")
        tap("Violet glass")
        capture("saved")
        icon("Save theme")
        field("Theme name", "violet glass")
        node(hasText("Save theme") and hasClickAction()).assertIsNotEnabled()
        field("Theme name", "Night sky")
        tap("Save theme")
        icon("Manage Night sky")
        tap("Rename")
        field("Theme name", "Moon")
        tap("Rename")
        icon("Manage Moon")
        tap("Duplicate")
        icon("Manage Moon copy 1")
        tap("Delete theme")
        node(hasText("Delete theme?"))
        node(hasText("Delete theme") and hasClickAction()).performClick()
        ui.waitUntil(5000) { prefs.theme.saved.size == 3 }
        assertEquals(Accent.Violet, look.accent)
        node(hasContentDescription("Manage Moon")).assertIsDisplayed()
        ui.onNodeWithContentDescription("Manage Moon copy 1").assertDoesNotExist()
    }
}
