package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.activity.all
import com.ggervzsss.gasta.app.design.Primary
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ExpenseDetailsTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"

    @Test fun keepLinkedPaymentsVisibleWithoutOfferingReturns() {
        val first = PersonAmount("Sam", 2500)
        val second = PersonAmount("Sam", 1500)
        val purchase = Purchase(10000, mapOf(CASH to 8500), advanced = listOf(first), contributions = listOf(second))
        show(purchase, Repay(first.id, 2000, account = CASH), dark = theme == "dark") { h, busy ->
            val id = h.recent.first { it.entry.action is Purchase }.entry.id
            var visible by remember { mutableStateOf(true) }
            if (visible) ReceiptPanel(model, h, id, busy, { visible = false })
            else Primary("Reopen purchase") { visible = true }
        }
        node(hasText("Linked activity"))
        node(hasText("Personal spending"))
        ui.onNodeWithText("Record refund").assertDoesNotExist()
        ui.onNodeWithText("Changes").assertDoesNotExist()
        captureFixtureWindow("shared-$theme")
        assertEquals(0, runBlocking { store.all(day) }.count { it.entry.action is Refund })
    }

    @Test fun replaceTheSplitWithoutChangingReceiptIdentity() {
        show(Purchase(10000, mapOf(CASH to 6000, wallet.id to 4000)), dark = theme == "dark") { h, busy ->
            val id = h.recent.first { it.entry.action is Purchase }.entry.id
            ReceiptPanel(model, h, id, busy, {})
        }
        val id = runBlocking { store.home() }.recent.first { it.entry.action is Purchase }.entry.id
        node(hasContentDescription("Expense options")).performClick()
        tap("Edit expense", fixed = true)
        tap("Payment")
        tap("Wallet")
        node(hasSetTextAction() and hasContentDescription("Amount (₱)") and hasText("40.00"))
            .performScrollTo().performTextReplacement("65")
        awaitKeyboardResize()
        tap("Save amount")
        tap("Apply split")
        tap("Review changes")
        val end = save("Confirm")
        assertEquals(46500L, end.available)
        assertEquals(93500L, end.balance(wallet.id))
        val records = runBlocking { store.changes(id) }
        assertEquals(2, records.size)
        assertEquals(id, records.first().command.replace.single().id)
    }

    @Test fun reserveCorrectionReplaysTheOriginalHoldBeforeUsingAvailableCash() {
        val hold = entry(Hold("Lunch", 5000))
        val original = entry(Purchase(2000, reserve = hold.id, reservedCents = 2000))
        show(dark = theme == "dark", earlier = listOf(entry(Start(50000)), hold, original), openBudget = false) { h, busy ->
            ReceiptPanel(model, h, original.id, busy, {})
        }
        node(hasContentDescription("Expense options")).performClick()
        tap("Edit expense", fixed = true)
        field("Amount (₱)", "65")
        awaitKeyboardResize()
        node(hasContentDescription("Amount (₱)") and hasSetTextAction()).assertTextEquals("65")
        tap("Review changes")
        val approve = "Use ₱15.00 from available cash"
        node(hasText(approve)).assertIsEnabled()
        tap("Go back")
        node(hasContentDescription("Amount (₱)") and hasSetTextAction()).assertTextEquals("65")
        assertEquals(45000L, runBlocking { store.home() }.position.available)
        tap("Review changes")
        node(hasText(approve))
        ui.waitForIdle()
        captureFixtureWindow("shortfall-$theme")
        val end = save(approve)
        assertEquals(0L, end.reserved)
        assertEquals(43500L, end.available)
        assertEquals(6500L, runBlocking { store.report(day) }.spending)
    }
}
