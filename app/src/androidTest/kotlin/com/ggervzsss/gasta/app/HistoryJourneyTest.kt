package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.history.HistoryScreen
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class HistoryJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private val yesterday = "2026-12-31"

    private fun display(masked: Boolean = false) {
        val then = clock.instant().minusSeconds(86400)
        val old = listOf(Entry(Start(10000), then.minusSeconds(18000).toEpochMilli(), clock.zone.id),
            Entry(Purchase(2000), then.toEpochMilli(), clock.zone.id, note = "Fare home"))
        show(Claim(yesterday, wallet.id, 8000), Purchase(8500), External(CASH, 500, FlowKind.Decrease),
            Move(mapOf(CASH to 2000L), wallet.id), dark = theme == "dark", earlier = old) { h, busy ->
            var selected by remember { mutableStateOf<String?>(null) }
            Surface {
                HistoryScreen(h, model, masked, {}, { selected = it }, null, {})
                selected?.let { ReceiptPanel(model, h, it, masked, busy, { selected = null }, {}) }
            }
        }
    }

    private fun icon(label: String) = node(hasContentDescription(label)).performClick()
    private fun click(label: String) = node(hasText(label) and hasClickAction()).performClick()
    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("$label-$theme")
    }

    @Test fun browseTheCalendarAndReturnFromTheSameReceiptToFilteredResults() {
        display()
        node(hasText("₱390.00")).assertIsDisplayed()
        capture("day")
        click("January 2027")
        node(hasText("Choose a day"))
        capture("calendar")
        icon("Previous month")
        val previous = hasContentDescription("Thursday, December 31, 2026, activity recorded")
        ui.waitUntil(10000) { ui.onAllNodes(previous).fetchSemanticsNodes().size == 2 }
        ui.onAllNodes(previous).onLast().performClick()
        node(hasText("Fare home")).assertIsDisplayed()
        icon("Previous week")
        node(hasText("No entries this day"))
        capture("empty")
        icon("Next week")
        node(hasText("Fare home"))
        icon("Search all dates")
        node(hasSetTextAction()).performTextReplacement("fare")
        node(hasText("Fare home"))
        click("Filters")
        node(hasText("Filter history"))
        capture("filter")
        tap("Entry type")
        tap("Expense")
        tap("Show activity")
        node(hasText("Fare home") and hasClickAction()).performClick()
        node(hasText("Paid from"))
        capture("receipt")
        icon("Close")
        node(hasText("Fare home")).assertIsDisplayed()
        node(hasText("fare") and hasSetTextAction()).assertExists()
        node(hasText("All dates · Expense · 1 entry"))
        capture("search")
        icon("Back")
        node(hasText("Fare home"))
        assertEquals(1L, runBlocking { store.home().cursor.revision })
    }

    @Test fun correctAnEarlierBudgetByReallocatingItsActualCarry() {
        display()
        node(hasContentDescription("Thursday, December 31, 2026, activity recorded")).performClick()
        click("Budget left")
        node(hasText("Day summary"))
        capture("summary")
        tap("Adjust budget")
        click("Decrease")
        field("Amount", "15")
        tap("Review entry")
        tap("I transferred less")
        field("Reduce by (₱)", "15")
        tap("Review changes")
        node(hasText("Confirm adjustment"))
        node(hasText("−₱15.00")).assertExists()
        capture("adjustment")
        val end = save("Confirm adjustment")
        assertEquals(108500L, end.balance(wallet.id))
        assertEquals(39000L, end.available)
        node(hasText("₱65.00"))
        assertEquals(2000L, runBlocking { store.report(Period(yesterday, yesterday)).spending })
    }

    @Test fun excludeAmountSearchAndSensitiveControlsWhenHidden() {
        display(true)
        node(hasText("Budget left"))
        ui.onAllNodesWithText("₱", substring = true).assertCountEquals(0)
        ui.onNodeWithContentDescription("Add entry").assertDoesNotExist()
        icon("Search all dates")
        node(hasSetTextAction()).performTextReplacement("85.00")
        node(hasText("No matching entries."))
        ui.onAllNodesWithText("₱", substring = true).assertCountEquals(0)
    }

    @Test fun openTodayFromAnAccountOnlyDayWithoutBackdatingTheBudget() {
        show(External(wallet.id, 500, FlowKind.Deposit), dark = theme == "dark", openBudget = false) { h, _ ->
            Surface { HistoryScreen(h, model, false, {}, {}, null, {}) }
        }
        click("Budget left")
        tap("Start budget")
        node(hasText("Start a budget")).assertIsDisplayed()
        node(hasText("Set budget") and hasClickAction()).assertIsNotEnabled()
        assertFalse(runBlocking { store.home() }.active)
    }
}
