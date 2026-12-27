package com.ggervzsss.gasta.ledger

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PurchasePatternsTest {
    private val today = LocalDate.of(2027, 1, 4)
    private val now = today.atTime(12, 0).atZone(MANILA).toInstant()

    private fun row(ago: Int, amount: Long = 2000, note: String = "Ride", category: String = "transport",
        action: Action = Purchase(amount, category = category)): Posted {
        val at = today.minusDays(ago.toLong()).atTime(8, 0).atZone(MANILA).toInstant()
        return Posted(Entry(action, at.toEpochMilli(), "UTC", note = note), 1, Effect(spending = amount))
    }

    private fun outlook(rows: List<Posted>, catalog: Catalog = Catalog()) =
        SpendingOutlookBuilder(now, catalog).apply { rows.forEach(::add) }.build()

    @Test fun compareOnlyEarlierOrdinaryPurchasesAndRequireSeveralDates() {
        val past = (7..14).map { row(it) }
        val spike = row(1, 35000)
        val expected = UnusualPurchase("transport", today.minusDays(1), 35000, 2000, 8)
        assertEquals(expected, outlook(past + spike + row(2, 34000)).unusual)
        assertEquals(expected, outlook(listOf(spike) + past.reversed()).unusual)
        assertNull(outlook(past.drop(1) + spike).unusual)
        assertNull(outlook(List(12) { row(7) } + spike).unusual)
        assertNull(outlook(past + row(0, 11999)).unusual)
        assertNull(outlook(past + row(1, 35000, category = "food")).unusual)
        assertNull(outlook(past + row(1, 35000, action = Purchase(35000, category = "transport",
            treated = listOf(PersonAmount("Sam", 1000))))).unusual)
        assertNull(outlook(past + spike, Catalog().setArchived("transport", true)).unusual)
        assertNull(outlook(List(129) { row(7 + it % 48) } + spike).unusual)
    }

    @Test fun highVariationAndExtremeAmountsDoNotProduceFalseWarnings() {
        val history = (7..14).map { row(it, if (it > 11) 22000 else 2000) }
        assertNull(outlook(history + row(0, 35000)).unusual)
        assertNull(outlook((0..14).map { row(it, Long.MAX_VALUE) }).unusual)
    }

    @Test fun findWeeklyHabitsAcrossGapsAndUseTheCurrentSpellingAndPrice() {
        val weekly = listOf(1, 8, 22, 36).map { row(it, note = if (it == 1) "Ride" else " ride ") }
        val repeat = requireNotNull(outlook(weekly.reversed()).repeat)
        assertEquals(DayOfWeek.SUNDAY, repeat.weekly)
        assertEquals("Ride", repeat.note)
        assertEquals(4, repeat.days)
        assertEquals(56, repeat.window)
        assertNull(outlook(weekly + row(0, 2500)).repeat)
        assertNull(outlook(weekly, Catalog(presets = listOf(Preset("p", "Ride", 2000)))).repeat)
        val weekdays = listOf(3, 4, 5, 6, 7, 10).map { row(it) }
        assertTrue(requireNotNull(outlook(weekdays).repeat).weekdays)
        assertFalse(requireNotNull(outlook(weekdays + row(1)).repeat).weekdays)
    }

    @Test fun explainLowerTotalsWithFewerReceiptsAndPreserveTrackedZeroes() {
        val rows = (1..28).flatMap { ago ->
            if (ago <= 7) listOf(row(ago)) else listOf(row(ago), row(ago))
        }
        val result = outlook(rows)
        assertEquals(-14000L, result.weeklyChange?.difference)
        assertEquals(WeeklyReceipts(7, 14), result.weeklyReceipts)
        val report = rows.report(today.minusWeeks(1), today)
        val key = SpendingCategory.Custom("transport")
        assertEquals(7L, report.categoryReceipts[key])
        assertEquals(2000L, report.averageReceipt(key))
        assertNull(report.averageReceipt(SpendingCategory.General))
        assertEquals(2001L, listOf(row(0), row(0, 2001)).report(today, today).averageReceipt(key))
        assertNull(outlook(rows.drop(1)).weeklyReceipts)
    }
}
