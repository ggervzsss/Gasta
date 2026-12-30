package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.entry.ExpenseNote
import com.ggervzsss.gasta.app.entry.NameInput
import com.ggervzsss.gasta.app.settings.*
import org.junit.Assert.*
import org.junit.Test

class SuggestionControlsTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private val dark = theme == "dark"

    @Test fun selectFromEitherNoteListThenEditBeforeDone() {
        val notes = listOf("Bus to town", "Bus to town hall", "Train home")
        var applied: String? = null
        show(dark = dark) { _, _ ->
            ExpenseNote("", notes, {}, { prefix -> notes.filter { it.startsWith(prefix) && it != prefix } }) {
                applied = it
            }
        }
        tap(notes.first())
        node(hasContentDescription("Note")).assertTextEquals(notes.first())
        ui.onNodeWithText("Suggested from your expenses").assertDoesNotExist()
        field("Note", "Bus")
        node(hasText(notes[1]) and hasClickAction()).performScrollTo()
        ui.onNodeWithText(notes.last()).assertDoesNotExist()
        ui.onNodeWithContentDescription("Use suggested note, ${notes[1]}").assertDoesNotExist()
        ui.onNodeWithContentDescription("Dismiss suggested note").assertDoesNotExist()
        captureFixtureWindow("filtered-notes-$theme")
        tap(notes[1])
        node(hasContentDescription("Note")).assertTextEquals(notes[1])
        field("Note", "Bus to town hall and back")
        assertNull(applied)
        tap("Done")
        ui.waitUntil(5000) { applied != null }
        assertEquals("Bus to town hall and back", applied)
    }

    @Test fun recentPersonRowsHideAfterSelectionAndReturnOnEdit() {
        show(dark = dark) { _, _ ->
            var name by remember { mutableStateOf("") }
            Panel("Paid for someone", {}) {
                NameInput(name, listOf("Sam", "Sam Lee", "Rae")) { name = it }
            }
        }
        field("Name", "Sa")
        ui.onNodeWithText("Rae").assertDoesNotExist()
        tap("Sam")
        node(hasContentDescription("Name")).assertTextEquals("Sam")
        ui.onNodeWithText("Recent").assertDoesNotExist()
        field("Name", "Sam L")
        tap("Sam Lee")
        node(hasContentDescription("Name")).assertTextEquals("Sam Lee")
    }

    @Test fun longDescriptionsAndAmountsRemainReadableAtLargerTextSizes() {
        val description = "Round trip from the central railway station to the municipal hall"
        val amount = "987654321012345.67"
        show(dark = dark) { _, _ ->
            var text by remember { mutableStateOf("") }
            var number by remember { mutableStateOf("") }
            ApplyPreferences(Appearance(textSize = TextSize.Largest)) {
                Panel("Group expense", {}) {
                    SuggestingField("Amount", number, { number = it }, "amount", listOf(amount), peso = true)
                    SuggestingField("Description", text, { text = it }, "description", listOf(description))
                }
            }
        }
        tap("₱$amount")
        node(hasContentDescription("Amount")).assertTextEquals(amount)
        tap(description)
        node(hasContentDescription("Description")).assertTextEquals(description)
    }
}
