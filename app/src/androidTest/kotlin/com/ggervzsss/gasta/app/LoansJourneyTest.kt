package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LoansJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private fun display(vararg events: Entry) {
        show(earlier = events.toList(), dark = theme == "dark") { h, busy ->
            var receipt by remember { mutableStateOf<String?>(null) }
            Surface {
                LoansScreen(h, model, busy, {}, { receipt = it })
                receipt?.let { ReceiptPanel(model, h, it, false, busy, { receipt = null }, {}) }
            }
        }
    }
    private fun icon(label: String) = node(hasContentDescription(label)).performClick()
    private fun click(label: String) = node(hasText(label) and hasClickAction()).performClick()
    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("$label-$theme")
    }

    @Test fun chooseOnlyTwoNamesakesReviewTheOrderAndKeepReceiptsAfterSeparation() {
        fun loan(purpose: String, amount: Long) = entry(Loan("Jo", amount, Direction.IOwe)).copy(note = purpose)
        val one = loan("Concert tickets", 65000)
        val two = loan("Lunch", 15000)
        val other = loan("Laptop repair", 90000)
        display(one, two, other)
        node(hasText("₱1,700.00"))
        capture("overview")
        click("Lunch")
        click("Combine loans?")
        node(hasText("Review order")).assertIsNotEnabled()
        node(hasText("Concert tickets · Jan 1, 2027")).performClick()
        tap("Review order")
        node(hasText("1. Concert tickets · Jan 1, 2027"))
        node(hasText("2. Lunch · Jan 1, 2027"))
        capture("confirm")
        val combined = save("Confirm and combine")
        assertEquals(setOf(one.id, two.id), combined.loanComponents(two.id).keys)
        assertNull(combined.debts.getValue(other.id).bundle)
        click("2 loans")
        node(hasText("Individual loans")).assertIsDisplayed()
        capture("group")
        click("Lunch")
        node(hasText("₱150.00") and !hasClickAction())
        icon("Back")
        click("Record payment")
        field("Amount paid (₱)", "750")
        awaitKeyboardResize()
        tap("Record only")
        node(hasText("Record only")).assertIsSelected()
        node(hasText("Oldest loan first")).performScrollTo()
        node(hasText("₱100.00") and !hasClickAction())
        capture("oldest")
        val paid = save("Save payment")
        assertEquals(5000L, paid.debts.getValue(two.id).due)
        assertEquals(90000L, paid.debts.getValue(other.id).due)
        node(hasText("Principal"))
        icon("Close")
        icon("Loan options")
        tap("Separate loans")
        val split = save("Separate loans")
        assertNull(split.debts.getValue(one.id).bundle)
        assertEquals(5000L, split.debts.getValue(two.id).due)
        val history = runBlocking { store.loanHistory(split) }
        assertEquals(history.getValue(one.id).activity.single(), history.getValue(two.id).activity.single())
        click("Settled loans")
        node(hasText("Concert tickets", substring = true))
        capture("settled")
    }

    @Test fun editUnequalInstallmentsReopenAndQuoteTheNextPayment() {
        val loan = entry(Loan("Jo", 300000, Direction.IOwe)).copy(note = "Appliance")
        display(loan)
        click("Appliance")
        click("Repayment schedule")
        tap("Installments")
        field("First due date · YYYY-MM-DD", "2027-01-01")
        field("Payments", "3")
        awaitKeyboardResize()
        tap("Adjust amounts")
        field("1 · Jan 1, 2027 (₱)", "875.25")
        node(hasText("Apply amounts")).assertIsNotEnabled()
        node(hasText("Left to allocate"))
        field("2 · Feb 1, 2027 (₱)", "1124.75")
        capture("custom-monthly")
        click("Apply amounts")
        awaitKeyboardResize()
        tap("Weekly")
        tap("Adjust amounts")
        node(hasContentDescription("2 · Jan 8, 2027 (₱)")).assertTextEquals("1124.75")
        click("Split equally")
        node(hasContentDescription("1 · Jan 1, 2027 (₱)")).assertTextEquals("1000.00")
        ui.onAllNodesWithContentDescription("Close").onLast().performClick()
        val scheduled = save("Save schedule")
        assertEquals(listOf(87525L, 112475L, 100000L), scheduled.debts.getValue(loan.id).plan?.amounts)
        runBlocking {
            val backups = com.ggervzsss.gasta.storage.backup.LedgerBackups(store, clock)
            assertEquals(scheduled, backups.preview(backups.exportPortable()).position)
        }
        node(hasText("₱875.25", substring = true))
        click("Repayment schedule")
        node(hasText("₱1,124.75"))
        capture("custom-weekly")
        icon("Close")
        click("Record payment")
        node(hasContentDescription("Amount paid (₱)")).assertTextEquals("875.25")
    }

    @Test fun recordALoanAndScheduleTheRemainingPrincipalWithoutPostingMoneyTwice() {
        display()
        tap("Record a loan")
        field("Borrowed from", "Alex Santos")
        field("Amount (₱)", "3000")
        field("What was it for? (optional)", "Laptop repair")
        tap("Record only")
        tap("Wallet")
        node(hasText("Save loan"))
        capture("start")
        val opened = save("Save loan")
        assertEquals(400000L, opened.balance(wallet.id))
        click("Repayment schedule")
        tap("Installments")
        field("First due date · YYYY-MM-DD", "2027-01-01")
        field("Payments", "3")
        awaitKeyboardResize()
        tap("Weekly")
        node(hasText("Jan 15, 2027"))
        capture("schedule")
        assertEquals(400000L, save("Save schedule").balance(wallet.id))
        node(hasText("Due today", substring = true))
        capture("detail")
        click("Record payment")
        node(hasContentDescription("Amount paid (₱)")).assertTextEquals("1000.00")
        tap("Choose an account")
        tap("Wallet")
        capture("pay")
        val paid = save("Save payment")
        assertEquals(300000L, paid.balance(wallet.id))
        assertEquals(200000L, paid.debts.values.single().due)
        node(hasText("Principal"))
        capture("receipt")
        tap("Undo repayment")
        val undo = save("Confirm")
        assertEquals(400000L, undo.balance(wallet.id))
        assertEquals(300000L, undo.debts.values.single().due)
        assertEquals(0L, runBlocking { store.report(day) }.spending)
    }
}
