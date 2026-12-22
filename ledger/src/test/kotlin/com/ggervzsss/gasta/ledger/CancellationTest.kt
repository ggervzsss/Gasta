package com.ggervzsss.gasta.ledger

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class CancellationTest {
    private val now = Instant.parse("2027-01-01T10:00:00Z")
    private val j = Journal(newId())
    private fun home() = Dashboard(j.cursor, budgetDay(now).toString(), emptyList())
    private fun post(action: Action): String {
        val e = Entry(action, now.toEpochMilli(), "Asia/Manila")
        j.post(home().command(add = listOf(e)), now)
        return e.id
    }

    @Test fun preserveTheExactBlockingReceiptEvenWhenTheAccountRecoversLater() {
        val bank = post(OpenAccount("Wallet", 2000))
        post(Start(10000))
        post(Move(mapOf(CASH to 10000L), bank))
        post(Move(mapOf(bank to 1500L), CASH))
        val withdrawal = post(External(bank, 9000, FlowKind.Withdrawal))
        post(External(bank, 9000, FlowKind.Deposit))
        val before = j.cursor
        val review = home().cancellation(j.active())
        assertEquals(3, review.independent.size)
        val error = assertThrows(AccountShortfall::class.java) { j.post(requireNotNull(review.command), now) }
        assertEquals(withdrawal, error.receiptId)
        assertEquals(7000L, error.shortfall)
        assertEquals(before, j.cursor)
    }

    @Test fun inspectRepaymentsAndRefundsInsteadOfCancellingThemImplicitly() {
        post(Start(10000))
        val borrowed = PersonAmount("Sam", 2000)
        val source = post(Purchase(8000, mapOf(CASH to 6000), borrowed = listOf(borrowed)))
        val paid = post(Repay(borrowed.id, 1000, account = CASH))
        val refund = post(Refund(source, CASH, 500, 500))
        val review = home().cancellation(j.active())
        assertEquals(setOf(paid, refund), review.blockers.map { it.entry.id }.toSet())
        assertNull(review.command)
    }

    @Test fun cancelOnlyCashActivityAndKeepUnrelatedAccountPurchases() {
        val bank = post(OpenAccount("Wallet", 50000))
        val start = post(Start(1000, mapOf(bank to 15000L)))
        val purchase = post(Purchase(5000, mapOf(CASH to 2000, bank to 3000)))
        val unrelated = post(Purchase(1000, mapOf(bank to 1000)))
        val review = home().cancellation(j.active())
        assertEquals(setOf(start, purchase), review.affected.map { it.entry.id }.toSet())
        assertEquals(setOf(bank, unrelated), review.independent.map { it.entry.id }.toSet())
        val request = requireNotNull(review.command)
        assertTrue(j.post(request, now))
        assertFalse(j.post(request, now))
        assertEquals(49000L, home().position.balance(bank))
        assertFalse(home().active)
    }
}
