package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.loans.LoansScreen
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import com.ggervzsss.gasta.app.loans.ApplyShare
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class FinancingJourneyTest : LedgerScreenFixture() {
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

    @Test fun cashLoanWithInterestAndFinalRounding() {
        display()
        tap("Record a loan")
        capture("types")
        tap("Cash loan")
        field("Borrowed from", "Sample lender")
        field("Amount (₱)", "10000")
        tap("Choose an account")
        tap("Wallet")
        field("Total interest (₱)", "5400")
        tap("Monthly")
        field("First due date · YYYY-MM-DD", "2027-01-28")
        awaitKeyboardResize()
        tap("Review installments")
        node(hasText("₱1,283.37"))
        capture("finance-review")
        val opened = save("Save loan")
        assertEquals(1100000L, opened.balance(wallet.id))
        val id = opened.debts.keys.single()
        assertEquals(1540000L, opened.debts.getValue(id).due)
        click("Installments")
        node(hasText("Next payment", substring = true))
        capture("installments")
        click("Record payment")
        node(hasContentDescription("Amount paid (₱)")).assertTextEquals("1283.33")
        tap("Choose an account")
        tap("Wallet")
        capture("finance-pay")
        val paid = save("Save payment")
        assertEquals(1411667L, paid.debts.getValue(id).due)
        assertEquals(971667L, paid.balance(wallet.id))
        assertEquals(45000L, runBlocking { store.report(day) }.spending)
        node(hasText("Interest"))
        capture("finance-receipt")
        verifyBackup(paid)
    }

    @Test fun partialPurchaseFromOutsideDoesNotChargeWallet() {
        display()
        tap("Record a loan")
        tap("Financed purchase")
        field("What did you buy?", "Shirt")
        field("Who paid for it?", "Society")
        field("Purchase price (₱)", "500")
        awaitKeyboardResize()
        tap("Review loan")
        val opened = save("Save loan")
        assertEquals(0L, runBlocking { store.report(day) }.spending)
        click("Record payment")
        field("Amount paid (₱)", "100")
        awaitKeyboardResize()
        tap("Record only")
        capture("finance-outside")
        val after = save("Save payment")
        assertEquals(opened.holdings, after.holdings)
        assertEquals(40000L, after.debts.values.single().due)
        assertEquals(10000L, runBlocking { store.report(day) }.spending)
        verifyBackup(after)
    }

    @Test fun offsetTwoCreditsAndUndoBothTogether() {
        val meal = entry(Loan("Jo", 17650, Direction.IOwe, terms = LoanTerms(LoanType.Purchase))).copy(note = "Meal")
        val a = entry(Loan("Jo", 5880, Direction.OwedToMe)).copy(note = "Market")
        val b = entry(Loan("Jo", 1350, Direction.OwedToMe)).copy(note = "Bus")
        display(meal, a, b)
        click("Meal")
        tap("Offset ₱72.30")
        tap("Market")
        tap("Bus")
        tap("Review offset")
        capture("offset-review")
        val after = save("Confirm offset")
        assertEquals(10420L, after.debts.getValue(meal.id).due)
        assertEquals(0L, after.totalOwed(Direction.OwedToMe))
        assertEquals(150000L, after.holdings)
        assertEquals(7230L, runBlocking { store.report(day) }.spending)
        verifyBackup(after)
        capture("offset-receipt")
        node(hasContentDescription("Transaction options")).performClick()
        tap("Undo offset", fixed = true)
        val before = save("Confirm")
        assertEquals(17650L, before.debts.getValue(meal.id).due)
        assertEquals(7230L, before.totalOwed(Direction.OwedToMe))
        assertEquals(0L, runBlocking { store.report(day) }.spending)
    }

    @Test fun sharedPurchaseAppliesCreditOnlyOnce() {
        val meal = entry(Loan("Sam", 17650, Direction.IOwe, terms = LoanTerms(LoanType.Purchase))).copy(note = "Lunch")
        val share = PersonAmount("Sam", 5880)
        val expense = Purchase(11760, mapOf(wallet.id to 11760L), advanced = listOf(share))
        show(earlier = listOf(meal), dark = theme == "dark") { h, busy ->
            var visible by remember { mutableStateOf(true) }
            if (visible) ApplyShare(expense, h, model, busy, {}) { offsets ->
                model.submit(h.command(add = listOf(entry(expense)) + offsets.map(::entry))) { visible = false }
            }
        }
        tap("Lunch")
        capture("offset-share")
        val after = save("Save expense and offset")
        assertEquals(11770L, after.debts.getValue(meal.id).due)
        assertEquals(0L, after.debts.getValue(share.id).due)
        assertEquals(88240L, after.balance(wallet.id))
        assertEquals(11760L, runBlocking { store.report(day) }.spending)
        verifyBackup(after)
    }

    @Test fun reviewSettledClassificationBeforeChangingAnalytics() {
        val loan = entry(Loan("Jo", 25000, Direction.IOwe)).copy(note = "Textbook")
        val payment = entry(Repay(loan.id, 25000))
        display(loan, payment)
        click("Settled loans")
        click("Borrowed · Textbook")
        icon("Loan options")
        tap("Edit loan")
        tap("Purchase")
        tap("Review changes")
        node(hasText("Change in spending"))
        assertEquals(0L, runBlocking { store.report(day) }.spending)
        val updated = save("Confirm classification")
        assertEquals(25000L, runBlocking { store.report(day) }.spending)
        assertEquals(0L, updated.debts.getValue(loan.id).due)
        assertEquals(150000L, updated.holdings)
        assertEquals(payment, runBlocking { store.detail(payment.id) }?.entry)
        verifyBackup(updated)
    }

    private fun verifyBackup(position: Position) = runBlocking {
        val backups = LedgerBackups(store, clock)
        assertEquals(position, backups.preview(backups.exportPortable()).position)
    }
}
