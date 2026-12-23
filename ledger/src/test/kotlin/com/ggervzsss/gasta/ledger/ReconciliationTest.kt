package com.ggervzsss.gasta.ledger

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

class ReconciliationTest {
    private val zone = ZoneId.of("Asia/Manila")
    private val now = Instant.parse("2027-01-01T01:10:00Z")
    private val date = budgetDay(now).toString()
    private fun Journal.home() = Dashboard(cursor, date, active().filter { it.entry.day == date })
    private fun entry(a: Action) = Entry(a, now.toEpochMilli(), zone.id)
    private fun Journal.add(a: Action): String {
        val e = entry(a)
        val c = home().command(add = listOf(e))
        assertTrue(post(c, now))
        assertFalse(post(c, now))
        return e.id
    }
    private fun Journal.cancel() = home().command(remove = budgetEntries(active(), date).map { it.entry.id }, reason = "Cancel")

    @Test fun v17FundingOrAccountOnlyAndV06MultipleSources() {
        for (mode in 0..2) {
            val j = Journal(newId())
            val a = j.add(OpenAccount("Wallet", 100000))
            when (mode) {
                0 -> j.add(Start(sources = mapOf(a to 50000L)))
                1 -> j.add(Start(50000L))
                else -> j.add(Purchase(8500, mapOf(a to 8500L)))
            }
            assertEquals(listOf(100000L,150000L,91500L)[mode], j.cursor.position.holdings)
            if (mode == 2) j.add(Start(100))
            val b = j.add(OpenAccount("B", 20000))
            val before = j.cursor.position
            val invalid = j.home().command(add = listOf(entry(Move(mapOf(a to 200L, b to 20001L), CASH))))
            assertThrows(IllegalArgumentException::class.java) { j.post(invalid, now) }
            assertEquals(before, j.cursor.position)
            j.add(Move(mapOf(a to 100L, b to 500L), CASH))
            assertEquals(before.holdings, j.cursor.position.holdings)
            assertEquals(before.cash + 600, j.cursor.position.cash)
            assertEquals(if (mode == 2) 8500L else 0L, j.active().map { it.effect.spending }.total())
            val duplicate = j.home().command(add = listOf(entry(Move(mapOf(b to 500L), b))))
            assertThrows(IllegalArgumentException::class.java) { j.post(duplicate, now) }
        }
    }

    @Test fun v26CancelCashLeavesIndependentWalletExpense() {
        val j = Journal(newId())
        val a = j.add(OpenAccount("Wallet", 100000))
        j.add(Start(sources = mapOf(a to 50000L)))
        j.add(Move(mapOf(CASH to 10000), a))
        j.add(Purchase(8000, mapOf(CASH to 5000, a to 3000)))
        val independent = j.add(Purchase(4000, mapOf(a to 4000)))
        assertEquals(53000, j.cursor.position.balance(a))
        assertEquals(35000, j.cursor.position.cash)
        assertEquals(12000, j.active().map { it.effect.spending }.total())
        val cancel = j.cancel()
        assertTrue(j.post(cancel, now))
        assertFalse(j.post(cancel, now))
        assertEquals(96000, j.cursor.position.balance(a))
        assertNull(j.cursor.position.cashDay)
        assertEquals(4000, j.active().map { it.effect.spending }.total())
        assertNotNull(j.find(independent))
    }

    @Test fun v39ReturnRecordsOnlyActualMovement() {
        val j = Journal(newId())
        val a = j.add(OpenAccount("GCash", 10000))
        j.add(Start(70000))
        j.add(Move(mapOf(CASH to 50000), a))
        j.add(Purchase(40000, mapOf(a to 40000)))
        val before = j.cursor
        assertTrue(assertThrows(IllegalArgumentException::class.java) { j.post(j.cancel(), now) }.message!!.contains("₱300.00"))
        assertThrows(IllegalArgumentException::class.java) { j.add(Move(mapOf(a to 20001), CASH)) }
        assertEquals(before, j.cursor)
        j.add(Move(mapOf(a to 15000), CASH))
        assertEquals(5000, j.cursor.position.balance(a))
        assertEquals(35000, j.cursor.position.cash)
        assertEquals(40000, j.active().map { it.effect.spending }.total())
    }

    @Test fun v14CatalogRevisionProtectsReserveAndReceipt() {
        val j = Journal(newId())
        j.add(Start(20000))
        val preset = Preset("p", "Lunch", 15000, "food")
        val original = Catalog(presets = listOf(preset), pins = List(12) { if (it == 9) "p" else null })
        j.add(ChangeCatalog(original))
        j.add(Hold("Lunch", 15000, "p"))
        val stale = j.home().command(add = listOf(entry(ChangeCatalog(original.copy(pins = original.pins.reversed())))))
        j.add(ChangeCatalog(original.copy(presets = listOf(preset.copy(cents = 7500)))))
        assertThrows(IllegalArgumentException::class.java) { j.post(stale, now) }
        assertEquals(15000, j.cursor.position.reserved)
        val id = j.add(j.cursor.position.quote("p", 7500, "food").purchase)
        assertEquals(7500, j.cursor.position.reserved)
        j.add(ChangeCatalog(Catalog()))
        assertEquals(7500, j.cursor.position.reserved)
        j.post(j.home().command(remove = listOf(id), reason = "Undo"), now)
        assertEquals(15000, j.cursor.position.reserved)
    }

    @Test fun v22AllAllocationsAndV07MidnightEntries() {
        for (savings in listOf(0L, 12025L, 42000L)) {
            val journal = Journal(newId())
            val a = journal.add(OpenAccount("Savings", 0))
            journal.add(Start(42000))
            val future = now.plusSeconds(3 * 86400L)
            val next = Dashboard(journal.cursor, budgetDay(future).toString(), emptyList())
            val command = next.command(add = buildList {
                // Replay a legacy split exactly as originally recorded.
                fun row(action: Action) = Entry(action, future.toEpochMilli(), zone.id)
                if (savings > 0) add(row(Claim(date, a, savings)))
                add(row(Start(50000)))
                if (savings < 42000) add(row(Claim(date, CASH, 42000 - savings)))
            })
            assertTrue(journal.post(command, future))
            assertFalse(journal.post(command, future))
            assertEquals(92000 - savings, journal.cursor.position.available)
            assertEquals(92000, journal.cursor.position.holdings)
            assertEquals(savings, journal.cursor.position.balance(a))
        }
        val j = Journal(newId())
        val account = j.add(OpenAccount("Bank", 100000))
        val boundary = Instant.parse("2027-12-31T20:00:00Z")
        for ((offset, local) in listOf(-14460L,-14400L,-14100L,-60L,-1L,0L,0L).zip(List(5) { zone.id } + listOf("Asia/Tokyo", zone.id))) {
            val instant = boundary.plusSeconds(offset)
            val e = Entry(Purchase(100, mapOf(account to 100)), instant.toEpochMilli(), local)
            j.post(Command(j.cursor.generation, j.cursor.revision, budgetDay(instant).toString(), add = listOf(e)), instant)
        }
        val first = LocalDate.of(2027,12,31)
        assertEquals(500, j.active().report(first, first).spending)
        assertEquals(200, j.active().report(first.plusDays(1), first.plusDays(1)).spending)
    }

    @Test fun randomizedThreeYearsReconcileFullReportAndReplayedJournal() {
        val random = Random(1085)
        val j = Journal(newId())
        val a = j.add(OpenAccount("Bank", 100000000))
        var bank = 100000000L
        var spent = 0L
        var free = 0L
        val first = budgetDay(now)
        repeat(1096) { index ->
            val time = now.plusSeconds(index * 86400L)
            val h = Dashboard(j.cursor, budgetDay(time).toString(), emptyList())
            j.post(h.setup(time, zone, 0, mapOf(a to 10000)), time)
            bank -= 10000
            free += 10000
            repeat(4) {
                val amount = random.nextLong(1, 2500)
                val key = if (random.nextBoolean()) a else CASH
                val purchase = Entry(Purchase(amount, mapOf(key to amount)), time.toEpochMilli(), zone.id)
                val request = h.copy(cursor = j.cursor).command(add = listOf(purchase))
                j.post(request, time)
                assertFalse(j.post(request, time))
                if (key == a) bank -= amount else free -= amount
                spent += amount
                assertEquals(bank, j.cursor.position.balance(a))
                assertEquals(free, j.cursor.position.available)
                assertEquals(100000000L - spent, j.cursor.position.holdings)
            }
        }
        val report = j.active().report(first, first.plusDays(1095))
        assertEquals(spent, report.spending)
        assertEquals(spent, report.outflow)
        assertEquals(1096, report.dayCount())
        val fresh = Journal(j.cursor.generation)
        j.history().forEach { fresh.post(it.command, Instant.ofEpochMilli(it.committedAt)) }
        assertEquals(j.cursor, fresh.cursor)
        assertEquals(j.active(), fresh.active())
    }
}
