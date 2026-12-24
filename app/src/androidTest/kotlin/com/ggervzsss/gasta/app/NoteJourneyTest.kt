package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.activity.all
import com.ggervzsss.gasta.app.notes.SheetsScreen
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class NoteJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private fun icon(label: String) = node(hasContentDescription(label)).performClick()
    private fun click(label: String) = node(hasText(label) and hasClickAction()).performClick()
    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("$label-$theme")
    }

    @Test fun pinAnAmountOnlyNoteAndAddABreakdownWithAnOptionalSource() {
        show(dark = theme == "dark") { h, busy -> Surface { SheetsScreen(h, model, busy, {}) } }
        click("Create a note")
        field("Amount (₱)", "0")
        node(hasText("Save note")).assertIsNotEnabled()
        field("Amount (₱)", "1800")
        capture("amount")
        val saved = save("Save note")
        assertEquals(180000L, saved.sheets.values.single().cents)
        icon("Pin note")
        node(hasContentDescription("Unpin note"))
        click("Edit note")
        field("Title (optional)", "Team gift")
        field("Note (optional)", "For Sam’s farewell")
        tap("Category")
        tap("Gifts")
        field("Target date (optional) · YYYY-MM-DD", "2028-02-29")
        node(hasContentDescription("Choose date for Target date")).performScrollTo().performClick()
        node(hasText("Use date")).assertIsDisplayed()
        capture("target")
        click("Use date")
        node(hasSetTextAction() and hasText("2028-02-29"))
        tap("+ Add breakdown")
        field("Contribution (₱)", "600")
        tap("Add entry")
        node(hasText("Save note")).assertIsNotEnabled()
        tap("+ Add entry")
        tap("Someone else")
        field("Name", "Jamie")
        field("Contribution (₱)", "1200")
        field("Source (optional)", "Cash")
        node(hasText("Add entry")).performScrollTo()
        capture("person")
        tap("Add entry")
        node(hasText("Save note")).performScrollTo()
        capture("edit")
        val updated = save("Save note")
        assertEquals("2028-02-29", updated.sheets.values.single().date)
        assertEquals(60000L, updated.sheets.values.single().mine)
        assertEquals("", updated.sheets.values.single().portions.first().source)
        node(hasText("My part"))
        capture("detail")
        icon("Back")
        node(hasText("Pinned"))
        capture("pinned")
        ui.onNodeWithContentDescription("Hide note amounts").assertDoesNotExist()
        node(hasText(money(updated.sheets.values.single().cents))).assertIsDisplayed()
        node(hasSetTextAction()).performTextReplacement("Jamie")
        click("Team gift")
        node(hasText("My part"))
        node(hasText(money(updated.sheets.values.single().cents))).assertIsDisplayed()
        assertEquals(150000L, updated.holdings)
        assertEquals(0L, runBlocking { store.report(day) }.spending)
        assertTrue(runBlocking { store.all(day) }.none { it.entry.action is OpenSheet })
    }
}
