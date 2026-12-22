package com.ggervzsss.gasta.ledger

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class LoanHistoryTest {
    private val journal = Journal(newId())
    private val now = Instant.parse("2027-04-01T12:00:00Z")
    private fun home() = Dashboard(journal.cursor, "2027-04-01", emptyList())
    private fun post(a: Action, day: String = "2027-01-01"): String {
        val entry = Entry(a, Instant.parse(day + "T06:00:00Z").toEpochMilli(), "Asia/Manila")
        journal.post(home().command(add = listOf(entry)), now)
        return entry.id
    }
    private fun schedule(id: String) = home().position.loanHistory(journal.active().reversed()).getValue(id).schedule

    @Test fun partialAndEarlyPaymentsShareTheSameReceiptsAcrossMonths() {
        val id = post(Loan("Jo", 30001, Direction.IOwe))
        post(LoanDates(id, Installments("2027-01-31", 3, 30001)))
        val first = post(Repay(id, 2500, 100), "2027-01-03")
        val second = post(Repay(id, 8501), "2027-02-07")
        val schedule = schedule(id)
        assertEquals(listOf(0L, 9000L, 10000L), schedule.map { it.due.remaining })
        val jan = schedule.first()
        assertEquals(listOf(first, second), jan.allocations.map { it.receipt })
        assertEquals(listOf(2500L, 7501L), jan.allocations.map { it.amount })
        assertTrue(jan.allocations.first().date < jan.due.date)
        assertTrue(jan.allocations.last().date > jan.due.date)
        assertEquals(second, schedule[1].allocations.single().receipt)
        journal.post(home().command(remove = listOf(second), reason = "Undo"), now)
        assertEquals(7501L, schedule(id).first().due.remaining)
        assertTrue(schedule(id)[1].allocations.isEmpty())
    }

    @Test fun keepOldPaymentsOutOfAReplacementScheduleAndSplitOneReceiptAcrossLoans() {
        val one = post(Loan("Jo", 6000, Direction.IOwe))
        val two = post(Loan("Jo", 4000, Direction.IOwe))
        post(Repay(one, 1000))
        post(LoanDates(one, Installments("2027-02-15", 1, 5000)))
        post(LoanDates(two, Installments("2027-02-15", 1, 4000)))
        post(BundleLoans(listOf(one, two)))
        val combined = post(Repay(one, 7000, components = home().position.loanComponents(one).principalParts(7000)))
        post(BundleLoans(listOf(one, two), separate = true))
        assertEquals(5000L, schedule(one).single().allocations.single().amount)
        assertEquals(2000L, schedule(two).single().due.remaining)
        for (id in listOf(one, two)) assertEquals(combined, schedule(id).single().allocations.single().receipt)
    }
}
