package com.ggervzsss.gasta.ledger

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class HistoricalMoneyTest {
    private val now = Instant.parse("2027-01-01T12:00:00Z")
    private val yesterday = now.minusSeconds(86400L)
    private val journal = Journal(newId())
    private fun row(action: Action, at: Instant = yesterday) = Entry(action, at.toEpochMilli(), "Asia/Manila")
    private fun home() = Dashboard(journal.cursor, budgetDay(now).toString(), emptyList())
    private val opening = row(Start(10000))
    private val bank = row(OpenAccount("Savings", 0))
    private val purchase = row(Purchase(2000))
    private val carry = row(Claim(opening.day, bank.id, 8000), now)

    init {
        journal.post(home().command(add = listOf(bank, opening, purchase, row(Start(5000), now), carry)), now)
    }

    @Test fun lateTransferAndEarlierAllocationAreChangedTogether() {
        val move = row(Move(mapOf(CASH to 3000L), bank.id))
        val command = home().command(add = listOf(move))
        val change = requireNotNull(home().closedChange(command, null))
        assertEquals(3000L, change.needed)
        val corrected = change.reviseClaims(listOf(carry), mapOf(carry.id to 3000L))
        journal.post(corrected, now)
        assertEquals(8000L, home().position.balance(bank.id))
        val summary = historyMoney(opening.day, journal.active())
        assertEquals(-3000L, summary.moved)
        assertEquals(5000L, summary.cash.closingCash)
        assertEquals(2000L, summary.spent)
    }

    @Test fun refundTodayIsIndependentOfTheOriginalBudgetDay() {
        val refund = row(Refund(purchase.id, CASH, 1000L, 1000L), now)
        val command = home().command(add = listOf(refund))
        assertNull(home().closedChange(command, purchase))
        journal.post(command, now)
        assertEquals(6000L, home().position.available)
        assertEquals(-1000L, historyMoney(refund.day, journal.active()).spent)
        assertEquals(1000L, historyMoney(refund.day, journal.active()).refunded)
        assertEquals(2000L, historyMoney(opening.day, journal.active()).spent)
    }

    @Test fun allocateEveryAdditionalCentFromAnOpeningCorrectionOrIncrease() {
        val revised = opening.copy(action = Start(11000))
        val change = requireNotNull(home().closedChange(home().command(replace = listOf(revised)), opening))
        assertEquals(1000L, change.allocate)
        journal.post(change.distribute(mapOf(CASH to 1000L), now, java.time.ZoneId.of("Asia/Manila")), now)
        val addition = row(External(CASH, 500, FlowKind.Increase))
        val extra = requireNotNull(home().closedChange(home().command(add = listOf(addition)), null))
        assertEquals(500L, extra.allocate)
        journal.post(extra.distribute(mapOf(bank.id to 500L), now, java.time.ZoneId.of("Asia/Manila")), now)
        assertEquals(6000L, home().position.available)
        assertEquals(8500L, home().position.balance(bank.id))
        assertEquals(500L, historyMoney(opening.day, journal.active()).adjustments)
    }
}
