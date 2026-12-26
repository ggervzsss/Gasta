package com.ggervzsss.gasta.app.entry

import com.ggervzsss.gasta.ledger.*
import org.junit.Assert.*
import org.junit.Test

class RecipientSharesTest {
    private val shares = listOf(Part(Role.Treat, "Sam", "35"), Part(Role.Advance, "Jo"), Part(Role.Treat, "Rei"))

    @Test fun customShareStaysFixedAndSpareCentavosFollowDisplayOrder() {
        val fixed = listOf(shares.first().id)
        val divided = shares.divide(10001, fixed)!!
        assertEquals(listOf("35", "32.51", "32.50"), divided.map { it.amount })
        assertEquals(shares.map { it.id }, divided.map { it.id })
        assertNull(shares.divide(3501, fixed))
        assertEquals(10001L, divided.allocated())
        val receipt = Plan().withRecipients(divided).purchase(10001L, "food")
        assertEquals(6750L, receipt.personal)
        assertEquals(3251L, receipt.advanced.single().cents)
        assertEquals(2, receipt.treated.size)
    }

    @Test fun changeFundingWithoutDroppingRecipientsOrOverAllocating() {
        val draft = Plan().withRecipients(shares.divide(12000)!!)
        val plan = draft.copy(people = draft.people + Part(Role.Contribution, "Lee", "50"))
        assertThrows(IllegalArgumentException::class.java) { plan.purchase(12000, null) }
        val updated = plan.purchase(17000, null)
        assertEquals(8000L, updated.personal)
        assertEquals(12000L, updated.sources[CASH])
        assertEquals("Mixed · ₱120.00", plan.recipientDetail)
        assertEquals(1, plan.paymentOnly.people.size)
    }
}
