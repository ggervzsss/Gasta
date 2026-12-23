package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class CorrectionBoundaryTest {
    private val zone = ZoneId.of("Asia/Manila")
    private val now = Instant.parse("2027-12-31T20:00:00Z")
    private val prior = now.minusMillis(1)
    private val journal = Journal(newId())
    private fun at(time: Instant) = Dashboard(
        journal.cursor, budgetDay(time).toString(), emptyList(),
    )
    private fun item(a: Action, time: Instant = now) = Entry(a,time.toEpochMilli(),zone.id)

    @Test fun v07PurchaseTimeCorrectionCrossesYearAndReassignsTheFreedCash() {
        val first = item(Start(12000),prior)
        val old = item(Purchase(5000),prior)
        journal.post(at(prior).command(add = listOf(first,old)),prior)
        journal.post(at(now).setup(now,zone,10000),now)
        assertEquals(17000,at(now).position.cash)
        val opening = journal.active().single { it.entry.action is Start && it.entry.day == at(now).today }
        val replacement = Entry(old.action,now.toEpochMilli(),"Asia/Tokyo",old.id)
        val cmd = at(now).command(replace = listOf(replacement), reason = "Correct the time")
        val change = requireNotNull(at(now).closedChange(cmd,old))
        assertEquals(5000,change.allocate)
        assertThrows(IllegalArgumentException::class.java) { journal.post(cmd,now) }
        val accepted = change.distribute(mapOf(CASH to 5000L),now,zone)
        assertTrue(journal.post(accepted,now))
        assertFalse(journal.post(accepted,now))
        assertEquals(17000,at(now).position.cash)
        assertTrue(at(now).position.pending.isEmpty())
        assertEquals("2028-01-01T05:00",journal.find(old.id)!!.entry.localTime)
        assertEquals(opening,journal.find(opening.entry.id))
        assertTrue(journal.find(old.id)!!.sequence > opening.sequence)
        val rebuilt = Journal(journal.cursor.generation)
        journal.history().forEach { rebuilt.post(it.command,Instant.ofEpochMilli(it.committedAt)) }
        assertEquals(journal.active(),rebuilt.active())
        assertEquals(journal.cursor,rebuilt.cursor)
        val jan = LocalDate.of(2028,1,1)
        assertEquals(5000,journal.active().report(jan,jan).spending)
        assertEquals(0,journal.active().report(jan.minusDays(1),jan.minusDays(1)).spending)
        assertEquals(old,journal.history().first().command.add.last())
    }

    @Test fun v05ReversingAfterExplicitReleaseKeepsMoneyAvailable() {
        val reserve = item(Hold("Lunch",10000))
        val buy = item(Purchase(4500,reserve = reserve.id,reservedCents = 4500))
        journal.post(at(now).command(add = listOf(item(Start(12000)),reserve,buy,item(Release(reserve.id)))),now)
        journal.post(at(now).command(remove = listOf(buy.id),reason = "Duplicate purchase"),now)
        assertEquals(12000,at(now).position.available)
        assertTrue(at(now).position.reserves.getValue(reserve.id).released)
    }

    @Test fun v05LegacyAmountReleaseCannotReopenSilently() {
        val reserve = item(Hold("Lunch",10000))
        val buy = item(Purchase(4500,reserve = reserve.id,reservedCents = 4500))
        val release = item(Release(reserve.id,5500))
        journal.post(at(now).command(add = listOf(item(Start(12000)),reserve,buy,release)),now)
        val original = journal.cursor
        assertThrows(IllegalArgumentException::class.java) {
            journal.post(at(now).command(remove = listOf(buy.id), reason = "Duplicate purchase"),now)
        }
        assertEquals(original,journal.cursor)
        journal.post(at(now).command(remove = listOf(buy.id,release.id),reason = "Undo both"),now)
        assertEquals(10000,at(now).position.reserved)
        assertEquals(2000,at(now).position.available)
    }

    @Test fun v04SaveFirstCanLeaveTheRestPendingUntilSetup() {
        val wallet = item(OpenAccount("Savings",0),prior)
        journal.post(at(prior).command(add = listOf(wallet,item(Start(10000),prior))),prior)
        val priorHome = at(now)
        val save = priorHome.command(add = listOf(item(Claim(at(prior).today, wallet.id, 6000))))
        journal.post(save,now)
        assertFalse(at(now).active)
        assertEquals(4000,at(now).position.pending.values.total())
        assertEquals(6000,at(now).position.balance(wallet.id))
        assertFalse(journal.post(save,now))
        assertThrows(IllegalArgumentException::class.java) {
            journal.post(priorHome.setup(now,zone,50000),now)
        }
        assertThrows(IllegalArgumentException::class.java) {
            journal.post(at(now).command(add = listOf(item(Claim(at(prior).today, wallet.id, 4001)))), now)
        }
        journal.post(at(now).setup(now,zone,50000),now)
        assertEquals(54000,at(now).position.available)
        assertTrue(at(now).position.pending.isEmpty())
        assertEquals(0,journal.active().map { it.effect.spending }.total())
    }
}
