package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import com.ggervzsss.gasta.app.budget.SetupPanel
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BudgetFormTest : LedgerScreenFixture() {
    private fun openWithLeftover() {
        val prior = Entry(Start(12000), clock.millis() - 86400000, clock.zone.id)
        show(earlier = listOf(prior), openBudget = false) { home, busy -> SetupPanel(model, home, busy, {}) }
        ui.onNodeWithText("Save all").assertDoesNotExist()
        ui.onNodeWithText("Split").assertDoesNotExist()
        ui.onNodeWithText("Save without starting today").assertDoesNotExist()
    }

    @Test fun carryAndStartInOneCommit() {
        openWithLeftover()
        field("Add to your carry-over (₱)", "500")
        node(hasText("₱620.00")).performScrollTo()
        val result = save("Set budget")
        assertEquals(62000L, result.available)
        assertEquals(100000L, result.balance(wallet.id))
        assertTrue(result.pending.isEmpty())
        assertEquals(2L, runBlocking { store.home() }.cursor.revision)
    }

    @Test fun startWithOnlyTheCarryOver() {
        openWithLeftover()
        val result = save("Set budget")
        assertTrue(runBlocking { store.home() }.active)
        assertEquals(12000L, result.available)
        assertEquals(100000L, result.balance(wallet.id))
        assertTrue(result.pending.isEmpty())
    }

    @Test fun distinguishBlankFromZero() {
        show(openBudget = false) { home, busy -> SetupPanel(model, home, busy, {}) }
        node(hasText("Set budget")).assertIsNotEnabled()
        ui.onNodeWithText("Carry over").assertDoesNotExist()
        field("Amount for today (₱)", "0")
        assertEquals(0L, save("Set budget").available)
        assertTrue(runBlocking { store.home() }.active)
    }
}
