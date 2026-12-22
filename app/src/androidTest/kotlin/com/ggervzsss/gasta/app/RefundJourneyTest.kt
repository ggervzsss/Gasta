package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class RefundJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"

    @Test fun refundSettledAndOutstandingPortionsOfNamesakesOnce() {
        val first = PersonAmount("Sam", 2500)
        val second = PersonAmount("Sam", 1500)
        val purchase = Purchase(10000, mapOf(CASH to 8500), advanced = listOf(first), contributions = listOf(second))
        show(purchase, Repay(first.id, 2000, account = CASH), dark = theme == "dark") { h, busy ->
            val id = h.recent.first { it.entry.action is Purchase }.entry.id
            var visible by remember { mutableStateOf(true) }
            if (visible) ReceiptPanel(model, h, id, false, busy, { visible = false }, {})
            else Primary("Reopen purchase") { visible = true }
        }
        node(hasText("Available before"))
        captureFixtureWindow("shared-$theme")
        tap("Record refund")
        field("Received (₱)", "101")
        node(hasText("Review refund")).assertIsNotEnabled()
        field("Received (₱)", "80")
        node(hasText("Split refund")).performClick()
        tap("Split proportionally")
        node(hasText("You’ll owe Sam · share 1")).performScrollTo()
        node(hasText("You’ll owe Sam · share 2")).assertExists()
        captureFixtureWindow("split-$theme")
        tap("Choose an account")
        tap("Wallet")
        tap("Review refund")
        node(hasText("Confirm"))
        captureFixtureWindow("review-$theme")
        val position = save("Confirm")
        assertEquals(108000L, position.balance(wallet.id))
        assertEquals(43500L, position.available)
        assertEquals(0L, position.debts.getValue(first.id).due)
        assertEquals(listOf(1200L, 1500L), position.debts.values.filter { it.direction == Direction.IOwe }.map { it.due }.sorted())
        node(hasText("Reopen purchase")).performClick()
        tap("Refund to Wallet")
        tap("Original receipt")
        tap("Record refund")
        node(hasText("₱20.00")).assertExists()
        assertEquals(1, runBlocking { store.all(day) }.count { it.entry.action is Refund })
    }

    @Test fun replaceTheSplitWithoutChangingReceiptIdentity() {
        show(Purchase(10000, mapOf(CASH to 6000, wallet.id to 4000)), dark = theme == "dark") { h, busy ->
            val id = h.recent.first { it.entry.action is Purchase }.entry.id
            ReceiptPanel(model, h, id, false, busy, {}, {})
        }
        val id = runBlocking { store.home() }.recent.first { it.entry.action is Purchase }.entry.id
        tap("Edit expense")
        tap("Pay from")
        field("Wallet", "65")
        tap("Done")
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
            ReceiptPanel(model, h, original.id, false, busy, {}, {})
        }
        tap("Edit expense")
        field("Amount (₱)", "65")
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
