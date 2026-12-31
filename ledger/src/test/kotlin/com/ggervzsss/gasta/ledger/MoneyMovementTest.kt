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

    @Test fun splitCashOnceThenCombineCashAndAccountsWithoutChangingSpending() {
        val a = post(OpenAccount("Wallet", 1000))
        val b = post(OpenAccount("Bank", 1000))
        val c = post(OpenAccount("Savings", 2000))
        post(Start(5000))
        post(Hold("Fare", 1000))
        val request = TransferRequest(mapOf(CASH to 4000L), null, mapOf(a to 1000L, b to 3000L))
        val transfer = request.command(home(), now, zone, " Split ")
        assertEquals(2, transfer.add.size)
        assertTrue(transfer.add.all { it.note == "Split" })
        val revision = j.cursor.revision
        assertTrue(j.post(transfer, now))
        assertFalse(j.post(transfer, now))
        assertEquals(revision + 1, j.cursor.revision)
        assertEquals(0L, home().position.available)
        assertEquals(2000L, home().position.balance(a))
        assertEquals(4000L, home().position.balance(b))
        post(Move(mapOf(a to 500L), CASH))
        val combined = TransferRequest(mapOf(CASH to 500L, a to 1000L, b to 500L), c)
        j.post(combined.command(home(), now, zone, ""), now)
        assertEquals(4000L, home().position.balance(c))
        assertEquals(0L, home().position.available)
        assertEquals(9000L, home().position.holdings)
        assertEquals(0L, j.active().filter { it.entry.action is Move }.sumOf { it.effect.spending + it.effect.outflow + it.effect.inflow })
        val replay = Journal(j.cursor.generation)
        j.history().forEach { replay.post(it.command, now) }
        assertEquals(j.cursor, replay.cursor)
    }

    @Test fun rejectConflictingEmptyOrOverdrawnDistributions() {
        val a = post(OpenAccount("Wallet", 1000))
        val b = post(OpenAccount("Savings", 0))
        post(Start(1500))
        post(Hold("Fare", 501))
        val request = TransferRequest(mapOf(CASH to 1000L), null, mapOf(a to 500L, b to 500L))
        val small = request.copy(sources = mapOf(CASH to 500L))
        for (bad in listOf(request, small, small.copy(allocations = emptyMap()),
            small.copy(allocations = mapOf(a to 500L, b to 0L)),
            small.copy(allocations = mapOf("missing" to 500L)), small.copy(allocations = mapOf(CASH to 500L)),
            small.copy(destination = b, allocations = mapOf(a to 500L)),
            request.copy(sources = mapOf(CASH to 500L, a to 500L), allocations = mapOf(b to 1000L)),
            TransferRequest(mapOf(CASH to 50L, a to 50L), null),
        )) assertThrows(IllegalArgumentException::class.java) { bad.command(home(), now, zone, "") }
        assertThrows(ArithmeticException::class.java) {
            small.copy(allocations = mapOf(a to Long.MAX_VALUE, b to 1L)).validate(home())
        }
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
