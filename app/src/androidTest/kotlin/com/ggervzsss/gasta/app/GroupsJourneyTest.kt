package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.groups.GroupsScreen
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

    @Test fun suggestedDescriptionStaysOutOfTheExpenseUntilChosen() {
        val earlier = Entry(group, clock.millis() - 5 * 86400000L, clock.zone.id)
        val shares = group.split(9000, listOf(me.id, jo.id, pat.id))
        val meals = (1..3).map {
            Entry(GroupBuy(earlier.id, me.id, 9000, shares, label = "Lunch"),
                clock.millis() - it * 86400000L, clock.zone.id)
        }
        display(earlier, *meals.toTypedArray())
        click("Baguio weekend")
        click("+ Add expense")
        val accept = node(hasContentDescription("Use suggested description, Lunch"))
        node(hasContentDescription("Description")).assertTextEquals("")
        accept.performScrollTo().performClick()
        node(hasContentDescription("Description")).assertTextEquals("Lunch")
        field("Description", "Lunch and snacks")
        node(hasContentDescription("Description")).assertTextEquals("Lunch and snacks")
        assertEquals(1L, runBlocking { store.home() }.cursor.revision)
    }

    @Test fun settleWithoutOfferingMerchantReturns() {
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
        node(hasText("Group only"))
        ui.onNodeWithText("Link existing").assertDoesNotExist()
        ui.onNodeWithText("New movement").assertDoesNotExist()
        tap("Record in")
        tap("Wallet")
        tap("Record in")
        tap("Group only")
        capture("settle")
        val settled = save("Save payment")
        assertTrue(settled.groups.getValue(trip.id).suggestions().isEmpty())
        assertEquals(150000L, settled.holdings)
        assertNull(settled.groups.getValue(trip.id).settlements.values.single().account)
        click("Taxi ride")
        node(hasText("Expense details"))
        ui.onNodeWithText("Record merchant refund").assertDoesNotExist()
        icon("Close")
        icon("Back")
        node(hasText("Baguio weekend"))
        capture("groups")
    }

    @Test fun keepLegacyCreditAfterUnlinkingGroupCredit() {
        val expense = entry(GroupBuy(trip.id, me.id, 9000, group.split(9000, listOf(me.id, jo.id, pat.id)), label = "Dinner"))
        val purchase = entry(Purchase(9000))
        val personal = entry(Refund(purchase.id, CASH, 1500, 1500))
        val credit = entry(GroupRefund(trip.id, expense.id, me.id, 1500,
            mapOf(me.id to 500L, jo.id to 500L, pat.id to 500L), personal.id))
        show(earlier = listOf(entry(Start(50000)), trip, expense, purchase, personal, credit), openBudget = false,
            dark = theme == "dark") { home, busy -> Surface { GroupsScreen(home, model, busy, {}) } }
        click("Baguio weekend")
        val after = runBlocking { store.home().position }
        assertEquals(42500L, after.available)
        assertEquals(personal.id, after.groups.getValue(trip.id).refunds.values.single().link)
        click("Group credit")
        tap("Linked credit")
        node(hasText("Your credit"))
        ui.onAllNodesWithContentDescription("Close").onLast().performClick()
        node(hasContentDescription("Group credit options")).performClick()
        tap("Remove credit", fixed = true)
        assertEquals(42500L, save("Confirm removal").available)
        assertEquals(1500L, runBlocking { store.report(day) }.refund)
    }
}
