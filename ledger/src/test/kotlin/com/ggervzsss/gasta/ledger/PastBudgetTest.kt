package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class PastBudgetTest {
    private val zone = ZoneId.of("Asia/Manila")
    private val yesterday = Instant.parse("2026-12-31T20:00:00Z")
    private val now = yesterday.plusSeconds(86400L)
    private val journal = Journal("past")
    private val today get() = Dashboard(journal.cursor,"2027-01-02",emptyList())
    private fun entry(a: Action, time: Instant) = Entry(a,time.toEpochMilli(),zone.id)

    @Test fun historicalOpeningAfterLaterStartRequiresEveryCentavoAssigned() {
        val wallet = entry(OpenAccount("Wallet",50000),yesterday)
        journal.post(today.command(add = listOf(wallet,entry(Start(20000),now))),now)
        val before = journal.cursor
        assertThrows(IllegalArgumentException::class.java) {
            today.missedOpening(yesterday,zone,now,12345,wallet.id,mapOf(CASH to 12344L))
        }
        assertEquals(before,journal.cursor)
        val c = today.missedOpening(yesterday,zone,now,12345,wallet.id,mapOf(CASH to 12000L,wallet.id to 345L))
        assertTrue(journal.post(c,now))
        assertFalse(journal.post(c,now))
        assertEquals(32000,today.position.available)
        assertEquals(38000,today.position.balance(wallet.id))
        assertEquals(70000,today.position.holdings)
        assertTrue(today.position.pending.isEmpty())
        assertEquals(0,journal.active().map { it.effect.spending }.total())
        val duplicate = today.missedOpening(yesterday,zone,now,100,null,mapOf(CASH to 100L))
        assertThrows(IllegalArgumentException::class.java) { journal.post(duplicate,now) }
    }

    @Test fun aLateBudgetWithoutLaterStartLeavesTheActualRemainderForReview() {
        val c = today.missedOpening(yesterday,zone,now,10000,null,emptyMap())
        journal.post(c,now)
        journal.post(today.command(add = listOf(entry(Purchase(7000),yesterday.plusSeconds(200)))),now)
        assertEquals(mapOf("2027-01-01" to 3000L),today.position.pending)
        assertFalse(today.active)
        journal.post(today.setup(now,zone,50000),now)
        assertEquals(53000,today.position.available)
    }

    @Test fun aMissedOpeningMustNotOverdrawAnEarlierBalance() {
        val wallet = entry(OpenAccount("Wallet",10000),yesterday)
        val withdrawal = entry(External(wallet.id,10000,FlowKind.Withdrawal),yesterday.plusSeconds(60))
        val deposit = entry(External(wallet.id,10000,FlowKind.Deposit),now)
        journal.post(today.command(add = listOf(wallet,withdrawal,deposit)),now)
        val before = journal.cursor
        val missed = today.missedOpening(yesterday,zone,now,5000,wallet.id,emptyMap())
        assertThrows(IllegalArgumentException::class.java) { journal.post(missed,now) }
        assertEquals(before,journal.cursor)
    }
}
