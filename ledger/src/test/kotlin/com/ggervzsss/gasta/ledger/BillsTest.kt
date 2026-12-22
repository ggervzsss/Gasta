package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BillsTest {
    private val zone = ZoneId.of("Asia/Manila")
    private var now = LocalDateTime.of(2027, 1, 25, 12, 0).atZone(zone).toInstant()
    private val journal = Journal("bills")
    private val position get() = journal.cursor.position
    private val day get() = budgetDay(now).toString()
    private fun bill(id: String) = position.bills.getValue(id)

    private fun add(action: Action) = Command(
        "bills", journal.cursor.revision, day,
        add = listOf(Entry(action, now.toEpochMilli(), zone.id)),
    )

    private fun remove(id: String) = Command(
        "bills", journal.cursor.revision, day, remove = listOf(id), reason = "Undo bill payment",
    )

    private fun save(command: Command) {
        assertTrue(journal.post(command, now))
        val cursor = journal.cursor
        assertFalse(journal.post(command, now))
        assertEquals(cursor, journal.cursor)
    }

    private fun post(action: Action): String {
        val command = add(action)
        save(command)
        return command.add.single().id
    }

    private fun reject(command: Command) {
        val cursor = journal.cursor
        val active = journal.active()
        val history = journal.history()
        assertThrows(IllegalArgumentException::class.java) { journal.post(command, now) }
        assertEquals(cursor, journal.cursor)
        assertEquals(active, journal.active())
        assertEquals(history, journal.history())
    }

    @Test
    fun v10EarlySplitPaymentDebitsBothSourcesExactlyOnceAndCanBeReversed() {
        val account = post(OpenAccount("Wallet", 10_000))
        post(Start(8_000))
        val id = post(ChangeBill("Internet", "2027-01-31", 12_000, monthly = true))
        val january = bill(id)
        val payment = Purchase(12_000, mapOf(CASH to 4_000L, account to 8_000L),
            billCycle = january.cycle, category = january.category)
        val command = add(payment)
        save(command)
        reject(add(payment))
        assertEquals("2027-02-28", bill(id).due)
        val paid = bill(id).paid.single()
        assertEquals("2027-01-25", paid.paidOn)
        assertEquals("2027-01-31", paid.due)
        assertEquals(january.cycle, paid.cycle)
        assertEquals(command.add.single().id, paid.receipt)
        assertEquals(4_000L, position.cash)
        assertEquals(2_000L, position.balance(account))
        val report = journal.active().report(budgetDay(now), budgetDay(now))
        assertEquals(12_000L, report.spending)
        assertEquals(12_000L, report.outflow)
        reject(Command("bills", journal.cursor.revision, day,
            replace = listOf(command.add.single().copy(action = payment.copy(billCycle = null))),
            reason = "Remove link"))
        save(remove(paid.receipt))
        assertEquals(january, bill(id))
        assertEquals(8_000L, position.cash)
        assertEquals(10_000L, position.balance(account))
        assertFalse(journal.post(command, now))
        assertEquals(january, bill(id))
    }

    @Test
    fun v10LeapYearAndShortMonthKeepPreferredDayAndPriceEditsPreserveHistory() {
        for (year in listOf(2027, 2028)) {
            now = LocalDate.of(year, 1, 25).atTime(12, 0).atZone(zone).toInstant()
            val account = post(OpenAccount("Wallet", 10_000))
            val id = post(ChangeBill("Power", "$year-01-31", 1_000, monthly = true))
            post(Purchase(1_000, mapOf(account to 1_000), billCycle = bill(id).cycle))
            val expected = if (year == 2028) "2028-02-29" else "2027-02-28"
            assertEquals(expected, bill(id).due)
            post(bill(id).edit().copy(name = "Electricity", cents = 1_200))
            assertEquals(31, bill(id).preferredDay)
            reject(add(Purchase(1_000, mapOf(account to 1_000), billCycle = bill(id).cycle)))
            post(Purchase(1_200, mapOf(account to 1_200), billCycle = bill(id).cycle))
            assertEquals("$year-03-31", bill(id).due)
            assertEquals(listOf(1_000L, 1_200L), bill(id).paid.map { it.cents })
            assertEquals(listOf("Power", "Electricity"), bill(id).paid.map { it.name })
            assertEquals(7_800L, position.balance(account))
            reject(add(bill(id).edit().copy(due = "$year-02-10")))
        }
    }

    @Test
    fun overdueAndUpcomingCyclesCanSharePaymentDayButMustUndoNewestFirst() {
        val account = post(OpenAccount("Wallet", 3_000))
        val id = post(ChangeBill("Water", "2027-01-28", 1_000, monthly = true))
        val stale = bill(id).edit()
        now = LocalDateTime.of(2027, 2, 5, 8, 0).atZone(zone).toInstant()
        fun pay() = post(Purchase(1_000, mapOf(account to 1_000), billCycle = bill(id).cycle))
        val january = pay()
        reject(add(stale.copy(due = "2027-01-30")))
        val february = pay()
        assertEquals(listOf("2027-01-28", "2027-02-28"), bill(id).paid.map { it.due })
        assertEquals(setOf("2027-02-05"), bill(id).paid.map { it.paidOn }.toSet())
        assertEquals("2027-03-28", bill(id).due)
        reject(remove(january))
        assertEquals(1_000L, position.balance(account))
        save(remove(february))
        assertEquals("2027-02-28", bill(id).due)
        assertEquals(2_000L, position.balance(account))
        pay()
        val recovered = Journal("bills")
        journal.history().forEach { recovered.post(it.command, Instant.ofEpochMilli(it.committedAt)) }
        assertEquals(journal.cursor, recovered.cursor)
        assertEquals(journal.active(), recovered.active())
    }

    @Test
    fun unknownAmountOneOffAndFailureLeaveCycleUnpaid() {
        post(Start(800))
        reject(add(ChangeBill("Rent", "2027-02-29")))
        reject(add(ChangeBill("", "2027-02-28")))
        reject(add(ChangeBill("Rent", "2027-02-28", 0)))
        val id = post(ChangeBill("Permit", "2027-02-28"))
        val payment = Purchase(1_000, billCycle = bill(id).cycle)
        reject(add(payment))
        post(bill(id).edit().copy(cents = 1_000))
        reject(add(payment.copy(cents = 800, sources = mapOf(CASH to 800))))
        reject(add(payment))
        assertTrue(bill(id).paid.isEmpty())
        assertEquals(800L, position.available)
        post(External(CASH, 200, FlowKind.Increase))
        post(bill(id).edit().copy(archived = true))
        reject(add(payment))
        post(bill(id).edit().copy(archived = false))
        val receipt = post(payment)
        assertFalse(bill(id).active)
        reject(add(payment))
        reject(remove(id))
        save(remove(receipt))
        assertTrue(bill(id).active)
        assertTrue(bill(id).paid.isEmpty())
        assertEquals(1_000L, position.available)
    }

    @Test
    fun paymentCalendarDateDoesNotRewriteManilaSpendingDay() {
        now = LocalDateTime.of(2027, 2, 1, 0, 5).atZone(zone).toInstant()
        post(Start(1_000))
        val id = post(ChangeBill("Fee", "2027-02-01", 1_000))
        val receipt = post(Purchase(1_000, billCycle = bill(id).cycle))
        assertEquals("2027-02-01", bill(id).paid.single().paidOn)
        assertEquals("2027-01-31", journal.find(receipt)?.entry?.day)
    }

    @Test fun variableAmountsApplyToOneMonthAndUndoRestoresTheSameQuote() {
        post(Start(40000))
        val id = post(ChangeBill("Water", "2027-01-31", monthly = true))
        fun month(n: Int) = position.paymentMonth(emptyList(), java.time.YearMonth.of(2027, n))
        assertEquals(1, month(1).pending)
        assertEquals(0L, month(1).knownTotal)
        post(bill(id).edit().copy(cycleAmount = 17999))
        assertEquals(17999L, month(1).remaining)
        assertEquals(1, month(2).pending)
        assertEquals("2027-01-31", month(2).open.single().earlierDue.toString())
        val receipt = post(Purchase(17999, billCycle = bill(id).cycle))
        assertEquals(receipt, month(1).paid.single().receipts.single())
        assertEquals("2027-01-25", month(1).paid.single().paidOn.toString())
        assertEquals("2027-02-28", month(2).open.single().date.toString())
        assertEquals("2027-03-31", month(3).open.single().date.toString())
        assertEquals(1, month(2).pending)
        save(remove(receipt))
        assertEquals(17999L, month(1).remaining)
        assertEquals(40000L, position.available)
    }
}
