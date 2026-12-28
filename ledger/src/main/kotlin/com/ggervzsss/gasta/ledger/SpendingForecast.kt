package com.ggervzsss.gasta.ledger

import java.time.LocalDate

/** Only completed budget dates enter the forecast. A tracked zero is an observation. */
internal class SpendingForecast(
    private val today: LocalDate,
    private val history: Map<LocalDate, Day>,
) {
    class Day(var spent: Long = 0, var later: Long = 0, var receipts: Long = 0, var opening: Long = 0)

    private val groups = history.entries.groupBy { it.key.dayOfWeek }
        .filterValues { days -> days.size >= 3 && days.any { it.key >= today.minusWeeks(2) } }
    val typical = groups.mapValues { (_, days) -> days.map { it.value.spent }.median() }
    private val matching = groups[today.dayOfWeek].orEmpty().map { it.value.later }.sorted()
    val matchingDays get() = matching.size
    val usualRange = if (matchingDays >= 5) matching[1]..matching[matching.lastIndex - 1] else null

    fun remainingToday(): Long? {
        if (matching.isEmpty()) return null
        val middle = matching.median()
        val bounds = usualRange ?: return middle
        // A quiet or expensive Friday can skew a small sample. Borrow strength from
        // weekdays or weekends, but never extrapolate beyond the inner observations.
        val weekend = today.dayOfWeek.value > 5
        val similar = history.filterKeys { (it.dayOfWeek.value > 5) == weekend }.values
        if (similar.size < matchingDays + 3) return middle
        return listOf(middle, similar.map { it.later }.median().coerceIn(bounds)).median()
    }

    /** A large opening is a signal only if comparable days actually cost more. */
    fun budgetIncrease(current: Day?, remaining: Long): Long {
        if (current == null || current.opening <= current.spent) return 0
        val openings = history.values.map { it.opening }.filter { it > 0 }
        if (openings.size < 14) return 0
        val usual = openings.median()
        // At least 1.5 times the median, without multiplying large centavo values.
        fun large(amount: Long) = amount - usual >= usual - usual / 2
        if (!large(current.opening)) return 0
        val similar = history.values.filter { large(it.opening) }
        if (similar.size < 3) return 0
        val normalDay = history.values.map { it.spent }.median()
        val largerDay = similar.map { it.spent }.median()
        if (largerDay <= normalDay) return 0

        // Never project the whole budget just because it was made available.
        // Respect both recorded spending and the time left before the rollover.
        val available = minOf(current.opening, largerDay) - current.spent
        val expected = minOf(available, similar.map { it.later }.median())
        if (expected <= remaining) return 0
        return minOf(normalDay, current.opening - usual, expected - remaining)
    }

    // Each seven-day sample ends before today. Start the projection on
    // tomorrow's weekday and wrap back to the first day for the full total.
    // Keeping the same weeks at every horizon prevents a longer estimate shrinking.
    private val weeks = (1L..8L).mapNotNull { age ->
        val start = today.minusWeeks(age)
        val sums = LongArray(8)
        for (i in 1..7) {
            val day = history[start.plusDays(i % 7L)] ?: return@mapNotNull null
            if (Long.MAX_VALUE - sums[i - 1] < day.spent) return@mapNotNull null
            sums[i] = sums[i - 1] + day.spent
        }
        sums
    }

    val completeWeeks get() = weeks.size

    /** Index n gives the estimate for the next n whole days, excluding today. */
    fun futureTotals(): List<Long> = if (completeWeeks < 3) emptyList() else
        (0..7).map { length -> weeks.map { it[length] }.typicalTotal() }
}

private fun List<Long>.typicalTotal(): Long {
    if (size < 5) return median()
    // Exclude one high and one low total. Divide first so adding large
    // amounts cannot overflow, then round the pooled remainder once.
    val middle = sorted().subList(1, size - 1)
    val n = middle.size.toLong()
    return middle.sumOf { it / n } + (middle.sumOf { it % n } + n / 2) / n
}
