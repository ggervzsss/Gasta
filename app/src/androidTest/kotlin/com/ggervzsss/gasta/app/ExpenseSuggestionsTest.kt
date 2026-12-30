package com.ggervzsss.gasta.app

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.entry.DraftModel
import com.ggervzsss.gasta.app.entry.EntryOverlay
import com.ggervzsss.gasta.app.settings.*
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ExpenseSuggestionsTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private var exits = 0
    private val ride = "Tricycle – Southville to Piggery"

    private fun editor(floating: Boolean, text: String = ride, prefs: Appearance = Appearance()) {
        val bank = Entry(OpenAccount("Cash", 50000), clock.millis() - 4 * 86400000L, "UTC")
        val rows = (3 downTo 1).map {
            Entry(Purchase(2000, mapOf(bank.id to 2000L), category = "transport"),
                clock.millis() - it * 86400000L, "UTC", note = text)
        }
        show(dark = theme == "dark", earlier = listOf(bank) + rows) { h, busy ->
            val drafts = remember { DraftModel(context, store) }
            val transition = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                if (floating) drafts.startWidget(h, clock.millis(), false)
                else {
                    drafts.load(h.cursor.generation)
                    drafts.open(h, clock.millis())
                }
            }
            DisposableEffect(drafts) { onDispose { drafts.viewModelScope.cancel() } }
            ApplyPreferences(prefs) {
                EntryOverlay(model, drafts, h, busy, transition, { exits++ }, {}, {}, {}, {}, { exits++ }, floating = floating)
            }
        }
        tap("2", true)
        tap("0", true)
    }

    @Test fun confirmCloseFromQuickOrAccountNavigationWithManualInput() {
        editor(floating = false)
        node(hasContentDescription("Accounts")).performClick()
        node(hasText("Discard expense?")).assertIsDisplayed()
        assertEquals(0, exits)
        tap("Keep editing", true)
        node(hasText("Save expense · ₱20.00")).assertIsEnabled()
        tap("Quick Add", true)
        node(hasText("Available today")).assertExists()
        captureFixtureWindow("quick-$theme")
        node(hasContentDescription("Close expense entry")).performClick()
        node(hasText("Discard expense?")).assertIsDisplayed()
        captureFixtureWindow("discard-$theme")
        tap("Discard", true)
        ui.runOnIdle { assertEquals(1, exits) }
        assertEquals(1L, runBlocking { store.home() }.cursor.revision)
    }

    @Test fun widgetCompletesTypedNotesAndOffersAFundedPaymentAccount() {
        editor(floating = true)
        tap("Add note")
        field("Note", "Tri")
        awaitKeyboardResize()
        // The covered Manual Entry preview also contains the same description.
        node(hasText("Suggested from your expenses")).assertExists()
        ui.onAllNodes(hasText(ride) and hasClickAction()).onLast().performScrollTo().performClick()
        ui.onNodeWithText("Suggested from your expenses").assertDoesNotExist()
        node(hasContentDescription("Note")).assertTextEquals(ride)
        tap("Done")
        tap("Payment")
        node(hasContentDescription("Use suggested payment account, Cash")).performScrollTo().performClick()
        assertEquals(1L, runBlocking { store.home() }.cursor.revision)
        save("Save expense · ₱20.00", true)
        val row = runBlocking { store.read(day, 20) }.single { it.entry.action is Purchase }
        assertEquals(ride, row.entry.note)
        assertFalse(CASH in (row.entry.action as Purchase).sources)
    }

    @Test fun applyPairOnceAndStillRequireSave() {
        editor(floating = false)
        node(hasText("Use note and category")).assertIsDisplayed()
        captureFixtureWindow("paired-$theme")
        tap("Use note and category", true)
        ui.onNodeWithText("Use note and category").assertDoesNotExist()
        assertEquals(1L, runBlocking { store.home() }.cursor.revision)
        save("Save expense · ₱20.00", true)
        val row = runBlocking { store.read(day, 20) }.single { it.entry.action is Purchase }
        assertEquals(ride, row.entry.note)
        val buy = row.entry.action as Purchase
        assertEquals("transport", buy.category)
        assertEquals(mapOf(CASH to 2000L), buy.sources)
    }

    @Test fun acceptSuggestionsIndividuallyAndEditTheNote() {
        editor(floating = false)
        node(hasText(ride)).performScrollTo().assertIsDisplayed()
        captureFixtureWindow("suggestion-$theme")
        assertEquals(1L, runBlocking { store.home() }.cursor.revision)
        node(hasContentDescription("Use suggested note, $ride")).performScrollTo().performClick()
        node(hasContentDescription("Use suggested category, Transportation")).performScrollTo().performClick()
        tap("Add note")
        field("Note", "My edited fare")
        awaitKeyboardResize()
        tap("Done")
        save("Save expense · ₱20.00", true)
        val purchase = runBlocking { store.read(day, 20) }.single { it.entry.action is Purchase }
        assertEquals("My edited fare", purchase.entry.note)
        assertEquals("transport", (purchase.entry.action as Purchase).category)
    }

    @Test fun fieldOpensPickerAndDismissDoesNotAcceptEitherValue() {
        editor(floating = false)
        tap("Transportation")
        node(hasText("Search categories")).assertExists()
        node(hasContentDescription("Close")).performClick()
        node(hasContentDescription("Dismiss suggested category")).performScrollTo().performClick()
        node(hasText("General")).assertExists()
        ui.onNodeWithText("Use note and category").assertDoesNotExist()
        tap(ride)
        node(hasContentDescription("Note")).assertTextEquals("")
        node(hasContentDescription("Close")).performClick()
        node(hasContentDescription("Dismiss suggested note")).performScrollTo().performClick()
        ui.onNodeWithText(ride).assertDoesNotExist()
        save("Save expense · ₱20.00", true)
        val receipt = runBlocking { store.read(day, 20) }.single { it.entry.action is Purchase }
        assertNull((receipt.entry.action as Purchase).category)
        assertEquals("", receipt.entry.note)
    }

    @Test fun ignoreBothOffersInTheFloatingEditorAtLargeSize() {
        val long = "Very long route name with several stops · $ride"
        editor(floating = true, text = long, prefs = Appearance(textSize = TextSize.Largest))
        node(hasText(long)).performScrollTo().assertIsDisplayed()
        captureFixtureWindow("suggestion-large-$theme")
        tap("Add note")
        node(hasText("Suggested from your expenses")).assertExists()
        ui.onAllNodesWithText(long).onLast().performScrollTo().assertIsDisplayed()
        captureFixtureWindow("suggestion-sheet-$theme")
        node(hasContentDescription("Close")).performClick()
        save("Save expense · ₱20.00", true)
        val purchase = runBlocking { store.read(day, 20) }.single { it.entry.action is Purchase }
        assertEquals("", purchase.entry.note)
        assertNull((purchase.entry.action as Purchase).category)
    }

    @Test fun disableOffersWithoutLosingTheManualEditor() {
        editor(floating = false, prefs = Appearance(expenseSuggestions = false))
        node(hasText("General")).assertExists()
        tap("Add note")
        node(hasText("Expense note")).assertExists()
        ui.onAllNodesWithText(ride).assertCountEquals(0)
        tap("Done")
    }
}
