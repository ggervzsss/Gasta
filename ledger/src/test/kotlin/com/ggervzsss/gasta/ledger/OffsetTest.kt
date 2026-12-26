package com.ggervzsss.gasta.ledger

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class OffsetTest {
    private val now = Instant.parse("2027-01-02T06:00:00Z")
    private val j = Journal("offset")
    private val home get() = Dashboard(j.cursor, "2027-01-02", emptyList())
    private fun post(vararg actions: Action): List<String> {
        val rows = actions.map { Entry(it, now.toEpochMilli(), "Asia/Manila") }
        j.post(home.command(add = rows), now)
        return rows.map { it.id }
    }

    @Test fun twoAdvancesOneReceiptNoWithdrawalAndUndo() {
        val (meal, a, b) = post(
            Loan("Mika", 17650, Direction.IOwe, terms = LoanTerms(LoanType.Purchase, category = "food")),
            Loan("mika", 5880, Direction.OwedToMe), Loan(" Mika ", 1350, Direction.OwedToMe))
        val before = home.position
        val id = post(offsetPayment(mapOf(meal to 7230L), mapOf(a to 5880L, b to 1350L))).single()
        val row = j.find(id)!!
        assertEquals(10420L, home.position.debts.getValue(meal).due)
        assertEquals(7230L, row.effect.spending)
        assertEquals(7230L, row.effect.principalReceived)
        assertEquals(7230L, row.effect.principalPaid)
        assertTrue(row.effect.changes.isEmpty())
        home.position.loanHistory(j.active()).values.forEach { assertEquals(row, it.activity.single()) }
        j.post(home.command(remove = listOf(id), reason = "Undo offset"), now)
        assertEquals(before, home.position)
    }

    @Test fun expenseAndPartialOffsetAreAtomicAndRejectWrongPerson() {
        val (wallet, loan) = post(OpenAccount("Wallet", 20000), Loan("Jo", 4000, Direction.IOwe))
        val part = PersonAmount("Jo", 5880)
        val expense = Purchase(11760, mapOf(wallet to 11760L), advanced = listOf(part))
        val offset = offsetPayment(mapOf(loan to 4000L), mapOf(part.id to 4000L))
        val before = j.cursor
        assertThrows(IllegalArgumentException::class.java) {
            post(expense.copy(advanced = listOf(part.copy(person = "Pat"))), offset)
        }
        assertThrows(IllegalArgumentException::class.java) { post(expense, offset.copy(account = wallet)) }
        assertEquals(before, j.cursor)
        post(expense, offset)
        assertEquals(8240L, home.position.holdings)
        assertEquals(1880L, home.position.debts.getValue(part.id).due)
        assertEquals(5880L, j.active().sumOf { it.effect.spending })
    }
}
