package com.ggervzsss.gasta.app.reminders

import com.ggervzsss.gasta.ledger.*
import org.junit.Assert.*
import org.junit.Test

class AlertRouteTest {
    private val due = "2027-01-01"
    private val bill = Bill("winter", "Internet", due, 10000, true, null, "", false, 1)

    @Test fun resolveTheOriginalBillingCycleEvenWhenANewerOneExists() {
        val target = AlertRoute("Bills", "bill-${bill.cycle}", "before")
        fun state(current: Bill) = Position(bills = mapOf(current.id to current))
        assertEquals(AlertResult.Bill(bill.cycle), target.resolve(state(bill), "before"))
        assertEquals(AlertResult.Missing, target.resolve(state(bill), "restored"))
        assertEquals(AlertResult.Missing, target.resolve(Position(), "before"))
        assertEquals(AlertResult.Missing, target.resolve(state(bill.copy(archived = true)), "before"))
        val paid = PaidCycle(bill.cycle, due, due, "receipt", bill.name, 10000)
        assertEquals(AlertResult.Paid("receipt"),
            target.resolve(state(bill.copy(due = "2027-02-01", paid = listOf(paid))), "before"))
    }

    @Test fun aChangedScheduleCannotSendTheUserToAnUnrelatedPayment() {
        val target = AlertRoute("Loans", "loan-sam-1-$due", "test")
        val original = Debt("sam-1", "Sam", 30000, Direction.IOwe, plan = Installments(due, 3, 30000))
        fun result(debt: Debt) = target.resolve(Position(debts = mapOf("sam-1" to debt)), "test")
        assertEquals(AlertResult.Loan("sam-1", false), result(original))
        assertEquals(AlertResult.Loan("sam-1", true), result(original.copy(due = 20000)))
        assertEquals(AlertResult.Missing, result(original.copy(plan = Installments("2027-01-08", 3, 30000))))
        assertEquals(AlertResult.Overview, AlertRoute("Reports").resolve(Position(), "test"))
    }
}
