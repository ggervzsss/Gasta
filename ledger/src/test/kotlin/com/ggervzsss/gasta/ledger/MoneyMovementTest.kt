package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class MoneyMovementTest {
    private val zone = ZoneId.of("Asia/Manila")
    private val now = Instant.parse("2027-01-01T12:00:00Z")
    private val then = now.minusSeconds(86400)
    private val j = Journal(newId())
    private fun home(at: Instant = now) = Dashboard(j.cursor, budgetDay(at).toString(), emptyList())
    private fun post(action: Action, at: Instant = now): String {
        val e = Entry(action, at.toEpochMilli(), zone.id)
        j.post(home(at).command(add = listOf(e)), at)
        return e.id
    }

    @Test fun assignEntireLeftoverBeforeOpeningFromTwoAccounts() {
        val a = post(OpenAccount("A", 1000), then)
        val b = post(OpenAccount("B", 4000), then)
        post(Start(5000), then)
        val request = TransferRequest(mapOf(a to 1500L, b to 500L), CASH)
        assertThrows(IllegalArgumentException::class.java) { request.validate(home()) }
        val cmd = request.copy(sources = mapOf(a to 500L, b to 500L)).command(home(), now, zone, "Opening")
        assertTrue(j.post(cmd, now))
        assertFalse(j.post(cmd, now))
        val p = home().position
        assertEquals(6000L, p.available)
        assertEquals(500L, p.balance(a))
        assertEquals(3500L, p.balance(b))
        assertEquals(10000L, p.holdings)
        assertTrue(p.pending.isEmpty())
    }

    @Test fun keepTransfersAndAdjustmentsOutOfExpensesAndProtectTheReserve() {
        val a = post(OpenAccount("A", 5500))
        post(Start(10000))
        post(Hold("Water", 9000))
        assertEquals(0L, home().adjustedAvailable(1000, false))
        assertThrows(IllegalArgumentException::class.java) { home().adjustedAvailable(1001, false) }
        for (bad in listOf(
            TransferRequest(mapOf(a to 5L), a), TransferRequest(mapOf(CASH to 1001L), a),
            TransferRequest(mapOf(CASH to 1L), null), TransferRequest(mapOf(a to 0L), CASH),
            TransferRequest(mapOf("missing" to 1L), CASH),
        )) assertThrows(IllegalArgumentException::class.java) { bad.validate(home()) }
        val request = TransferRequest(mapOf(a to 500L), null)
        assertThrows(IllegalArgumentException::class.java) { request.command(home(), then, zone, "") }
        j.post(request.command(home(), now, zone, "Sent"), now)
        assertEquals(5000L, home().position.balance(a))
        assertEquals(0L, j.active().sumOf { it.effect.spending })
    }
}
