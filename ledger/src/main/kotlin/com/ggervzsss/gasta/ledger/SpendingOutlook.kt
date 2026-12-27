package com.ggervzsss.gasta.ledger

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Compare completed, fully tracked weeks only. Today's partial total is never a decline. */
data class WeeklyChange(val recent: Long, val usual: Long, val weeks: Int) {
    val difference get() = recent - usual
}

data class WeeklyReceipts(val recent: Long, val usual: Long)

data class SpendingOutlook(
    val today: LocalDate,
    val todaySpent: Long,
    val matchingDays: Int,
    val remainingToday: Long?,
    val typical: Map<DayOfWeek, Long>,
    val weeklyChange: WeeklyChange?,
    val repeat: RepeatedExpense?,
    private val weekSpent: Long?,
    private val monthSpent: Long?,
    val weeklyReceipts: WeeklyReceipts?,
    val unusual: UnusualPurchase?,
) {
    val weekEstimate get() = weekSpent?.let { estimate(it, ReportUnit.Week.move(today, 1).minusDays(1)) }
    val monthEstimate get() = monthSpent?.let { estimate(it, ReportUnit.Month.move(today, 1).minusDays(1)) }

    /** Add only the unobserved part of today, then whole days through the selected period. */
    fun estimate(spent: Long, end: LocalDate): Long? {
        if (end < today || end > today.plusDays(31)) return null
        var total = spent
        var day = today
        while (day <= end) {
            val expected = (if (day == today) remainingToday else typical[day.dayOfWeek]) ?: return null
            if (Long.MAX_VALUE - total < expected) return null
            total += expected
            day = day.plusDays(1)
        }
        return total
    }
}

/** Eight complete weeks plus today. Retain daily sums, not a second ledger or a list of receipts. */
class SpendingOutlookBuilder(private val now: Instant, catalog: Catalog) {
    private val today = budgetDay(now)
    val period = Period(today.minusWeeks(8).toString(), today.toString())

    private class Day(var spent: Long = 0, var later: Long = 0, var receipts: Long = 0)
    private val tracked = mutableMapOf<LocalDate, Day>()
    private val patterns = PurchasePatterns(today, catalog)

    fun add(row: Posted) {
        val day = LocalDate.parse(row.entry.day)
        val ago = today.toEpochDay() - day.toEpochDay()
        if (ago !in 0..56 || row.entry.at > now.toEpochMilli()) return
        // Same tracked-day definition as Analytics. A transfer-only date is not a zero.
        val amount = row.effect.spending
        if (amount == 0L && row.entry.action !is Start) return
        val totals = tracked.getOrPut(day) { Day() }
        totals.spent = Math.addExact(totals.spent, amount)
        // A 1 AM purchase still belongs to the previous Manila budget day.
        if (ago > 0 && row.entry.at > now.minus(ago, ChronoUnit.DAYS).toEpochMilli()) {
            totals.later = Math.addExact(totals.later, amount)
        }
        if (amount > 0L) {
            totals.receipts++
            patterns.add(row, day)
        }
    }

    private data class Week(val total: Long, val receipts: Long)

    private fun week(first: LocalDate): Week? {
        var total = 0L
        var receipts = 0L
        for (offset in 0L..6L) {
            val day = tracked[first.plusDays(offset)] ?: return null
            if (Long.MAX_VALUE - total < day.spent) return null
            total += day.spent
            receipts += day.receipts
        }
        return Week(total, receipts)
    }

    private fun comparison(): Pair<WeeklyChange, WeeklyReceipts>? {
        val recent = week(today.minusWeeks(1)) ?: return null
        val baseline = (2L..8L).mapNotNull { week(today.minusWeeks(it)) }
        if (baseline.size < 3) return null
        val usual = baseline.map { it.total }.median()
        if (usual == 0L || abs(recent.total - usual) < maxOf(5000L, usual / 10)) return null
        return WeeklyChange(recent.total, usual, baseline.size) to
            WeeklyReceipts(recent.receipts, baseline.map { it.receipts }.median())
    }

    // Both estimates use the same receipt snapshot even when the selected report is historical.
    private fun spentSince(start: LocalDate): Long? {
        var total = 0L
        for ((date, day) in tracked) {
            if (date < start) continue
            if (Long.MAX_VALUE - total < day.spent) return null
            total += day.spent
        }
        return total
    }

    fun build(): SpendingOutlook {
        val groups = tracked.entries.filter { it.key < today }.groupBy { it.key.dayOfWeek }
            .filterValues { days -> days.size >= 3 && days.any { it.key >= today.minusWeeks(2) } }
        val same = groups[today.dayOfWeek]
        val weekly = comparison()
        return SpendingOutlook(today, tracked[today]?.spent ?: 0L, same?.size ?: 0,
            same?.map { it.value.later }?.median(),
            groups.mapValues { (_, days) -> days.map { it.value.spent }.median() },
            weekly?.first, patterns.recurring(),
            spentSince(ReportUnit.Week.first(today)), spentSince(ReportUnit.Month.first(today)),
            weekly?.second, patterns.unusual())
    }
}

internal fun List<Long>.median(): Long {
    val sorted = sorted()
    val low = sorted[(size - 1) / 2]
    val high = sorted[size / 2]
    // Round odd centavos up without summing two potentially large amounts.
    return high - (high - low) / 2
}

data class CategoryChange(val id: String, val difference: Long)

/** Use the very same before-refund category amounts as the receipt drill-down. */
fun Report.largestCategoryChange(previous: Report): CategoryChange? {
    val days = dayCount(AverageBasis.Calendar)
    if (days != previous.dayCount(AverageBasis.Calendar) || days < 4 ||
        dayCount() * 4 < days * 3 || previous.dayCount() * 4 < days * 3) return null
    return categories.mapNotNull { (key, amount) ->
        if (key !is SpendingCategory.Custom) return@mapNotNull null
        val before = previous.categories[key] ?: return@mapNotNull null
        val difference = amount - before
        if (abs(difference) < maxOf(5000L, before / 5)) null else CategoryChange(key.id, difference)
    }.maxByOrNull { abs(it.difference) }
}
