package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.activity.all
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class MovementCorrectionTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"

    @Test fun editTransferWithoutExposingJournal() {
        show(Move(mapOf(CASH to 2000L), wallet.id), dark = theme == "dark") { h, busy ->
            val id = h.recent.single { it.entry.action is Move }.entry.id
            key(h.cursor.revision) { ReceiptPanel(model, h, id, false, busy, {}, {}) }
        }
        tap("Edit transfer")
        field("From Daily cash (₱)", "24")
        awaitKeyboardResize()
        node(hasText("Review changes")).performScrollTo().assertIsDisplayed().assertIsEnabled()
        captureFixtureWindow("transfer-edit-$theme")
        tap("Review changes")
        node(hasText("Confirm"))
        tap("Go back")
        node(hasContentDescription("From Daily cash (₱)") and hasSetTextAction()).assertTextEquals("24")
        tap("Review changes")
        node(hasText("Confirm"))
        captureFixtureWindow("transfer-$theme")
        val end = save("Confirm")
        assertEquals(47600L, end.available)
        assertEquals(102400L, end.balance(wallet.id))
        node(hasText("Edit transfer"))
        ui.onNodeWithText("Changes").assertDoesNotExist()
        val transfer = runBlocking { store.all(day) }.single { it.entry.action is Move }
        assertEquals(2, runBlocking { store.changes(transfer.entry.id) }.size)
        assertEquals(1, runBlocking { store.all(day) }.count { it.entry.action is Move })
    }

    @Test fun redirectACarryWhileKeepingTheAmountFromItsSourceDay() {
        val opening = Entry(Start(6000), clock.instant().minusSeconds(86400).toEpochMilli(), clock.zone.id)
        show(Claim(opening.day, wallet.id, 6000), earlier = listOf(opening), dark = theme == "dark") { h, busy ->
            val id = h.recent.single { it.entry.action is Claim }.entry.id
            key(h.cursor.revision) { ReceiptPanel(model, h, id, false, busy, {}, {}) }
        }
        tap("Correct carry-over")
        tap("Daily cash")
        tap("Review changes")
        node(hasText("Confirm"))
        captureFixtureWindow("carry-$theme")
        val end = save("Confirm")
        assertEquals(56000L, end.available)
        assertEquals(100000L, end.balance(wallet.id))
        assertTrue(end.pending.isEmpty())
        assertEquals(Claim(opening.day, CASH, 6000), runBlocking { store.claims(opening.day) }.single().action)
    }
}
