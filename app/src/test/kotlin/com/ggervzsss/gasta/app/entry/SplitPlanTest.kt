package com.ggervzsss.gasta.app.entry

import com.ggervzsss.gasta.ledger.*
import org.junit.Assert.*
import org.junit.Test

class SplitPlanTest {
    private val draft = ManualDraft("2027-01-01")
    private val direct = Part(Role.Contribution, "Sam", "30")
    private val bank = Plan(people = listOf(direct)).setBalance("bank", 2000L, false)

    @Test fun enteredTotalFlowsToRemainderWithoutCountingRecipientsTwice() {
        val result = draft.copy(expression = "50+50").withPayment(bank)
        assertEquals("50+50", result.expression)
        assertEquals(mapOf("bank" to 2000L, CASH to 5000L), result.plan.purchase(10000, null).sources)
        val fixed = bank.setBalance(CASH, 5000L, false)
        assertNull(fixed.primary)
        assertThrows(IllegalArgumentException::class.java) { fixed.purchase(11000, null) }
        assertEquals(7000L, fixed.removeSource("bank", null).setBalance(CASH, 0, true)
            .purchase(10000, null).sources[CASH])
    }

    @Test fun buildTotalFromSourcesBeforeEnteringAnAmount() {
        val plan = bank.forSplit(0, true)
        val result = draft.withPayment(plan)
        assertEquals("50", result.expression)
        assertEquals(2000L, result.plan.purchase(5000, null).personal)
        assertEquals("8+", draft.copy(expression = "8+").withPayment(plan).expression)
        assertNull(plan.setBalance("large", Long.MAX_VALUE, false).fixedTotal())
    }

    @Test fun borrowingTheWholeAmountTracksTheCalculatorAndRetainsLoanId() {
        val loan = Part(Role.Borrow, "Sam")
        val plan = Plan(null, people = listOf(loan), borrowAll = true)
        val purchase = plan.purchase(5500L, null)
        assertTrue(purchase.sources.isEmpty())
        assertEquals(5500L, purchase.borrowed.single().cents)
        assertEquals(loan.id, plan.forSplit(5500, false).purchase(5500, null).borrowed.single().id)
    }
}
