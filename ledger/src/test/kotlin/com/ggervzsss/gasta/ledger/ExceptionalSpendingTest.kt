package com.ggervzsss.gasta.ledger

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ExceptionalSpendingTest {
    private val today = LocalDate.of(2027, 1, 4)
    private val noon = today.atTime(12, 0).atZone(MANILA).toInstant()

    private fun row(ago: Int, hour: Int, cents: Long, opening: Boolean = false): Posted {
        val time = today.minusDays(ago.toLong()).atTime(hour, 0).atZone(MANILA).toInstant()
        val action = if (opening) Start(cents) else Purchase(cents)
        val effect = if (opening) Effect(changes = mapOf(CASH to cents)) else Effect(spending = cents)
        return Posted(Entry(action, time.toEpochMilli(), "UTC"), 1L, effect)
    }

    private fun history(days: Int = 28, large: Int = 3, cost: Long = 6000L, hour: Int = 17) = buildList {
        for (ago in 1..days) {
            add(row(ago, 7, if (ago <= large) 20000 else 10000, opening = true))
            add(row(ago, if (ago <= large) hour else 17, if (ago <= large) cost else 2000L))
        }
    }

    private fun bill(amount: Long?, offset: Int = 0) = Bill(
        newId(), "Utilities", today.plusDays(offset.toLong()).toString(), amount, false,
        null, "", false, 4,
    )

    private fun predict(rows: List<Posted>, vararg bills: Bill) =
        SpendingOutlookBuilder(noon, Catalog()).apply { rows.forEach(::add) }.build(bills.toList())

    @Test fun limitTheIncreaseToPastSpendingAndRemainingHours() {
        val rows = history() + row(0, 7, 15000, opening = true)
        val forecast = predict(rows)
        assertEquals(2000L, forecast.budgetIncrease)
        assertEquals(4000L, forecast.remainingToday)
        assertEquals(3000L, predict(rows + row(0, 9, 3000)).remainingToday)
        assertEquals(2000L, predict(rows + row(0, 9, 6000)).remainingToday)
        assertEquals(forecast, predict(rows.reversed()))
        assertEquals(0L, predict(history(hour = 9) + row(0, 7, 15000, true)).budgetIncrease)
    }

    @Test fun requireRepeatedEvidenceAndAnOpeningAlreadyRecorded() {
        val opening = row(0, 7, 20000, true)
        for (rows in listOf(history(days = 13), history(large = 2), history(cost = 2000))) {
            assertEquals(0L, predict(rows + opening).budgetIncrease)
        }
        assertEquals(0L, predict(history() + row(0, 7, 14999, true)).budgetIncrease)
        assertEquals(0L, predict(history() + row(0, 13, 20000, true)).budgetIncrease)
        assertEquals(4000L, predict(history() + row(0, 7, Long.MAX_VALUE, true)).remainingToday)
    }

    @Test fun compareUnpaidTotalsByDateWithoutAddingThemTwice() {
        val rows = history(large = 0)
        val todayOnly = predict(rows, bill(1000))
        assertEquals(2000L, todayOnly.remainingToday)
        val monthly = bill(1200, 1).copy(monthly = true, cycleAmount = 7000)
        val result = predict(rows, bill(3000), bill(2500), monthly, bill(9000, 8))
        assertEquals(5500L, result.remainingToday)
        assertEquals(12500L, result.estimate(0, today.plusDays(1)))
        assertEquals(22500L, result.weekEstimate)
        // Jan 1–3 already spent 6000. Add today, 25 ordinary days and two higher bills.
        assertEquals(6000L + 5500 + 25 * 2000 + 7000 + 9000, result.monthEstimate)
        val both = predict(history() + row(0, 7, 20000, true), bill(6500))
        assertEquals(6500L, both.remainingToday)
        assertEquals(0L, both.budgetIncrease)
    }

    @Test fun skipUnknownArchivedPaidAndOverdueBillsAndRespectCalendarMidnight() {
        val paid = bill(9000).copy(paid = listOf(PaidCycle("cycle", "$today", "$today", "id", "Paid", 9000)))
        val result = predict(history(), paid, bill(null), bill(9000, -1), bill(9000).copy(archived = true))
        assertTrue(result.billsDue.isEmpty())
        assertNull(predict(emptyList(), bill(9000)).remainingToday)
        val afterMidnight = today.plusDays(1).atTime(1, 0).atZone(MANILA).toInstant()
        val late = SpendingOutlookBuilder(afterMidnight, Catalog()).apply { history().forEach(::add) }
            .build(listOf(bill(9000), bill(8000, 1)))
        assertEquals(0L, late.remainingToday)
        assertEquals(8000L, late.estimate(0, today.plusDays(1)))
    }

    @Test fun containOverflowToTheAffectedWindow() {
        val result = predict(history(), bill(Long.MAX_VALUE, 2), bill(1, 2), bill(1000, 2))
        assertEquals(2000L, result.remainingToday)
        assertNotNull(result.estimate(0, today.plusDays(1)))
        assertNull(result.weekEstimate)
        assertNull(result.monthEstimate)
        assertNull(predict(history(), bill(Long.MAX_VALUE), bill(1)).remainingToday)
    }
}
