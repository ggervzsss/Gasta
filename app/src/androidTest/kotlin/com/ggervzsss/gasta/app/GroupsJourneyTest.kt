package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.ledger.Group
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class GroupsJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private val me = Member("You", true)
    private val jo = Member("Jo")
    private val pat = Member("Pat")
    private val group = Group("Baguio weekend", listOf(me, jo, pat), icon = GroupIcon.Trip)
    private val trip = entry(group)

    private fun display(vararg events: Entry) {
        show(earlier = events.toList(), dark = theme == "dark") { home, busy ->
            Surface { GroupsScreen(home, model, busy, {}) }
        }
    }
    private fun click(label: String) = node(hasText(label) and hasClickAction()).performClick()
    private fun icon(label: String) = node(hasContentDescription(label)).performClick()
    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("$label-$theme")
    }

    @Test fun createAnExactSplitAndAddAMemberWithoutChangingEarlierExpenses() {
        display()
        click("Create a group")
        field("Group name", "Office lunches")
        icon("Food")
        field("Member 2", "Sam")
        tap("+ Add member")
        field("Member 3", "Pat")
        capture("create")
        save("Create group")
        click("+ Add expense")
        field("Total amount (₱)", "450")
        field("Description", "Lunch at the market")
        tap("Split between")
        tap("Exact amounts")
        field("You (₱)", "200")
        field("Sam (₱)", "150")
        field("Pat (₱)", "90")
        node(hasText("Apply split")).assertIsNotEnabled()
        field("Pat (₱)", "100")
        node(hasText("Apply split")).performScrollTo()
        capture("shares")
        tap("Apply split")
        node(hasText("Your share"))
        capture("expense")
        val result = save("Save expense")
        val before = result.groups.values.single()
        assertEquals(listOf(20000L,15000L,10000L), before.share().values.toList())
        assertEquals(150000L, result.holdings)
        click("Balances")
        node(hasText("Sam → You"))
        capture("balances")
        icon("Group options")
        tap("Edit group")
        tap("+ Add member")
        field("Member 4", "Dani")
        val updated = save("Save group").groups.values.single()
        assertEquals(before.share().values.toList() + 0L, updated.share().values.toList())
        assertEquals(0L, runBlocking { store.report(day) }.spending)
    }

    @Test fun refundAnExpenseAfterSettlementAndUndoOnlyTheGroupRefund() {
        display(trip)
        click("Baguio weekend")
        click("+ Add expense")
        field("Total amount (₱)", "100")
        field("Description", "Taxi ride")
        tap("Split between")
        icon("Include Pat")
        tap("Apply split")
        val spent = save("Save expense")
        val book = spent.groups.getValue(trip.id)
        assertEquals(0L, book.share().getValue(pat.id))
        click("Settle up")
        tap("Jo → You")
        node(hasText("Group only. Your budget and accounts stay the same."))
        capture("settle")
        val settled = save("Save payment")
        assertTrue(settled.groups.getValue(trip.id).suggestions().isEmpty())
        click("Taxi ride")
        tap("Record merchant refund")
        field("Refund amount (₱)", "30")
        // The keyboard and the new share rows can both move the review action.
        InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(600, 5000)
        node(hasText("Review refund")).performScrollTo().assertIsDisplayed().assertIsEnabled()
        capture("refund-amount")
        tap("Review refund")
        node(hasText("Review group refund"))
        node(hasText("You → Jo"))
        capture("refund")
        val after = save("Confirm refund")
        assertEquals(1500L, after.groups.getValue(trip.id).suggestions().single().cents)
        assertEquals(150000L, after.holdings)
        node(hasText("Merchant refund"))
        capture("activity")
        click("Merchant refund")
        tap("Undo refund")
        val undone = save("Confirm removal")
        assertTrue(undone.groups.getValue(trip.id).suggestions().isEmpty())
        icon("Back")
        node(hasText("Baguio weekend"))
        capture("groups")
    }

    @Test fun attachAnExistingPersonalRefundAndKeepItAfterUndo() {
        val expense = entry(GroupBuy(trip.id, me.id, 9000, group.split(9000, listOf(me.id, jo.id, pat.id)), label = "Dinner"))
        val purchase = entry(Purchase(9000))
        val personal = entry(Refund(purchase.id, CASH, 1500, 1500))
        show(earlier = listOf(entry(Start(50000)), trip, expense, purchase, personal), openBudget = false,
            dark = theme == "dark") { home, busy -> Surface { GroupsScreen(home, model, busy, {}) } }
        click("Baguio weekend")
        click("Dinner")
        tap("Record merchant refund")
        field("Refund amount (₱)", "15")
        tap("Link personal refund")
        node(hasText("Daily cash · ", substring = true) and hasClickAction()).performScrollTo().performClick()
        tap("Review refund")
        val after = save("Confirm refund")
        assertEquals(42500L, after.available)
        assertEquals(personal.id, after.groups.getValue(trip.id).refunds.values.single().link)
        click("Merchant refund")
        tap("Personal refund")
        node(hasText("Your refund"))
        icon("Close")
        tap("Undo refund")
        assertEquals(42500L, save("Confirm removal").available)
        assertEquals(1500L, runBlocking { store.report(day) }.refund)
    }
}
