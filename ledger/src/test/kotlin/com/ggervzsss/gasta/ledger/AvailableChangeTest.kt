package com.ggervzsss.gasta.ledger

import org.junit.Assert.*
import org.junit.Test

class AvailableChangeTest {
    @Test fun receiptReplaysOnlyTheAffectedDayIncludingHoldsAndUnspecifiedReleases() {
        fun row(action: Action, seq: Long, cash: Long? = null) = Posted(
            Entry(action, 1800000000000, "Asia/Manila"), seq,
            Effect(changes = cash?.let { mapOf(CASH to it) }.orEmpty()),
        )
        val start = row(Start(10000), 1, 10000)
        val hold = row(Hold("Coffee", 4000), 2)
        val refill = row(Refill(hold.entry.id, 1000), 3)
        val spend = row(Purchase(2000, reserve = hold.entry.id, reservedCents = 2000), 4, -2000)
        val release = row(Release(hold.entry.id), 5)
        val fare = row(Purchase(500), 6, -500)
        val rows = listOf(fare, release, spend, refill, hold, start)
        val change = requireNotNull(spend.availableChange(rows))
        assertEquals(AvailableChange(5000, 5000, 5000), change)
        val original = spend.entry.action as Purchase
        val revised = original.reviseReserve(Purchase(6500), change.reservedBefore)
        assertEquals(5000L, revised.reservedCents)
        assertEquals(1500L, revised.reserveSupplement)
        assertTrue(revised.supplementConfirmed)
        val card = original.reviseReserve(Purchase(1000, mapOf("bank" to 1000L)), change.reservedBefore)
        assertNull(card.reserve)
        assertEquals(0L, card.reservedCents)
        assertEquals(AvailableChange(5000, 8000), release.availableChange(rows))
        assertEquals(AvailableChange(8000, 7500), fare.availableChange(rows))
    }
}
