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
        node(hasText("Carry over")).assertIsSelected()
    }

    @Test fun splitAndStartInOneCommit() {
        openWithLeftover()
        field("Add to your carry-over (₱)", "500")
        tap("Split")
        field("Amount to save (₱)", "120")
        node(hasText("Start budget")).assertIsNotEnabled()
        field("Amount to save (₱)", "20")
        tap("Choose an account")
        tap("Wallet")
        node(hasText("₱600.00")).performScrollTo()
        val result = save("Start budget")
        assertEquals(60000L, result.available)
        assertEquals(102000L, result.balance(wallet.id))
        assertTrue(result.pending.isEmpty())
        assertEquals(2L, runBlocking { store.home() }.cursor.revision)
    }

    @Test fun saveAllWithoutOpening() {
        openWithLeftover()
        tap("Save all")
        tap("Choose an account")
        tap("Wallet")
        val result = save("Save without starting today")
        assertFalse(runBlocking { store.home() }.active)
        assertEquals(112000L, result.balance(wallet.id))
        assertTrue(result.pending.isEmpty())
    }

    @Test fun distinguishBlankFromZero() {
        show(openBudget = false) { home, busy -> SetupPanel(model, home, busy, {}) }
        node(hasText("Start budget")).assertIsNotEnabled()
        ui.onNodeWithText("Carry over").assertDoesNotExist()
        field("Amount for today (₱)", "0")
        assertEquals(0L, save("Start budget").available)
        assertTrue(runBlocking { store.home() }.active)
    }
}
