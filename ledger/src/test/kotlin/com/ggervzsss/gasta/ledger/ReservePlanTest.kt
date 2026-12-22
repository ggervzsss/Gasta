package com.ggervzsss.gasta.ledger

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class ReservePlanTest {
    private val now = Instant.parse("2027-01-01T10:00:00Z")
    private val day = budgetDay(now).toString()
    private val j = Journal(newId())
    private val fare = Preset("fare", "Transport", 1500, "transport")
    private val pos get() = j.cursor.position
    private fun post(action: Action): Entry {
        val entry = Entry(action, now.toEpochMilli(), "Asia/Manila")
        j.post(Dashboard(j.cursor, day, emptyList()).command(add = listOf(entry)), now)
        return entry
    }

    @Test fun spendPartThenCoverShortfallOnlyAfterConsent() {
        post(Start(10000))
        val reserve = post(pos.planReserve(Hold("Lunch", 6000)).action)
        val partial = pos.reserveQuote(reserve.id, 2000)
        assertFalse(partial.confirm)
        assertEquals(4000L, partial.after)
        post(partial.purchase)
        assertEquals(partial.after, pos.available)
        val extra = pos.reserveQuote(reserve.id, 5000)
        assertEquals(4000L, extra.purchase.reservedCents)
        assertTrue(extra.confirm)
        assertThrows(IllegalArgumentException::class.java) { post(extra.purchase) }
        assertEquals(4000L, pos.available)
        post(extra.purchase.copy(supplementConfirmed = true))
        assertEquals(3000L, pos.available)
        assertEquals(0L, pos.reserved)
        assertEquals(extra.after, pos.cash)
        assertThrows(IllegalArgumentException::class.java) { pos.reserveQuote(reserve.id, 1) }
    }

    @Test fun repriceRemoveAndReuseNameWithoutReassigningTheReserve() {
        post(Start(10000))
        post(ChangeCatalog(Catalog(presets = listOf(fare))))
        val id = post(pos.planReserve(Hold("Transport", 3500, fare.id)).action).id
        assertEquals(2L, pos.setAsideItems().single().uses)
        assertEquals(500L, pos.setAsideItems().single().extra)
        post(ChangeCatalog(Catalog(presets = listOf(fare.copy(cents = 3000)))))
        assertEquals(1L, pos.setAsideItems().single().uses)
        assertEquals(pos.quote(fare.id, 3000, fare.category), pos.reserveQuote(id, 3000))
        post(ChangeCatalog(Catalog(presets = listOf(fare.copy(id = "new")))))
        assertNull(pos.setAsideItems().single().preset)
        assertNull(pos.quote("new", 100, null).purchase.reserve)
        val quote = pos.reserveQuote(id, 3500)
        assertNull(quote.purchase.category)
        post(quote.purchase)
        assertEquals(6500L, pos.available)
        assertEquals(0L, pos.reserved)
    }

    @Test fun topUpReleaseAndRejectOverAllocation() {
        post(Start(2000))
        val id = post(Hold("Water", 1000)).id
        assertThrows(IllegalArgumentException::class.java) { pos.planReserve(Refill(id, 1001)) }
        assertThrows(IllegalArgumentException::class.java) { pos.planReserve(Release(id, 1001)) }
        assertEquals(-1L, pos.reserveQuote(id, 2001).after)
        for (action in listOf(Refill(id, 800), Release(id, 175), Release(id))) {
            val plan = pos.planReserve(action)
            post(plan.action)
            assertEquals(plan.remaining, pos.reserved)
            assertEquals(plan.availableAfter, pos.available)
            assertEquals(2000L, pos.holdings)
        }
        assertTrue(pos.setAsideItems().isEmpty())
    }
}
