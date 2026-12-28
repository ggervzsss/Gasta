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
    val usualRemaining: LongRange? = null,
    val completeWeeks: Int = 0,
    private val futureTotals: List<Long> = emptyList(),
    val budgetIncrease: Long = 0,
    val billsDue: Map<LocalDate, Long?> = emptyMap(),
) {
    val weekEstimate get() = weekSpent?.let { estimate(it, ReportUnit.Week.move(today, 1).minusDays(1)) }
    val monthEstimate get() = monthSpent?.let { estimate(it, ReportUnit.Month.move(today, 1).minusDays(1)) }

    /** Add only the unobserved part of today, then whole days through the selected period. */
    fun estimate(spent: Long, end: LocalDate): Long? {
        if (end < today || end > today.plusDays(31)) return null
        val remaining = remainingToday ?: return null
        if (spent < 0 || Long.MAX_VALUE - spent < remaining) return null
        var total = spent + remaining
        val days = (end.toEpochDay() - today.toEpochDay()).toInt()
        for (offset in 1..days) {
            // Keep the freshness requirement even with enough older complete weeks.
            val typicalDay = typical[today.dayOfWeek.plus(offset.toLong())] ?: return null
            val index = (offset - 1) % 7
            val usual = if (futureTotals.isEmpty()) typicalDay
                else futureTotals[index + 1] - futureTotals[index]
            val due = billsDue.getOrDefault(today.plusDays(offset.toLong()), 0L) ?: return null
            val expected = maxOf(usual, due)
            if (Long.MAX_VALUE - total < expected) return null
            total += expected
        }
        return total
    }
}

/** Eight complete weeks plus today. Retain daily sums, not a second ledger or a list of receipts. */
class SpendingOutlookBuilder(private val now: Instant, catalog: Catalog) {
    private val today = budgetDay(now)
    val period = Period(today.minusWeeks(8).toString(), today.toString())

    private val tracked = mutableMapOf<LocalDate, SpendingForecast.Day>()
    private val patterns = PurchasePatterns(today, catalog)

    fun add(row: Posted) {
        val day = LocalDate.parse(row.entry.day)
        val ago = today.toEpochDay() - day.toEpochDay()
        if (ago !in 0..56 || row.entry.at > now.toEpochMilli()) return
        // Same tracked-day definition as Analytics. A transfer-only date is not a zero.
        val amount = row.effect.spending
        if (amount == 0L && row.entry.action !is Start) return
        val totals = tracked.getOrPut(day) { SpendingForecast.Day() }
        // The posted cash credit includes both fresh money and funding accounts.
        if (row.entry.action is Start) totals.opening = row.effect.changes[CASH] ?: 0L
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

    fun build(bills: Collection<Bill> = emptyList()): SpendingOutlook {
        val forecast = SpendingForecast(today, tracked.filterKeys { it < today })
        val weekly = comparison()
        val due = bills.upcomingAmounts(now, today.plusDays(31))
        val usual = forecast.remainingToday()
        val increase = usual?.let { forecast.budgetIncrease(tracked[today], it) } ?: 0L
        val scheduled = due.getOrDefault(today, 0L)
        // A bill may already be reflected in the pattern or the larger budget.
        val remaining = if (usual == null || scheduled == null) null else maxOf(usual + increase, scheduled)
        return SpendingOutlook(today, tracked[today]?.spent ?: 0L, forecast.matchingDays,
            remaining, forecast.typical,
            weekly?.first, patterns.recurring(),
            spentSince(ReportUnit.Week.first(today)), spentSince(ReportUnit.Month.first(today)),
            weekly?.second, patterns.unusual(),
            forecast.usualRange, forecast.completeWeeks, forecast.futureTotals(),
            if (remaining == scheduled) 0L else increase, due)
    }
}

/** Only the next known unpaid cycle counts. An overflowing date invalidates
 * projections through that date without losing the shorter estimates. */
private fun Collection<Bill>.upcomingAmounts(now: Instant, through: LocalDate): Map<LocalDate, Long?> {
    val first = now.atZone(MANILA).toLocalDate() // Bills use calendar dates even before 4 AM.
    val amounts = mutableMapOf<LocalDate, Long?>()
    for (bill in this) {
        if (!bill.active) continue
        val amount = bill.amountDue ?: continue
        val date = LocalDate.parse(bill.due)
        if (date !in first..through) continue
        val subtotal = amounts.getOrDefault(date, 0L) ?: continue
        amounts[date] = if (amount > Long.MAX_VALUE - subtotal) null else subtotal + amount
    }
    return amounts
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
