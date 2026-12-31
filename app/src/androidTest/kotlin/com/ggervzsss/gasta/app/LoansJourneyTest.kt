package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.loans.LoansScreen
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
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
                receipt?.let { ReceiptPanel(model, h, it, busy, { receipt = null }) }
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
        click("Create loan group")
        node(hasText("Review changes")).assertIsNotEnabled()
        node(hasText("Concert tickets · Jan 1, 2027")).performClick()
        tap("Review changes", fixed = true)
        node(hasText("1. Concert tickets · Jan 1, 2027"))
        node(hasText("2. Lunch · Jan 1, 2027"))
        capture("confirm")
        val combined = save("Create group", fixed = true)
        assertEquals(setOf(one.id, two.id), combined.loanComponents(two.id).keys)
        assertNull(combined.debts.getValue(other.id).bundle)
        click("2 loans")
        val heading = node(hasText("Individual loans") and hasClickAction())
        heading.assertIsDisplayed().assert(hasStateDescription("Collapsed"))
        node(hasText("Manage")).assertIsDisplayed()
        node(hasText("Activity")).assertIsDisplayed()
        capture("collapsed")
        heading.performClick().assert(hasStateDescription("Expanded"))
        node(hasText("₱650.00 left of ₱650.00")).assertIsDisplayed()
        heading.performClick().assert(hasStateDescription("Collapsed"))
        ui.onNodeWithText("₱650.00 left of ₱650.00").assertDoesNotExist()
        heading.performClick()
        capture("group")
        click("Lunch")
        node(hasText("₱150.00") and !hasClickAction())
        icon("Back")
        node(hasText("Individual loans")).assert(hasStateDescription("Expanded"))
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
        tap("Ungroup all")
        val split = save("Ungroup all")
        assertNull(split.debts.getValue(one.id).bundle)
        assertEquals(5000L, split.debts.getValue(two.id).due)
        val history = runBlocking { store.loanHistory(split) }
        assertEquals(history.getValue(one.id).activity.single(), history.getValue(two.id).activity.single())
        click("Settled loans")
        node(hasText("Concert tickets", substring = true))
        capture("settled")
    }

    private fun discardInstallmentEdits() {
        ui.onAllNodesWithContentDescription("Close").onLast().performClick()
        click("Discard")
        // Save schedule is already in the tree behind the exiting editor.
        ui.waitUntil(8000) { ui.onAllNodesWithText("Split equally").fetchSemanticsNodes().isEmpty() }
        node(hasContentDescription("Close")).assertIsDisplayed()
        node(hasText("Save schedule")).assertIsEnabled()
    }

    @Test fun editUnequalInstallmentsReopenAndQuoteTheNextPayment() {
        val loan = entry(Loan("Jo", 300000, Direction.IOwe)).copy(note = "Appliance")
        display(loan)
        click("Appliance")
        click("Repayment schedule")
        tap("Multiple payments")
        field("First due date · YYYY-MM-DD", "2027-01-01")
        field("Payments", "3")
        awaitKeyboardResize()
        tap("Adjust amounts")
        val first = "1 · Jan 1, 2027 (₱)"
        val second = "2 · Feb 1, 2027 (₱)"
        field(first, "3000")
        awaitKeyboardResize()
        node(hasText("Apply amounts")).assertIsNotEnabled()
        node(hasText("Leave at least ₱0.01", substring = true))
        field(first, "875.25")
        node(hasText("Apply amounts")).assertIsEnabled()
        node(hasContentDescription(second)).assertTextEquals("1062.38")
        node(hasContentDescription("Unlock installment 1"))
        icon("Lock installment 2")
        field(first, "900")
        node(hasContentDescription(second)).assertTextEquals("1062.38")
        icon("Unlock installment 2")
        node(hasContentDescription(second)).assertTextEquals("1050.00")
        field(first, "875.25")
        field(second, "1124.75")
        node(hasContentDescription(first)).assertTextEquals("875.25")
        node(hasContentDescription("Unlock installment 2"))
        node(hasContentDescription("3 · Mar 1, 2027 (₱)")).assertTextEquals("1000.00")
        capture("custom-monthly")
        click("Apply amounts")
        awaitKeyboardResize()
        tap("Weekly")
        tap("Adjust amounts")
        node(hasContentDescription("2 · Jan 8, 2027 (₱)")).assertTextEquals("1124.75")
        node(hasContentDescription("Unlock installment 1"))
        node(hasContentDescription("Unlock installment 2"))
        click("Split equally")
        node(hasContentDescription(first)).assertTextEquals("1000.00")
        node(hasContentDescription("Lock installment 1"))
        node(hasContentDescription("Lock installment 2"))
        discardInstallmentEdits()
        val scheduled = save("Save schedule")
        assertEquals(listOf(87525L, 112475L, 100000L), scheduled.debts.getValue(loan.id).plan?.amounts)
        assertEquals(listOf(1, 2), scheduled.debts.getValue(loan.id).plan?.locked)
        runBlocking {
            val backups = com.ggervzsss.gasta.storage.backup.LedgerBackups(store, clock)
            assertEquals(scheduled, backups.preview(backups.exportPortable()).position)
        }
        node(hasText("₱875.25", substring = true))
        click("Repayment schedule")
        node(hasText("₱1,124.75"))
        capture("custom-weekly")
        tap("Adjust amounts")
        node(hasContentDescription("Unlock installment 1"))
        node(hasContentDescription("Unlock installment 2"))
        icon("Unlock installment 1")
        node(hasContentDescription(first)).assertTextEquals("937.63")
        node(hasContentDescription("2 · Jan 8, 2027 (₱)")).assertTextEquals("1124.75")
        capture("redistributed-weekly")
        discardInstallmentEdits()
        icon("Close")
        click("Record payment")
        node(hasContentDescription("Amount paid (₱)")).assertTextEquals("875.25")
    }

    @Test fun removingScheduleRequiresReviewAndPreservesTheBalance() {
        val loan = entry(Loan("Jo", 100000, Direction.IOwe)).copy(note = "Desk")
        display(loan, entry(LoanDates(loan.id, Installments("2027-01-01", 3, 100000))))
        click("Desk")
        click("Repayment schedule")
        icon("Schedule options")
        click("Remove schedule")
        node(hasText("Remove schedule?"))
        icon("Close")
        icon("Schedule options")
        click("Remove schedule")
        val saved = save("Remove schedule")
        assertNull(saved.debts.getValue(loan.id).plan)
        assertEquals(100000L, saved.debts.getValue(loan.id).due)
    }

    @Test fun lockOnlyChangesPreserveOlderCustomSchedulesUntilAnAmountIsEdited() {
        val loan = entry(Loan("Jo", 100000, Direction.IOwe)).copy(note = "Desk")
        val plan = Installments("2027-01-01", 3, 100000, amounts = listOf(20000L, 30000L, 50000L))
        display(loan, entry(LoanDates(loan.id, plan)))
        click("Desk")
        click("Repayment schedule")
        tap("Adjust amounts")
        icon("Lock installment 2")
        click("Apply amounts")
        assertEquals(plan.copy(locked = listOf(2)), save("Save schedule").debts.getValue(loan.id).plan)
        click("Repayment schedule")
        tap("Adjust amounts")
        node(hasContentDescription("Unlock installment 2"))
        click("Split equally")
        click("Apply amounts")
        assertEquals(plan.copy(amounts = null), save("Save schedule").debts.getValue(loan.id).plan)
    }

    @Test fun paidDatesDropOutAndOnlyTheUnpaidPartOfALockedInstallmentStaysFixed() {
        val loan = entry(Loan("Jo", 400000, Direction.IOwe)).copy(note = "Course fees")
        val plan = Installments("2027-01-01", 4, 400000, locked = listOf(1, 2))
        val payment = entry(Repay(loan.id, 125000))
        display(loan, entry(LoanDates(loan.id, plan)), payment)
        click("Course fees")
        click("Repayment schedule")
        tap("Adjust amounts")
        node(hasContentDescription("Unlock installment 1"))
        node(hasContentDescription("Lock installment 2"))
        node(hasContentDescription("1 · Feb 1, 2027 (₱)")).assertTextEquals("750.00")
        field("2 · Mar 1, 2027 (₱)", "900")
        awaitKeyboardResize()
        click("Apply amounts")
        awaitKeyboardResize()
        val updated = save("Save schedule").debts.getValue(loan.id)
        assertEquals(275000L, updated.due)
        assertEquals(listOf(75000L, 90000L, 110000L), updated.plan?.amounts)
        assertEquals(listOf(1, 2), updated.plan?.locked)
        assertEquals("2027-02-01", updated.plan?.first)
    }

    @Test fun recordALoanAndScheduleTheRemainingPrincipalWithoutPostingMoneyTwice() {
        display()
        tap("Record a loan")
        tap("Cash loan")
        field("Borrowed from", "Alex Santos")
        field("Amount (₱)", "3000")
        field("What was it for? (optional)", "Laptop repair")
        tap("Choose an account")
        tap("Wallet")
        tap("Review loan")
        node(hasText("Save loan"))
        capture("start")
        val opened = save("Save loan")
        assertEquals(400000L, opened.balance(wallet.id))
        click("Repayment schedule")
        tap("Multiple payments")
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
        node(hasContentDescription("Transaction options")).performClick()
        tap("Undo repayment", fixed = true)
        val undo = save("Confirm")
        assertEquals(400000L, undo.balance(wallet.id))
        assertEquals(300000L, undo.debts.values.single().due)
        assertEquals(0L, runBlocking { store.report(day) }.spending)
    }
}
