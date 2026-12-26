package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.groups.GroupsScreen
import com.ggervzsss.gasta.app.notes.SheetsScreen
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.ledger.Group
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SharedMoneyJourneyTest : LedgerScreenFixture() {
    private val dark = InstrumentationRegistry.getArguments().getString("theme") == "dark"
    private val note = OpenSheet("Team gift", amount = 500000)
    private val trip = Group("Weekend trip", listOf(Member("You", true), Member("Jo"), Member("Sam")), icon = GroupIcon.Trip)

    private fun capture(name: String) {
        ui.waitForIdle()
        captureFixtureWindow(name + if (dark) "-dark" else "-light")
    }

    private fun checkJournal(expected: Position, spending: Long) = runBlocking {
        val report = store.report(day)
        assertEquals(spending, report.spending)
        assertEquals(50000L, report.income)
        val backups = LedgerBackups(store, clock)
        assertEquals(expected, backups.preview(backups.exportPortable()).position)
    }

    @Test fun applyReceivedFundsToTheFullWalletPayment() {
        show(note, dark = dark) { h, busy -> Surface { SheetsScreen(h, model, busy, {}) } }
        tap("Team gift")
        tap("+ Add transaction", fixed = true)
        tap("Receive contribution")
        field("Amount (₱)", "700")
        field("Received from", "Jamie")
        tap("Received in")
        tap("Wallet")
        capture("receive")
        assertEquals(220000L, save("Save contribution").holdings)
        tap("+ Add transaction", fixed = true)
        tap("Record expense")
        field("Amount (₱)", "850")
        tap("Payment")
        tap("Wallet")
        tap("Use contributions")
        field("Covered amount (₱)", "700")
        tap("Apply amount")
        capture("funded")
        val result = save("Save expense")
        assertEquals(135000L, result.holdings)
        checkJournal(result, 15000L)
        node(hasText("From Jamie"))
        capture("journal")
        tap("Contributions received")
        node(hasText("Available to use"))
    }

    @Test fun linkAndDetachAPreviousPurchaseWithoutChangingSpending() {
        show(Purchase(4500), note, dark = dark) { h, busy -> Surface { SheetsScreen(h, model, busy, {}) } }
        tap("Team gift")
        tap("Link existing")
        tap(money(4500))
        node(hasText("Review link"))
        capture("review")
        val linked = save("Link transaction")
        assertEquals(145500L, linked.holdings)
        assertTrue(runBlocking { store.linkCandidates(false, null, 0) { true }.isEmpty() })
        tap("−" + money(4500))
        tap("Unlink transaction")
        assertEquals(linked, save("Confirm removal"))
        checkJournal(linked, 4500L)
    }

    @Test fun payWithTwoMembersAndReceiveAPartialSettlement() {
        show(trip, dark = dark) { h, busy -> Surface { GroupsScreen(h, model, busy, {}) } }
        tap("Weekend trip")
        tap("+ Add expense", fixed = true)
        field("Total amount (₱)", "900")
        field("Description", "Dinner")
        tap("Paid by")
        tap("Several people")
        node(hasContentDescription("Include Jo")).performClick()
        field("You (₱)", "600")
        field("Jo (₱)", "300")
        capture("payers")
        tap("Apply payments")
        tap("My payment")
        tap("Wallet")
        capture("shared")
        val recorded = save("Save expense")
        assertEquals(90000L, recorded.holdings)
        node(hasText("Sam owes you"))
        capture("trip")
        tap("Sam owes you")
        field("Amount (₱)", "100")
        tap("New movement")
        tap("Choose an account")
        tap("Wallet")
        capture("partial")
        val settled = save("Save payment")
        assertEquals(100000L, settled.holdings)
        assertEquals(20000L, settled.groups.values.single().suggestions().single().cents)
        checkJournal(settled, 30000L)
    }

    @Test fun linkAReceiptAndKeepTheOriginalPaymentOnRemoval() {
        show(Purchase(45000), trip, dark = dark) { h, busy -> Surface { GroupsScreen(h, model, busy, {}) } }
        tap("Weekend trip")
        tap("Link existing")
        tap(money(45000))
        field("Description", "Tickets")
        awaitKeyboardResize()
        node(hasText("Link expense")).performScrollTo()
        val linked = save("Link expense")
        assertEquals(105000L, linked.holdings)
        checkJournal(linked, 15000L)
        tap("Tickets")
        tap("Remove expense")
        val kept = save("Confirm removal")
        assertEquals(linked.holdings, kept.holdings)
        checkJournal(kept, 45000L)
    }

    @Test fun trackOnlyMyShareWhenAnotherMemberPays() {
        show(trip, dark = dark) { h, busy -> Surface { GroupsScreen(h, model, busy, {}) } }
        tap("Weekend trip")
        tap("+ Add expense", fixed = true)
        field("Total amount (₱)", "120")
        field("Description", "Lunch")
        tap("Paid by")
        tap("Jo")
        tap("Track my share")
        val tracked = save("Save expense")
        assertEquals(150000L, tracked.holdings)
        checkJournal(tracked, 4000L)
        tap("You owe Jo")
        tap("New movement")
        tap("Choose an account")
        tap("Daily cash")
        val paid = save("Save payment")
        assertEquals(46000L, paid.available)
        checkJournal(paid, 4000L)
    }

    @Test fun linkAnExistingDepositAndKeepASeparateNoteOnlyPurchase() {
        show(External(wallet.id, 25000, FlowKind.Deposit), note, dark = dark) { h, busy ->
            Surface { SheetsScreen(h, model, busy, {}) }
        }
        tap("Team gift")
        tap("Link existing")
        tap("Contributions")
        tap(money(25000))
        field("Received from", "Alex")
        val received = save("Link transaction")
        assertEquals(175000L, received.holdings)
        tap("+ Add transaction", fixed = true)
        tap("Record expense")
        field("Amount (₱)", "100")
        val saved = save("Save to note")
        assertEquals(received, saved)
        checkJournal(saved, 0L)
        val rows = runBlocking { store.dependents(saved.sheets.keys.single()) }
        val totals = rows.map { it.entry.action as NoteItem }.noteTotals()
        assertEquals(10000L, totals.spent)
        assertEquals(25000L, totals.available)
    }

    @Test fun splitPaymentAcrossCashAndWalletAndReverseBothDebits() {
        show(trip, dark = dark) { h, busy -> Surface { GroupsScreen(h, model, busy, {}) } }
        tap("Weekend trip")
        tap("+ Add expense", fixed = true)
        field("Total amount (₱)", "300")
        field("Description", "Taxi")
        tap("My payment")
        tap("Split payment")
        tap("+ Add source")
        tap("Daily budget")
        field("Amount (₱)", "100")
        tap("Add source")
        tap("+ Add source")
        tap("Account")
        tap("Wallet")
        tap("Cover the remainder")
        tap("Apply split")
        val paid = save("Save expense")
        assertEquals(40000L, paid.available)
        assertEquals(80000L, paid.accounts.getValue(wallet.id).balance)
        checkJournal(paid, 10000L)
        tap("Taxi")
        tap("Remove expense")
        tap("Reverse payment")
        val reversed = save("Confirm removal")
        assertEquals(150000L, reversed.holdings)
        checkJournal(reversed, 0L)
    }
}
