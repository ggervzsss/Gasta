package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class SpendingOutlookTest {
    private val today = LocalDate.of(2027, 1, 4)
    private val now = today.atTime(12, 0).atZone(MANILA).toInstant()
    private fun sample(
        daysAgo: Int, cents: Long, hour: Int = 18, note: String = "",
        action: Action = if (cents == 0L) Start(5000) else Purchase(cents),
    ): Posted {
        val time = today.minusDays(daysAgo.toLong()).atTime(hour, 0).atZone(MANILA).toInstant()
        return Posted(Entry(action, time.toEpochMilli(), "UTC", note = note), 1, Effect(spending = cents))
    }
    private fun build(rows: List<Posted>, at: Instant = now, catalog: Catalog = Catalog()) =
        SpendingOutlookBuilder(at, catalog).apply { rows.forEach(::add) }.build()

    @Test fun compareOnlyTrackedMatchingWeekdaysAndUseOnlyTheRemainingHours() {
        val rows = buildList {
            for (week in 1..4) {
                add(sample(week * 7, 8000, 7))
                add(sample(week * 7, if (week == 1) 900000 else 2000))
                add(sample(week * 7 - 1, 1000, 1))
            }
            add(sample(0, 4000, 11))
            add(sample(0, 8000, 14))
        }
        val result = build(rows)
        assertEquals(4, result.matchingDays)
        assertEquals(4000L, result.todaySpent)
        assertEquals(3000L, result.remainingToday)
        assertEquals(7000L, result.estimate(result.todaySpent, today))
        assertNull(result.estimate(result.todaySpent, today.plusDays(1)))
        val early = build(rows, today.plusDays(1).atTime(0, 30).atZone(MANILA).toInstant())
        assertEquals(today, early.today)
        assertEquals(1000L, early.remainingToday)
    }

    @Test fun withholdSparseOrStalePredictionsAndKeepTrackedZeroes() {
        val two = listOf(sample(7, 1100), sample(14, 1200))
        assertNull(build(two).remainingToday)
        assertNull(build(two + sample(21, 0, action = Move(mapOf(CASH to 100L), "bank"))).remainingToday)
        assertNull(build(listOf(21, 28, 35, 42).map { sample(it, 9000) }).remainingToday)
        assertEquals(1100L, build(two + sample(21, 0)).remainingToday)
        assertEquals(550L, build(two + sample(21, 0) + sample(28, 0)).remainingToday)
        assertNull(build(emptyList()).weeklyChange)
    }

    @Test fun predictThroughMonthEndAndIgnoreTransfersPrincipalAndRefunds() {
        val rows = (1..28).map { sample(it, 2000) } + listOf(
            sample(0, 0, 9, action = Move(mapOf(CASH to 1000L), "bank")).copy(
                effect = Effect(transfer = 1000L, refund = 2500L, principalPaid = 2000L)),
            sample(0, 1000, 9, action = Purchase(5000, advanced = listOf(PersonAmount("Pat", 4000)))),
        )
        val result = build(rows)
        assertEquals(1000L, result.todaySpent)
        assertEquals(63000L, result.estimate(7000, today.withDayOfMonth(31)))
        assertNull(result.estimate(Long.MAX_VALUE, today))
        assertNull(result.weeklyChange)
    }

    @Test fun compareCompleteWeeksWithoutTreatingUntrackedDaysAsSavings() {
        val rows = (1..28).map { sample(it, if (it <= 7) 3000 else 2000) }
        assertEquals(WeeklyChange(21000, 14000, 3), build(rows + sample(0, 1000000, 8)).weeklyChange)
        assertNull(build(rows.drop(1)).weeklyChange)
        assertNull(build(rows.dropLast(1)).weeklyChange)
        assertNull(build((1..28).map { sample(it, if (it <= 7) 10100 else 10000) }).weeklyChange)
    }

    @Test fun countDistinctRecentDaysAndSuppressTipsForExistingPresets() {
        val rows = (1..4).map { sample(it, 2000, note = "Fare") }
        assertNull(build(rows.take(3) + rows.first()).repeat)
        assertEquals(RepeatedExpense("Fare", 2000, 4), build(rows).repeat)
        assertNull(build(rows, catalog = Catalog(presets = listOf(Preset("id", "Fare", 2000)))).repeat)
        assertNull(build((1..8).map { sample(it, 2000, note = "Fare", action = Purchase(2000, preset = "id")) }).repeat)
    }

    @Test fun protectMediansAndProjectionsAtTheCentavoLimit() {
        val huge = build(listOf(7, 14, 21, 28).map { sample(it, Long.MAX_VALUE) })
        assertEquals(Long.MAX_VALUE, huge.remainingToday)
        assertNull(huge.estimate(1L, today))
        assertEquals(1001L, build(listOf(7, 14, 21, 28).map { sample(it, 1000L + it % 2) }).remainingToday)
    }

    @Test fun blendMatchingDaysWithWeekdaysInsideTheHistoricalRange() {
        val mondays = (1..5).map { sample(7 * it, it * 1000L) }
        val other = (1..4).map { sample(it + 2, 9000) }
        val weekend = listOf(1, 2, 8, 9, 15, 16).map { sample(it, 0) }
        val result = build(mondays + other + weekend + sample(0, 90000, 14))
        assertEquals(2000L..4000L, result.usualRemaining)
        assertEquals(3500L, result.remainingToday)
        assertEquals(3000L, build(mondays).remainingToday)
        assertNull(build(mondays.take(4)).usualRemaining)
    }

    @Test fun estimateMatchingStretchesWhenSpendingMovesBetweenWeekdays() {
        // Each week has one expense on a different day. Every weekday median is zero.
        val rows = (1..42).map { ago ->
            val week = (ago - 1) / 7
            sample(ago, if ((ago - 1) % 7 == week) 7000 else 0)
        }
        val result = build(rows)
        assertEquals(6, result.completeWeeks)
        assertTrue(result.typical.values.all { it == 0L })
        assertEquals(7000L, result.estimate(0, today.plusDays(7)))
        assertEquals(14000L, result.estimate(0, today.plusDays(14)))
        val totals = (0L..31L).map { requireNotNull(result.estimate(0, today.plusDays(it))) }
        assertEquals(totals.sorted(), totals)
        assertNull(result.estimate(0, today.plusDays(32)))
    }

    @Test fun trimOneOffWeeksAndKeepPartialHistoryAndFreshnessGuards() {
        val values = listOf(1000L, 2000L, 3000L, 4001L, 5001L, 900000L)
        val rows = (1..42).map { ago ->
            sample(ago, if (ago % 7 == 6) values[ago / 7] else 0)
        }
        val result = build(rows)
        assertEquals(3501L, result.estimate(0, today.plusDays(1)))
        assertEquals(result, build(rows.reversed()))
        val stale = build(rows.filterIndexed { index, _ -> index != 5 && index != 12 })
        assertEquals(4, stale.completeWeeks)
        assertNull(stale.estimate(0, today.plusDays(1)))
        val partial = build(rows.filterIndexed { index, _ -> index % 7 != 0 })
        assertEquals(0, partial.completeWeeks)
        assertEquals(3501L, partial.estimate(0, today.plusDays(1)))
    }

    @Test fun avoidOverflowWhenAveragingLargeWeeks() {
        val rows = (1..56).map { sample(it, if (it % 7 == 6) Long.MAX_VALUE else 0) }
        val result = build(rows)
        assertEquals(Long.MAX_VALUE, result.estimate(0, today.plusDays(1)))
        assertNull(result.estimate(1, today.plusDays(1)))
        assertNull(result.estimate(0, today.plusDays(8)))
    }

    @Test fun compareRecordedCategoriesByIdOnlyForComparablePeriods() {
        fun report(offset: Int, days: Int, cents: Long): Report {
            val start = today.minusDays(offset.toLong())
            val rows = (0 until days).map {
                sample(offset - it, cents, action = Purchase(cents, category = "food"))
            }
            return rows.report(start, start.plusDays(6))
        }
        val current = report(6, 7, 5000)
        assertEquals(CategoryChange("food", 7000L), current.largestCategoryChange(report(13, 7, 4000)))
        assertNull(current.largestCategoryChange(report(13, 7, 4900)))
        assertNull(current.largestCategoryChange(report(13, 3, 2000)))
    }

    @Test fun projectBothCalendarWindowsFromTheSameReceipts() {
        // Monday, January 4. Sunday starts this week and Friday starts this month.
        val result = build((1..28).map { sample(it, 2000) } + sample(0, 1000, 9))
        assertEquals(15000L, result.weekEstimate)
        assertEquals(63000L, result.monthEstimate)
        val sparse = build(listOf(7, 14, 21).map { sample(it, 2000) })
        assertNull(sparse.weekEstimate)
        assertNull(sparse.monthEstimate)
    }

    @Test fun keepTheCategoryAndOnlyUseAnEmptyPinWhenSavingAFrequentPurchase() {
        val repeat = requireNotNull(build((1..4).map {
            sample(it, 2000, note = "Ride", action = Purchase(2000, category = "transport"))
        }).repeat)
        val original = Catalog(presets = listOf(Preset("water", "Water", 1000)),
            pins = listOf("water") + List(11) { null })
        val updated = original.addSuggestedPreset(repeat, "  Fare  ")
        updated.validate()
        val preset = updated.presets.last()
        assertEquals(Preset(preset.id, "Fare", 2000, "transport", "Ride", "transport"), preset)
        assertEquals(listOf("water", preset.id), updated.pins.take(2))
        assertThrows(IllegalArgumentException::class.java) { updated.addSuggestedPreset(repeat, "Ride") }
        assertThrows(IllegalArgumentException::class.java) {
            original.setArchived("transport", true).addSuggestedPreset(repeat, "Ride")
        }
        val pinned = (1..12).map { Preset(it.toString(), "Item $it", 100) }
        val full = Catalog(presets = pinned, pins = pinned.map { it.id })
        val library = full.addSuggestedPreset(repeat, "Ride")
        library.validate()
        assertEquals(full.pins, library.pins)
        assertEquals(13, library.presets.size)
    }
}
