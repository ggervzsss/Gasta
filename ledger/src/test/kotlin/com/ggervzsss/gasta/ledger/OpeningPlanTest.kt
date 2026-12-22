package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class OpeningPlanTest {
    private val zone = ZoneId.of("Asia/Manila")
    private val now = Instant.parse("2027-01-01T02:00:00Z")
    private val day = budgetDay(now).toString()

    @Test fun splitAtNewYearThenUseTheSameBankForFunding() {
        val journal = Journal(newId())
        val then = now.minusSeconds(86400)
        val bank = Entry(OpenAccount("Savings", 45_000), then.toEpochMilli(), zone.id)
        val start = Entry(Start(16_500), then.toEpochMilli(), zone.id)
        val yesterday = Dashboard(journal.cursor, budgetDay(then).toString(), emptyList())
        journal.post(yesterday.command(add = listOf(bank, start)), then)
        val home = Dashboard(journal.cursor, day, emptyList())
        val plan = home.openingPlan(bank.id, 50_000, bank.id, 10_000)
        assertEquals(56_500L, plan.available)
        assertEquals(5_000L, plan.accountsAfter.getValue(bank.id))
        val cmd = plan.command(home, now, zone)
        assertTrue(journal.post(cmd, now))
        assertFalse(journal.post(cmd, now))
        assertEquals(plan.available, journal.cursor.position.available)
        assertEquals(5_000L, journal.cursor.position.balance(bank.id))
        assertEquals(home.position.holdings, journal.cursor.position.holdings)
        assertTrue(journal.cursor.position.pending.isEmpty())
    }

    @Test fun zeroStartStaleDayOverflowAndInvalidSources() {
        val position = Position(accounts = mapOf("a" to Account("A", AccountType.Bank, 10)))
        val home = Dashboard(Cursor(newId(), position = position), day, emptyList())
        val zero = home.openingPlan(null, 0, null, 0)
        assertEquals(Start(), zero.command(home, now, zone).add.single().action)
        assertThrows(IllegalArgumentException::class.java) { zero.command(home, now.plusSeconds(86400), zone) }
        assertThrows(IllegalArgumentException::class.java) { home.openingPlan("a", 11, null, 0) }
        assertThrows(IllegalArgumentException::class.java) { home.openingPlan("removed", 1, null, 0) }
        assertThrows(ArithmeticException::class.java) { home.openingPlan(null, Long.MAX_VALUE, null, 0) }
    }
}
