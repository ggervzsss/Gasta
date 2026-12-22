package com.ggervzsss.gasta.ledger

import org.junit.Assert.*
import org.junit.Test

class RefundPlanTest {
    private val first = PersonAmount("Sam", 2500)
    private val second = PersonAmount("Sam", 1500)
    private val purchase = Purchase(10000, mapOf(CASH to 8500), advanced = listOf(first), contributions = listOf(second))
    private val position = Position(debts = mapOf(first.id to Debt("receipt", first.person, first.cents, Direction.OwedToMe, 500)))

    @Test fun splitAgainstRemainingAmountsEvenWhenNamesMatch() {
        val previous = Refund("receipt", CASH, 6000L, 6000L)
        val plan = position.refundPlan("receipt", purchase, listOf(previous))
        assertEquals(0, plan.mine)
        val amounts = plan.split(2000)
        assertEquals(mapOf(first.id to 1250L, second.id to 750L), amounts)
        val action = plan.action(CASH, 2000, amounts)
        assertEquals(0, action.mine)
        assertEquals(750, plan.shares.first().owedBack(1250))
        assertEquals(750, plan.shares.last().owedBack(750))
        val next = position.refundPlan("receipt", purchase, listOf(previous, action))
        assertEquals(2000, next.remaining)
        assertEquals(amounts, next.split(2000))
    }

    @Test fun rejectExcessiveRefundsAndUnknownSharesBeforeSaving() {
        val plan = position.refundPlan("receipt", purchase, emptyList())
        assertThrows(IllegalArgumentException::class.java) { plan.assign(6001, emptyMap()) }
        assertThrows(IllegalArgumentException::class.java) { plan.assign(4000, mapOf(second.id to 1501)) }
        assertThrows(IllegalArgumentException::class.java) { plan.assign(4000, mapOf("unknown" to 1)) }
        assertThrows(IllegalArgumentException::class.java) { plan.assign(100, mapOf(first.id to 101)) }
        assertThrows(IllegalArgumentException::class.java) { plan.split(10001) }
        assertEquals(100, plan.assign(500, mapOf(first.id to 400)))
    }
}
