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

    @Test fun olderNoteActivityStaysReadableAndDeletionKeepsTheReceipts() {
        val sheet = entry(note)
        val funds = entry(External(CASH, 70000, FlowKind.Increase, "Jamie"))
        val buy = entry(Purchase(85000, noteCredit = 70000))
        val received = entry(NoteItem(sheet.id, 70000, "Jamie", receipt = funds.id, occurredAt = funds.at))
        val spent = entry(NoteItem(sheet.id, 85000, receipt = buy.id, used = 70000, occurredAt = buy.at))
        show(earlier = listOf(entry(Start(50000)), sheet, funds, received, buy, spent),
            openBudget = false, dark = dark) { h, busy -> Surface { SheetsScreen(h, model, busy, {}) } }
        tap("Team gift")
        node(hasText("Previous entries"))
        tap("From Jamie")
        node(hasText("This contribution is in use."))
        ui.onNodeWithContentDescription("Close").performClick()
        node(hasContentDescription("Delete note")).performClick()
        val result = save("Confirm delete")
        assertTrue(result.sheets.isEmpty())
        assertEquals(135000L, result.holdings)
        checkJournal(result, 15000L)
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
        ui.onNodeWithText("Link existing").assertDoesNotExist()
        tap("My payment")
        ui.onNodeWithText("Link existing").assertDoesNotExist()
        tap("Wallet")
        capture("shared")
        val recorded = save("Save expense")
        assertEquals(90000L, recorded.holdings)
        node(hasText("Sam owes you"))
        capture("trip")
        tap("Sam owes you")
        field("Amount (₱)", "100")
        tap("Record in")
        tap("Wallet")
        capture("partial")
        val settled = save("Save payment")
        assertEquals(100000L, settled.holdings)
        assertEquals(20000L, settled.groups.values.single().suggestions().single().cents)
        checkJournal(settled, 30000L)
    }

    @Test fun removingALegacyGroupExpenseKeepsTheOriginalPayment() {
        val group = entry(trip)
        val payment = entry(Purchase(45000, groupShare = 15000))
        val buy = entry(GroupBuy(group.id, trip.members.first().id, 45000,
            trip.split(45000, trip.members.map { it.id }), label = "Tickets", receipt = payment.id, linked = true))
        show(earlier = listOf(entry(Start(50000)), group, payment, buy), openBudget = false, dark = dark) { h, busy ->
            Surface { GroupsScreen(h, model, busy, {}) }
        }
        tap("Weekend trip")
        node(hasText("Tickets"))
        ui.onNodeWithText("Link existing").assertDoesNotExist()
        val linked = runBlocking { store.home().position }
        checkJournal(linked, 15000L)
        tap("Tickets")
        ui.onNodeWithText("Remove expense").assertDoesNotExist()
        node(hasContentDescription("Group expense options")).performClick()
        tap("Edit expense", fixed = true)
        field("Description", "Different")
        node(hasSetTextAction() and hasText("Different")).assertIsDisplayed()
        awaitKeyboardResize()
        node(hasContentDescription("Close")).performClick()
        tap("Discard", fixed = true)
        node(hasContentDescription("Group expense options")).performClick()
        tap("Remove expense", fixed = true)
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
        tap("Record in")
        tap("Daily cash")
        val paid = save("Save payment")
        assertEquals(46000L, paid.available)
        checkJournal(paid, 4000L)
    }

    @Test fun splitPaymentAcrossCashAndWalletAndReverseBothDebits() {
        show(trip, dark = dark) { h, busy -> Surface { GroupsScreen(h, model, busy, {}) } }
        tap("Weekend trip")
        tap("+ Add expense", fixed = true)
        field("Total amount (₱)", "300")
        field("Description", "Taxi")
        ui.onNodeWithText("Link existing").assertDoesNotExist()
        tap("My payment")
        ui.onNodeWithText("Link existing").assertDoesNotExist()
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
        node(hasContentDescription("Group expense options")).performClick()
        tap("Remove expense", fixed = true)
        tap("Reverse payment")
        val reversed = save("Confirm removal")
        assertEquals(150000L, reversed.holdings)
        checkJournal(reversed, 0L)
    }
}
