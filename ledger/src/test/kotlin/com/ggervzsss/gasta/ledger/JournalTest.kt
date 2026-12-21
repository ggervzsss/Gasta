package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class JournalTest {
    private val journal = Journal("fresh")
    private val zone = ZoneId.of("Asia/Manila")
    private var now = Instant.parse("2026-12-31T20:05:00Z")
    private val day get() = budgetDay(now).toString()
    private val today get() = Dashboard(journal.cursor, day, journal.active().filter { it.entry.day == day })
    private val pos get() = today.position
    private val spending get() = journal.active().map { it.effect.spending }.total()

    private fun entry(a: Action) = Entry(a, now.toEpochMilli(), zone.id)
    private fun save(c: Command) = assertTrue(journal.post(c, now))
    private fun post(a: Action): String {
        val e = entry(a)
        save(today.command(add = listOf(e)))
        return e.id
    }
    private fun reject(c: Command): String {
        val before = journal.cursor
        val history = journal.history()
        val error = assertThrows(IllegalArgumentException::class.java) { journal.post(c, now) }
        assertEquals(before, journal.cursor)
        assertEquals(history, journal.history())
        return error.message.orEmpty()
    }

    @Test fun firstFlowAndV18() {
        val wallet = post(OpenAccount("Wallet", 100000))
        save(today.setup(now, zone, 0, mapOf(wallet to 50000L)))
        val reserve = post(Hold("Lunch", 10000))
        assertEquals(40000, pos.available)
        val fare = entry(Purchase(calculate("50+35").cents))
        val c = today.command(add = listOf(fare))
        assertEquals(40000, pos.available)
        save(c)
        assertEquals(31500, pos.available)
        assertFalse(journal.post(c, now))
        val fixed = fare.copy(action = Purchase(8000))
        reject(c.copy(add = listOf(fixed)))
        save(today.command(replace = listOf(fixed), reason = "Correct fare"))
        assertEquals(32000, pos.available)
        assertFalse(journal.post(c, now))
        post(Release(reserve))
        assertEquals(42000, pos.available)
        now = Instant.parse("2027-01-01T20:00:00Z")
        assertEquals(0, pos.available)
        assertEquals(42000, pos.pending.values.total())
        val start = today.setup(now, zone, 0)
        save(start)
        assertFalse(journal.post(start, now))
        assertEquals(42000, pos.available)
        assertEquals(50000, pos.balance(wallet))
        assertEquals(92000, pos.holdings)
        assertEquals(8000, spending)
        assertEquals(1, journal.active().count { it.entry.action is Claim })
        assertEquals(1, journal.active().count { it.entry.action is Purchase })
        val recovered = Journal("fresh")
        journal.history().forEach { recovered.post(it.command, Instant.ofEpochMilli(it.committedAt)) }
        assertEquals(journal.active(), recovered.active())
        assertEquals(journal.cursor, recovered.cursor)
    }

    @Test fun v02HistoricalOverdraftBlocksCancellation() {
        val wallet = post(OpenAccount("Wallet", 2000))
        post(Start(10000))
        post(Move(mapOf(CASH to 10000), wallet))
        post(Move(mapOf(wallet to 1500), CASH))
        post(External(wallet, 9000, FlowKind.Withdrawal))
        post(External(wallet, 9000, FlowKind.Deposit))
        val cancel = today.command(remove = budgetEntries(journal.active(), day).map { it.entry.id }, reason = "Cancel")
        assertTrue(reject(cancel).contains("₱70.00"))
        assertEquals(10500, pos.balance(wallet))
    }

    @Test fun v03v25CorrectionAndAllocationAreOneCommit() {
        val wallet = post(OpenAccount("Wallet", 0))
        post(Start(20000))
        val fare = entry(Purchase(10000))
        save(today.command(add = listOf(fare)))
        val old = day
        now = now.plusSeconds(86400)
        val deposit = entry(Claim(old, wallet, 10000))
        save(today.command(add = listOf(deposit, entry(Start(50000)))))
        val late = fare.copy(id = newId(), action = Purchase(4000))
        reject(today.command(add = listOf(late)))
        val fix = today.command(replace = listOf(fare.copy(action = Purchase(8000))), reason = "Correct fare")
        reject(fix)
        reject(fix.copy(add = listOf(entry(Claim(old, CASH, 1999)))))
        val split = fix.copy(add = listOf(entry(Claim(old, wallet, 500)), entry(Claim(old, CASH, 1500))))
        save(split)
        assertFalse(journal.post(split, now))
        assertEquals(10500, pos.balance(wallet))
        assertEquals(51500, pos.available)
        assertEquals(8000, spending)
        save(today.command(add = listOf(late), replace = listOf(deposit.copy(action = Claim(old, wallet, 6000))), reason = "Actual saved amount"))
        assertEquals(6500, pos.balance(wallet))
        assertEquals(12000, spending)
    }

    @Test fun v04v22MissedDaysAndCompetingClaims() {
        val wallet = post(OpenAccount("Wallet", 0))
        post(Start(10000))
        val old = day
        now = now.plusSeconds(86400 * 4)
        val stale = today.setup(now, zone, 50000)
        val deposit = today.command(add = listOf(entry(Claim(old, wallet, 6000))))
        save(deposit)
        assertFalse(journal.post(deposit, now))
        reject(stale)
        reject(today.command(add = listOf(entry(Start(50000)), entry(Claim(old, CASH, 3999)))))
        val first = today.setup(now, zone, 50000)
        val second = today.setup(now, zone, 50000)
        save(first)
        reject(second)
        assertEquals(54000, pos.cash)
        assertEquals(6000, pos.balance(wallet))
        assertEquals(0, spending)
    }

    @Test fun v05v27ReservesCannotBeRaided() {
        post(Start(15000))
        post(Hold("Lunch", 10000, "lunch"))
        reject(today.command(add = listOf(entry(Purchase(7000)))))
        post(Hold("Fare", 3000, "fare"))
        val quote = pos.quote("fare", 4500, null)
        assertEquals(500, quote.after)
        assertTrue(quote.confirm)
        reject(today.command(add = listOf(entry(quote.purchase))))
        val id = post(quote.purchase.copy(supplementConfirmed = true))
        assertEquals(500, pos.available)
        assertEquals(10000, pos.reserved)
        save(today.command(remove = listOf(id), reason = "Undo"))
        assertEquals(13000, pos.reserved)
        assertEquals(2000, pos.available)
        post(Purchase(501))
        assertTrue(reject(today.command(add = listOf(entry(quote.purchase.copy(supplementConfirmed = true))))).contains("₱0.01"))
    }

    @Test fun v40OneReceiptTwoDebts() {
        val wallet = post(OpenAccount("Wallet", 50000))
        post(Start(50000))
        post(Hold("Lunch", 10000))
        val sam = PersonAmount("Sam", 5000)
        val jo = PersonAmount("Jo", 6000)
        val buy = Purchase(20000, mapOf(CASH to 6000L, wallet to 9000L), borrowed = listOf(sam), advanced = listOf(jo))
        val charge = today.command(add = listOf(entry(buy)))
        save(charge)
        assertFalse(journal.post(charge, now))
        assertEquals(34000, pos.available)
        assertEquals(41000, pos.balance(wallet))
        assertEquals(5000, pos.debts.getValue(sam.id).due)
        assertEquals(6000, pos.debts.getValue(jo.id).due)
        assertEquals(14000, spending)
        assertEquals(15000, journal.active().report(LocalDate.parse(day), LocalDate.parse(day)).outflow)
        post(Repay(sam.id, 1000, account = wallet))
        post(Repay(jo.id, 2000, account = wallet))
        assertEquals(4000, pos.debts.getValue(sam.id).due)
        assertEquals(4000, pos.debts.getValue(jo.id).due)
        reject(today.command(remove = listOf(charge.add.single().id), reason = "Duplicate"))
    }
}
