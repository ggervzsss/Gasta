package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.budget.BudgetForm
import com.ggervzsss.gasta.app.budget.SetupPanel
import com.ggervzsss.gasta.app.home.DayReview
import com.ggervzsss.gasta.app.home.HomeScreen
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BudgetFormTest : LedgerScreenFixture() {
    private val dark = InstrumentationRegistry.getArguments().getString("theme") == "dark"
    private fun openWithLeftover() {
        val prior = Entry(Start(12000), clock.millis() - 86400000, clock.zone.id)
        show(earlier = listOf(prior), openBudget = false, dark = dark) { home, busy -> SetupPanel(model, home, busy, {}) }
        ui.onNodeWithText("Save all").assertDoesNotExist()
        ui.onNodeWithText("Split").assertDoesNotExist()
        ui.onNodeWithText("Save without starting today").assertDoesNotExist()
    }

    @Test fun yesterdayShowsBalancesInASheetWithoutActivity() {
        fun prior(action: Action) = Entry(action, clock.millis() - 86400000, clock.zone.id)
        val bank = prior(OpenAccount("Savings", 0))
        val entries = listOf(bank, prior(Start(25000)), prior(Purchase(8000)),
            prior(Move(mapOf(CASH to 5000L), bank.id)))
        show(earlier = entries, openBudget = false, dark = dark) { home, busy ->
            HomeScreen(home, false, {}, {}, { BudgetForm(home, busy, {}) },
                {}, {}, {}, {}, {}, {}, {}, {}, {}, motion = null)
            DayReview(model, home, true)
        }
        node(hasText("Yesterday’s summary")).assertIsDisplayed()
        node(hasContentDescription("Close")).assertIsDisplayed()
        node(hasText("Across all balances")).assertIsDisplayed()
        ui.onNodeWithText("Latest activity").assertDoesNotExist()
        ui.onNodeWithText("All activity").assertDoesNotExist()
        captureFixtureWindow("summary-sheet-$dark")
        tap("Set today’s budget")
        ui.waitUntil(5000) { ui.onAllNodesWithText("Yesterday’s summary").fetchSemanticsNodes().isEmpty() }
        assertEquals(12000L, runBlocking { store.home().position.pending.values.total() })
    }

    @Test fun carryAndStartInOneCommit() {
        openWithLeftover()
        field("Add to your carry-over (₱)", "500")
        node(hasText("Set budget") and hasText("₱620.00") and hasText("Includes ₱120.00 carry-over"))
            .performScrollTo().assertIsDisplayed()
        val result = save("Set budget")
        assertEquals(62000L, result.available)
        assertEquals(100000L, result.balance(wallet.id))
        assertTrue(result.pending.isEmpty())
        assertEquals(2L, runBlocking { store.home() }.cursor.revision)
    }

    @Test fun startWithOnlyTheCarryOver() {
        openWithLeftover()
        node(hasText("Set budget") and hasText("₱120.00") and hasText("Includes ₱120.00 carry-over")).assertIsEnabled()
        val result = save("Set budget")
        assertTrue(runBlocking { store.home() }.active)
        assertEquals(12000L, result.available)
        assertEquals(100000L, result.balance(wallet.id))
        assertTrue(result.pending.isEmpty())
    }

    @Test fun distinguishBlankFromZero() {
        show(openBudget = false, dark = dark) { home, busy -> SetupPanel(model, home, busy, {}) }
        node(hasText("Set budget")).assertIsNotEnabled()
        ui.onNodeWithText("Carry over").assertDoesNotExist()
        field("Amount for today (₱)", "0")
        assertEquals(0L, save("Set budget").available)
        assertTrue(runBlocking { store.home() }.active)
    }
}
