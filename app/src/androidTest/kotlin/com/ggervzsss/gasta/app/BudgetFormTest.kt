package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.budget.SetupPanel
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

    @Test fun yesterdayOpensAsADialogWithAReachableBudgetAction() {
        val prior = Entry(Start(12000), clock.millis() - 86400000, clock.zone.id)
        show(earlier = listOf(prior), openBudget = false, dark = dark) { home, _ ->
            com.ggervzsss.gasta.app.home.DayReview(model, home, true)
        }
        node(hasText("Yesterday’s summary") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        ui.onNodeWithContentDescription("Close").assertDoesNotExist()
        ui.onNodeWithText("Latest activity").assertDoesNotExist()
        captureFixtureWindow("summary-dialog-$dark")
        tap("Set today’s budget", fixed = true)
        ui.onNodeWithText("Yesterday’s summary").assertDoesNotExist()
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
