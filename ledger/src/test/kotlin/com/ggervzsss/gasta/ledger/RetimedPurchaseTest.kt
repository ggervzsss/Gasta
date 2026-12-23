package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class RetimedPurchaseTest {
    @Test fun moveBetweenClosedDaysAndReconcileBothDatesAsOneCorrection() {
        val zone = ZoneId.of("Asia/Manila")
        val first = Instant.parse("2026-12-31T04:00:00Z")
        val second = first.plusSeconds(86400)
        val today = second.plusSeconds(86400)
        val journal = Journal(newId())
        fun home(at: Instant) = Dashboard(journal.cursor, budgetDay(at).toString(), emptyList())
        fun entry(action: Action) = Entry(action, first.toEpochMilli(), zone.id)
        val bank = entry(OpenAccount("Wallet", 15000))
        val old = entry(Purchase(4000))
        journal.post(home(first).command(add = listOf(bank, entry(Start(10000)), old)), first)
        journal.post(home(second).command(add = listOf(
            Entry(Claim("2026-12-31", bank.id, 6000), second.toEpochMilli(), zone.id),
            Entry(Start(10000), second.toEpochMilli(), zone.id),
        )), second)
        journal.post(home(today).command(add = listOf(
            Entry(Claim("2027-01-01", bank.id, 10000), today.toEpochMilli(), zone.id),
            Entry(Start(5000), today.toEpochMilli(), zone.id),
        )), today)
        val claim = journal.active().map { it.entry }.single { (it.action as? Claim)?.fromDay == "2027-01-01" }
        val revised = Entry(old.action, second.plusSeconds(60).toEpochMilli(), zone.id, id = old.id)
        val change = home(today).command(replace = listOf(revised), reason = "Change purchase time")
        val origin = requireNotNull(home(today).closedChange(change, old))
        assertEquals("2026-12-31", origin.day)
        assertEquals(4000, origin.allocate)
        val allocated = origin.distribute(mapOf(bank.id to 4000L), today, zone)
        val destination = requireNotNull(origin.nextDay).copy(command = allocated)
        assertEquals("2027-01-01", destination.day)
        assertEquals(4000, destination.needed)
        val usingBank = destination.correctSource(bank.id)
        assertEquals(allocated.add, usingBank.add)
        assertEquals(mapOf(bank.id to 4000L), (usingBank.replace.single().action as Purchase).sources)
        val final = destination.reviseClaims(listOf(claim), mapOf(claim.id to 4000L))
        val before = journal.cursor
        assertThrows(IllegalArgumentException::class.java) { journal.post(allocated, today) }
        assertEquals(before, journal.cursor)
        assertTrue(journal.post(final, today))
        assertFalse(journal.post(final, today))
        assertEquals(before.position.holdings, journal.cursor.position.holdings)
        assertEquals(5000, journal.cursor.position.available)
        assertEquals(31000, journal.cursor.position.balance(bank.id))
        assertEquals(1, journal.active().count { it.entry.action is Purchase })
        assertEquals(0L, journal.cursor.position.pending.values.total())
    }
}
