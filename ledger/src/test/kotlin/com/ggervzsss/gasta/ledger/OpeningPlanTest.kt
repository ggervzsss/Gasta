package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class OpeningPlanTest {
    private val zone = ZoneId.of("Asia/Manila")
    private val now = Instant.parse("2027-01-01T02:00:00Z")
    private val day = budgetDay(now).toString()

    @Test fun carryAtNewYearWithoutChangingTheBank() {
        val journal = Journal(newId())
        val then = now.minusSeconds(86400)
        val bank = Entry(OpenAccount("Savings", 45_000), then.toEpochMilli(), zone.id)
        val start = Entry(Start(16_500), then.toEpochMilli(), zone.id)
        val yesterday = Dashboard(journal.cursor, budgetDay(then).toString(), emptyList())
        journal.post(yesterday.command(add = listOf(bank, start)), then)
        val home = Dashboard(journal.cursor, day, emptyList())
        val plan = home.openingPlan(50_000)
        assertEquals(66_500L, plan.available)
        assertEquals(16_500L, plan.carried)
        val cmd = plan.command(home, now, zone)
        assertTrue(journal.post(cmd, now))
        assertFalse(journal.post(cmd, now))
        assertEquals(plan.available, journal.cursor.position.available)
        assertEquals(45_000L, journal.cursor.position.balance(bank.id))
        assertEquals(home.position.holdings + 50_000, journal.cursor.position.holdings)
        assertTrue(journal.cursor.position.pending.isEmpty())
    }

    @Test fun zeroStartStaleDayOverflowAndNegativeAmount() {
        val position = Position(accounts = mapOf("a" to Account("A", AccountType.Bank, 10)))
        val home = Dashboard(Cursor(newId(), position = position), day, emptyList())
        val zero = home.openingPlan(0)
        assertEquals(Start(), zero.command(home, now, zone).add.single().action)
        assertThrows(IllegalArgumentException::class.java) { zero.command(home, now.plusSeconds(86400), zone) }
        assertThrows(IllegalArgumentException::class.java) { home.openingPlan(-1) }
        assertThrows(ArithmeticException::class.java) { home.openingPlan(Long.MAX_VALUE) }
    }
}
