package com.ggervzsss.gasta.ledger

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ClosedDayTest {
    private val zone = ZoneId.of("Asia/Manila")
    private val now = Instant.parse("2027-01-01T20:00:00Z")
    private val start = now.minusSeconds(3600)
    private val journal = Journal(newId())
    private val home get() = Dashboard(journal.cursor,"2027-01-02",emptyList())
    private fun entry(a: Action) = Entry(a, start.toEpochMilli(), zone.id)
    private val wallet = entry(OpenAccount("Bank",10000))
    private val expense = entry(Purchase(10000))
    private val allocated = Entry(Claim(expense.day,wallet.id,10000), now.toEpochMilli(),zone.id)

    init {
        journal.post(Dashboard(journal.cursor,expense.day,emptyList()).command(
            add = listOf(wallet, entry(Start(20000)), expense)
        ), start)
        journal.post(home.command(add = listOf(allocated,Entry(Start(),now.toEpochMilli(),zone.id))),now)
    }

    @Test fun v03AdjustActualSavingsAndLateExpenseTogether() {
        val before = journal.cursor
        val late = entry(Purchase(4000))
        val c = home.closedChange(home.command(add = listOf(late)),null)!!
        assertEquals(4000,c.needed)
        assertThrows(IllegalArgumentException::class.java) { journal.post(c.command,now) }
        assertEquals(before, journal.cursor)
        val fixed = c.reviseClaims(listOf(allocated), mapOf(allocated.id to 4000))
        assertTrue(journal.post(fixed, now))
        assertFalse(journal.post(fixed, now))
        assertEquals(16000,home.position.balance(wallet.id))
        assertEquals(6000,(journal.find(allocated.id)!!.entry.action as Claim).cents)
        assertEquals(4000,journal.find(late.id)!!.effect.spending)
    }

    @Test fun v03PreserveFullTransferWithActualSource() {
        val c = home.closedChange(home.command(add = listOf(entry(Purchase(4000)))),null)!!
        journal.post(c.correctSource(wallet.id),now)
        assertEquals(allocated,journal.find(allocated.id)!!.entry)
        assertEquals(16000,home.position.balance(wallet.id))
        assertTrue(home.position.pending.isEmpty())
    }

    @Test fun v25SplitAllNewlyAvailableMoneyAndKeepExistingDeposit() {
        val original = home.command(replace = listOf(expense.copy(action = Purchase(8000))), reason = "Correct")
        val c = home.closedChange(original,expense)!!
        val before = journal.cursor
        assertThrows(IllegalArgumentException::class.java) {
            c.distribute(mapOf(wallet.id to 500L,CASH to 1499L),now,zone)
        }
        val full = c.distribute(mapOf(wallet.id to 500L,CASH to 1500L),now,zone)
        assertEquals(before,journal.cursor)
        assertTrue(journal.post(full,now))
        assertFalse(journal.post(full,now))
        assertEquals(20500,home.position.balance(wallet.id))
        assertEquals(1500,home.position.available)
        assertEquals(allocated,journal.find(allocated.id)!!.entry)
        assertTrue(home.position.pending.isEmpty())
    }

    @Test fun closedDayReassignsOnlyThePurchaseAndKeepsItsOffset() {
        val loan = entry(Loan("Jo", 3000, Direction.IOwe))
        journal.post(home.command(add = listOf(loan)), now)
        val share = PersonAmount("Jo", 2000)
        val late = entry(Purchase(4000, advanced = listOf(share)))
        val offset = entry(offsetPayment(mapOf(loan.id to 2000L), mapOf(share.id to 2000L)))
        val change = requireNotNull(home.closedChange(home.command(add = listOf(late, offset)), null))
        assertEquals(4000L, change.needed)
        journal.post(change.correctSource(wallet.id), now)
        assertEquals(16000L, home.position.balance(wallet.id))
        assertEquals(1000L, home.position.debts.getValue(loan.id).due)
        assertEquals(0L, home.position.debts.getValue(share.id).due)
        assertEquals(2000L, journal.find(late.id)!!.effect.spending)
        assertTrue(journal.find(offset.id)!!.effect.changes.isEmpty())
    }
}
