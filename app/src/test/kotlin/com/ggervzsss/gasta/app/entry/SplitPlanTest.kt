package com.ggervzsss.gasta.app.entry

import com.ggervzsss.gasta.ledger.*
import kotlinx.serialization.json.Json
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

    @Test fun fullTreatTracksTheCalculatorAndSplitsOnlyTheUncoveredPart() {
        val gift = Part(Role.TreatReceived, "Pat")
        val plan = Plan(null, people = listOf(gift), fullAmount = true)
        assertTrue(plan.recipients.isEmpty())
        assertEquals(0L, plan.purchase(5500, null).personal)
        assertEquals(6000L, plan.purchase(6000, null).treatsReceived.single().cents)
        val split = plan.forSplit(5500, false).copy(primary = CASH)
        val buy = split.purchase(6000, null)
        assertEquals(gift.id, buy.treatsReceived.single().id)
        assertEquals(500L, buy.personal)
        assertEquals(mapOf(CASH to 500L), buy.sources)
        assertTrue(buy.borrowed.isEmpty())
        assertTrue(buy.contributions.isEmpty())
        assertThrows(IllegalArgumentException::class.java) { split.purchase(5400, null) }
    }

    @Test fun oldLoansAndReceivedTreatsKeepTheirRolesWhenDraftsReopen() {
        val old = """{"primary":null,"people":[{"role":"Borrow","name":"Jo","id":"loan"}],"borrowAll":true}"""
        val loan = Json.decodeFromString<Plan>(old)
        assertEquals(5000L, loan.purchase(5000, null).borrowed.single().cents)
        val gift = loan.copy(people = listOf(Part(Role.TreatReceived, "Sam")))
        val restored = Json.decodeFromString<Plan>(Json.encodeToString(gift))
        assertEquals(gift, restored)
        assertEquals(0L, restored.purchase(5000, null).personal)
    }

    @Test fun borrowingTheWholeAmountTracksTheCalculatorAndRetainsLoanId() {
        val loan = Part(Role.Borrow, "Sam")
        val plan = Plan(null, people = listOf(loan), fullAmount = true)
        val purchase = plan.purchase(5500L, null)
        assertTrue(purchase.sources.isEmpty())
        assertEquals(5500L, purchase.borrowed.single().cents)
        assertEquals(loan.id, plan.forSplit(5500, false).purchase(5500, null).borrowed.single().id)
    }
}
