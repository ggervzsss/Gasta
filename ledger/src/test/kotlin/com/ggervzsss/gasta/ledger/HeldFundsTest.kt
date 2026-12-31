package com.ggervzsss.gasta.ledger

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class HeldFundsTest {
    private val book = Journal("held")
    private var time = Instant.parse("2026-12-01T15:59:00Z")
    private val day get() = budgetDay(time)
    private val p get() = book.cursor.position
    private val report get() = book.active().report(day, day)
    private fun command() = Command("held", book.cursor.revision, day.toString(), reason = "Test")
    private fun post(a: Action): String {
        val row = Entry(a, time.toEpochMilli(), "UTC")
        val cmd = command().copy(add = listOf(row))
        assertTrue(book.post(cmd, time))
        assertFalse(book.post(cmd, time))
        return row.id
    }
    private val bank = post(OpenAccount("Bank", 500000))
    private val deposit = FundEntry(bank, FundKind.Deposit, 1000000, owner = "Parents", purpose = "Bills")
    private val id = post(deposit)
    private fun spend(n: Long) = Purchase(n, emptyMap(), held = HeldShare(id, bank, n))

    @Test fun householdMoneyIsProtectedAcrossAllDebitsAndReplays() {
        assertEquals(1500000, p.balance(bank))
        assertEquals(500000, p.personalHoldings)
        val wallet = post(OpenAccount("Wallet", 0))
        for (a in listOf(External(bank, 500001, FlowKind.Withdrawal), Start(sources = mapOf(bank to 500001L)),
            Purchase(500001, mapOf(bank to 500001L)), Move(mapOf(bank to 500001L), wallet),
            Loan("A", 500001, Direction.OwedToMe, bank), UpdateAccount(bank, "Bank", true),
            spend(1000001), FundEntry(bank, FundKind.Mark, 500001, id))) {
            assertThrows(IllegalArgumentException::class.java) { post(a) }
        }
        val row = post(spend(800000))
        assertNull(ExpenseExample.from(book.find(row)!!))
        assertEquals(Totals(), report.totals)
        assertEquals(0L, report.sources[bank]!!.movements.toLong())
        assertEquals(700000, p.balance(bank))
        assertEquals(200000, p.held(bank))
        val saved = book.cursor
        assertThrows(IllegalArgumentException::class.java) {
            book.post(command().copy(replace = listOf(book.find(id)!!.entry.copy(action = deposit.copy(cents = 1)))), time)
        }
        assertEquals(saved, book.cursor)
        post(FundEntry(bank, FundKind.Keep, 50000, id))
        post(FundEntry(bank, FundKind.Return, 150000, id))
        assertEquals(550000, p.balance(bank))
        assertEquals(550000, p.personalHoldings)
        assertEquals(50000, report.income)
        assertEquals(50000, report.inflow)
        assertEquals(0, report.outflow)
        post(FundEntry(bank, FundKind.Complete, 0, id))
        assertThrows(IllegalArgumentException::class.java) { post(FundEntry(bank, FundKind.Deposit, 1, id)) }
        post(FundEntry(bank, FundKind.Reopen, 0, id))
        post(FundEntry(bank, FundKind.Deposit, 1, id))
        assertEquals(1, p.held(bank))
    }

    @Test fun splitBillDebitsOnceAndOnlyReportsPersonalShare() {
        val bill = post(ChangeBill("Electricity", day.toString(), 500000, true))
        val buy = spend(400000).copy(cents = 500000, sources = mapOf(bank to 100000), billCycle = p.bills.getValue(bill).cycle)
        val receipt = post(buy)
        assertEquals(1000000, p.balance(bank))
        assertEquals(400000, p.spendable(bank))
        assertEquals(100000, report.spending)
        assertEquals(100000, report.outflow)
        assertEquals(100000, report.sources.getValue(bank).purchasePayments)
        assertEquals(-500000L, book.find(receipt)!!.effect.changes[bank])
        val refund = Refund(receipt, bank, 300000, 0, held = HeldShare(id, bank, 300000))
        val refundId = post(refund)
        assertThrows(IllegalArgumentException::class.java) { post(refund) }
        assertEquals(900000, p.held(bank))
        assertEquals(0, report.refund)
        assertEquals(0, report.inflow)
        assertThrows(IllegalArgumentException::class.java) { book.post(command().copy(remove = listOf(receipt)), time) }
        assertTrue(book.post(command().copy(remove = listOf(receipt, refundId)), time))
        assertTrue(p.bills.getValue(bill).paid.isEmpty())
        assertEquals(1000000, p.held(bank))
        assertEquals(Totals(), report.totals)
    }

    @Test fun transfersAndMarkingNeverCreatePersonalCashFlow() {
        val wallet = post(OpenAccount("Other", 100))
        val other = post(FundEntry(wallet, FundKind.Mark, 100, owner = "Sam"))
        post(FundEntry(bank, FundKind.Transfer, 800000, id, destination = wallet))
        assertEquals(800100, p.held(wallet))
        assertEquals(0, p.spendable(wallet))
        assertThrows(IllegalArgumentException::class.java) { post(FundEntry(wallet, FundKind.Return, 101, other)) }
        assertEquals(500000, p.personalHoldings)
        assertEquals(Totals(), report.totals)
    }

    @Test fun interestUsesPhysicalClosingBalanceAndOnlyCreditsMyPortionToIncome() {
        post(SetInterest(bank, RateTiers(365, 2000000, 365, 0), true))
        time = time.plusSeconds(120)
        post(FundEntry(bank, FundKind.Return, 1, id))
        assertEquals(150, p.accounts.getValue(bank).interest!!.estimate)
        val credit = InterestCredit(bank, "2026-12-01", 150, HeldShare(id, bank, 100))
        post(credit)
        assertEquals(1500149, p.balance(bank))
        assertEquals(500050, p.personalHoldings)
        assertEquals(50, report.income)
        assertEquals(50, report.inflow)
        assertThrows(IllegalArgumentException::class.java) { post(credit) }
    }
}
