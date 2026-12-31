package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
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
    private val reminder = "Notes don’t affect your budget or account balances."
    private fun icon(label: String) = node(hasContentDescription(label)).performClick()
    private fun click(label: String) = node(hasText(label) and hasClickAction()).performClick()
    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("$label-$theme")
    }

    @Test fun existingDescriptionCanBeFoundEditedAndCleared() {
        val text = "Ask for a repair quote.\nCheck the warranty first."
        show(OpenSheet("Laptop", amount = 750000, description = text), dark = theme == "dark") { h, busy ->
            Surface { SheetsScreen(h, model, busy, {}) }
        }
        click("Archived notes")
        node(hasText("No archived notes"))
        ui.onNodeWithText(reminder).assertDoesNotExist()
        icon("Back")
        node(hasSetTextAction()).performTextReplacement("warranty")
        click("Laptop")
        node(hasText(text)).assertIsDisplayed()
        capture("description")
        click("Edit note")
        node(hasContentDescription("Description (optional)")).assertTextEquals(text)
        field("Description (optional)", "")
        val cleared = save("Save note")
        assertEquals("", cleared.sheets.values.single().description)
        node(hasText("Edit note")).assertIsDisplayed()
        ui.onNodeWithText(text).assertDoesNotExist()
        ui.onNodeWithText(reminder).assertDoesNotExist()
        assertEquals(150000L, cleared.holdings)
    }

    @Test fun largeNoteStaysIndependentAtLargeTextSize() {
        val title = "Replacement parts and installation for the family computer"
        show(OpenSheet(title, amount = 12345678901L), dark = theme == "dark") { h, busy ->
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.4f)) {
                Surface { SheetsScreen(h, model, busy, {}) }
            }
        }
        click(title)
        node(hasText("₱123,456,789.01")).assertIsDisplayed()
        node(hasText("Edit note")).assertIsDisplayed()
        ui.onNodeWithText("Previous entries").assertDoesNotExist()
        ui.onNodeWithText(reminder).assertDoesNotExist()
        capture("large-note")
        node(hasContentDescription("Delete note")).assertIsDisplayed()
        node(hasText("Archive")).assertIsDisplayed()
        assertEquals(150000L, runBlocking { store.home() }.position.holdings)
    }

    @Test fun pinAnAmountOnlyNoteAndAddABreakdownWithAnOptionalSource() {
        show(dark = theme == "dark") { h, busy -> Surface { SheetsScreen(h, model, busy, {}) } }
        node(hasText(reminder)).assertIsDisplayed()
        click("Create a note")
        node(hasContentDescription("Description (optional)")).assertIsDisplayed()
        ui.onNodeWithContentDescription("Note (optional)").assertDoesNotExist()
        field("Amount (₱)", "0")
        node(hasText("Save note")).assertIsNotEnabled()
        field("Amount (₱)", "1800")
        capture("amount")
        val saved = save("Save note")
        assertEquals(180000L, saved.sheets.values.single().cents)
        icon("Pin note")
        node(hasContentDescription("Unpin note"))
        ui.onNodeWithText("+ Add transaction").assertDoesNotExist()
        ui.onNodeWithText("Link existing").assertDoesNotExist()
        ui.onNodeWithText("Spent").assertDoesNotExist()
        click("Edit note")
        field("Title (optional)", "Team gift")
        field("Description (optional)", "For Sam’s farewell")
        ui.onNodeWithText(reminder).assertDoesNotExist()
        tap("Category")
        tap("Gifts")
        field("Date (optional) · YYYY-MM-DD", "2028-02-29")
        node(hasContentDescription("Choose date for Date")).performScrollTo().performClick()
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
        assertEquals("For Sam’s farewell", updated.sheets.values.single().description)
        node(hasText("My part"))
        node(hasText("For Sam’s farewell")).assertIsDisplayed()
        ui.onNodeWithText("Description").assertDoesNotExist()
        ui.onNodeWithText(reminder).assertDoesNotExist()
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
