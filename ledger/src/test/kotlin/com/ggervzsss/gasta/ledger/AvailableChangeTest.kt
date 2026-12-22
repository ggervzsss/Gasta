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
        assertEquals(AvailableChange(5000, 5000), spend.availableChange(rows))
        assertEquals(AvailableChange(5000, 8000), release.availableChange(rows))
        assertEquals(AvailableChange(8000, 7500), fare.availableChange(rows))
    }
}
