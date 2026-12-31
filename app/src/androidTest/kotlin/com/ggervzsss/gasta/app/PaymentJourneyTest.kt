package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.activity.all
import com.ggervzsss.gasta.app.loans.LoansScreen
import com.ggervzsss.gasta.app.payments.BillsScreen
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PaymentJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private var receipt = ""
    private fun display(vararg events: Entry) {
        show(earlier = events.toList(), dark = theme == "dark") { h, busy ->
            var loans by remember { mutableStateOf(false) }
            var selected by remember { mutableStateOf<String?>(null) }
            fun open(id: String) { receipt = id; selected = id }
            Surface {
                if (loans) LoansScreen(h, model, busy, { loans = false }, ::open)
                else BillsScreen(h, model, busy, { loans = true }, ::open)
                selected?.let { ReceiptPanel(model, h, it, busy, { selected = null }) }
            }
        }
    }
    private fun icon(label: String) = node(hasContentDescription(label)).performClick()
    private fun click(label: String) = node(hasText(label) and hasClickAction()).performClick()
    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("$label-$theme")
    }

    @Test fun payOneInstallmentFromTwoDestinationsAndUndoOnlyTheLaterPart() {
        val loan = entry(Loan("Alex Santos", 30000, Direction.IOwe)).copy(note = "Laptop repair")
        display(loan, entry(LoanDates(loan.id, Installments("2027-01-01", 3, 30000, amounts = listOf(10000L, 12500L, 7500L)))),
            entry(ChangeBill("Water", "2027-01-11", monthly = true)),
            entry(ChangeBill("Membership", "2027-01-02", 79900)))
        node(hasText("₱899.00"))
        capture("overview")
        click("Left to pay")
        node(hasText("Recurring bills"))
        capture("summary")
        node(hasContentDescription("Close")).performClick()
        click("Filter")
        tap("Loan payments")
        click("Alex Santos")
        tap("Repayment schedule")
        node(hasText("Mar 1, 2027"))
        node(hasText("₱125.00"))
        node(hasText("₱75.00"))
        capture("schedule")
        tap("Back to payment")
        tap("Record payment")
        field("Amount paid (₱)", "40")
        awaitKeyboardResize()
        node(hasText("Choose an account")).performScrollTo().assertIsDisplayed()
        capture("payment-account")
        tap("Choose an account")
        tap("Wallet")
        capture("part")
        val partial = save("Save payment")
        node(hasText("Left on installment"))
        assertEquals(26000L, partial.debts.getValue(loan.id).due)
        val first = receipt
        icon("Close")
        node(hasText("Partly paid"))
        icon("Back")
        click("Alex Santos")
        click("Activity")
        click("Loan repayment")
        node(hasText("Left on installment"))
        assertEquals(first, receipt)
        icon("Close")
        click("Record payment")
        node(hasContentDescription("Amount paid (₱)")).assertTextEquals("60.00")
        tap("Choose an account")
        tap("Wallet")
        val paid = save("Save payment")
        node(hasText("Left on installment"))
        val second = receipt
        assertNotEquals(first, second)
        assertEquals(90000L, paid.balance(wallet.id))
        icon("Close")
        icon("Back")
        icon("Back")
        click("Paid  1")
        click("Alex Santos")
        node(hasText("Already paid"))
        capture("paid")
        ui.onAllNodesWithText("View receipt").assertCountEquals(2).onLast().performClick()
        node(hasText("Left on installment"))
        assertEquals(second, receipt)
        capture("receipt")
        node(hasContentDescription("Transaction options")).performClick()
        tap("Undo repayment", fixed = true)
        val undone = save("Confirm")
        assertEquals(96000L, undone.balance(wallet.id))
        assertEquals(26000L, undone.debts.getValue(loan.id).due)
        assertEquals(1, runBlocking { store.all(day) }.count { it.entry.action is Repay })
    }

    @Test fun billOptionsOpenOneStepAndKeepTheRecordedBillUntilConfirmed() {
        display(entry(ChangeBill("Water", "2027-01-31", monthly = true)))
        ui.onNodeWithText("View breakdown").assertDoesNotExist()
        icon("View breakdown")
        node(hasText("Recurring bills"))
        icon("Close")
        click("Water")
        icon("Bill options")
        tap("Edit bill", fixed = true)
        field("Bill name", "Other")
        node(hasSetTextAction() and hasText("Other")).assertIsDisplayed()
        awaitKeyboardResize()
        icon("Close")
        tap("Discard", fixed = true)
        icon("Bill options")
        tap("Archive bill", fixed = true)
        tap("Cancel")
        icon("Bill options")
        tap("Archive bill", fixed = true)
        val archived = save("Archive bill")
        assertTrue(archived.bills.values.single().archived)
        assertEquals("Water", archived.bills.values.single().name)
    }

    @Test fun splitAVariableBillAndRestoreThePriceOnUndo() {
        display(entry(ChangeBill("Water", "2027-01-31", monthly = true)))
        click("Water")
        tap("Set bill amount")
        field("Amount due (₱)", "175.50")
        save("Save amount")
        tap("Record payment")
        tap("Payment")
        tap("Split")
        tap("+ Add source")
        tap("Account")
        tap("Wallet")
        field("Amount (₱)", "75.50")
        tap("Add source")
        tap("Apply split")
        node(hasText("Split · 2 sources"))
        capture("sources")
        val paid = save("Save payment")
        assertEquals(40000L, paid.available)
        assertEquals(92450L, paid.balance(wallet.id))
        assertEquals(17550L, runBlocking { store.report(day) }.spending)
        assertEquals("2027-02-28", paid.bills.values.single().due)
        assertNull(paid.bills.values.single().amountDue)
        node(hasText("Paid early"))
        capture("bill")
        icon("Expense options")
        tap("Undo payment", fixed = true)
        tap("Go back")
        icon("Expense options")
        tap("Undo payment", fixed = true)
        val undone = save("Confirm")
        assertEquals(17550L, undone.bills.values.single().amountDue)
        assertEquals(150000L, undone.holdings)
        assertEquals(0L, runBlocking { store.report(day) }.spending)
    }
}
