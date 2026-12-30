package com.ggervzsss.gasta.ledger

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class GroupPaymentsTest {
    private val now = Instant.parse("2027-01-05T12:00:00Z")
    private val journal = Journal("trip")
    private val home get() = Dashboard(journal.cursor, budgetDay(now).toString(), emptyList())
    private fun entry(action: Action) = Entry(action, now.toEpochMilli(), "Asia/Manila")
    private val members = listOf(Member("You", true, "me"), Member("Jo", id = "jo"), Member("Pat", id = "pat"))
    private val group = Group("Trip", members)
    private val trip = entry(group)
    private val parts = group.split(90000, members.map { it.id })
    private val book get() = home.position.groups.getValue(trip.id)

    init { journal.post(home.command(add = listOf(trip, entry(Start(200000)))), now) }

    @Test fun severalPayersSettleOnlyTheirNetBalances() {
        val groupRow = entry(GroupBuy(trip.id, "me", 90000, parts, payments = mapOf("me" to 60000L, "jo" to 30000L)))
        val payment = entry(Purchase(60000, category = "food"))
        val command = home.recordGroupExpense(groupRow, payment)
        assertTrue(journal.post(command, now))
        assertFalse(journal.post(command, now))
        assertEquals(mapOf("me" to 30000L, "jo" to 0L, "pat" to -30000L), book.balances())
        assertEquals(140000L, home.position.available)
        assertTrue(home.position.debts.isEmpty())
        val settle = entry(Settlement(trip.id, "pat", "me", 10000L, CASH))
        journal.post(home.command(add = listOf(settle)), now)
        assertEquals(20000L, book.suggestions().single().cents)
        assertEquals(30000L, journal.active().map { it.effect.spending }.total())
        assertEquals(150000L, home.position.available)
        assertThrows(IllegalArgumentException::class.java) {
            journal.post(home.command(remove = listOf(payment.id), reason = "Detach"), now)
        }
    }

    @Test fun trackAShareBeforeCashLeavesAndNeverChargeItTwice() {
        val bill = entry(GroupBuy(trip.id, "jo", 90000, parts))
        journal.post(home.recordGroupExpense(bill, entry(Purchase(30000, emptyMap()))), now)
        assertEquals(200000L, home.position.available)
        val payment = entry(Settlement(trip.id, "me", "jo", 30000, CASH))
        journal.post(home.command(add = listOf(payment)), now)
        assertEquals(170000L, home.position.available)
        assertEquals(30000L, journal.active().map { it.effect.spending }.total())
    }

    @Test fun linkingAndRemovingRestoreTheOriginalReceipt() {
        val bill = entry(GroupBuy(trip.id, "me", 90000, parts))
        val receipt = entry(Purchase(90000))
        journal.post(home.command(add = listOf(receipt)), now)
        val shared = receipt.copy(action = Purchase(90000, groupShare = 30000))
        val prior = bill.copy(action = (bill.action as GroupBuy).copy(receipt = receipt.id, linked = true))
        journal.post(home.command(add = listOf(prior), replace = listOf(shared), reason = "Link group expense"), now)
        journal.post(home.recordGroupExpense(bill.copy(note = "Revised"), shared, editing = true), now)
        assertTrue(book.purchases.getValue(bill.id).linked)
        assertThrows(IllegalArgumentException::class.java) { home.removeGroupExpense(prior, shared, false) }
        assertEquals(110000L, home.position.cash)
        assertEquals(30000L, journal.find(receipt.id)!!.effect.spending)
        assertThrows(IllegalArgumentException::class.java) {
            journal.post(home.command(remove = listOf(bill.id), reason = "Break link"), now)
        }
        journal.post(home.removeGroupExpense(journal.find(bill.id)!!.entry, journal.find(receipt.id)!!.entry, true), now)
        assertEquals(receipt, journal.find(receipt.id)!!.entry)
        assertEquals(110000L, home.position.cash)
    }

    @Test fun rejectUnbalancedPaymentsAndUnpairedSpending() {
        val invalid = entry(GroupBuy(trip.id, "me", 90000, parts, payments = mapOf("me" to 80000L)))
        assertThrows(IllegalArgumentException::class.java) { journal.post(home.command(add = listOf(invalid)), now) }
        assertThrows(IllegalArgumentException::class.java) {
            journal.post(home.command(add = listOf(entry(Purchase(1000, groupShare = 0)))), now)
        }
        assertEquals(200000L, home.position.available)
    }
}
