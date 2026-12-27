package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

/** Short-lived observations from effective receipts, never audit records or drafts. */
class ExpenseExample private constructor(
    val cents: Long,
    val at: Long,
    val day: LocalDate,
    val hour: Int,
    val note: String?,
    val category: String?,
    val source: String?,
) {
    companion object {
        fun from(row: Posted): ExpenseExample? {
            val entry = row.entry
            val buy = entry.action as? Purchase ?: return null
            // Linked entries can carry generated descriptions from another feature.
            if (buy.billCycle != null || buy.groupShare != null || buy.noteCredit != 0L) return null
            return ExpenseExample(
                buy.cents, entry.at, LocalDate.parse(entry.day), Instant.ofEpochMilli(entry.at).atZone(MANILA).hour,
                entry.note.takeIf { it.length <= 160 }?.trim()?.takeIf { it.isNotEmpty() },
                buy.category, buy.sources.keys.singleOrNull(),
            )
        }
    }
}

data class ExpenseSuggestions(
    val notes: List<String> = emptyList(),
    val bestNote: String? = null,
    val category: Category? = null,
    val offerBoth: Boolean = false,
)

private data class Pairing(val note: String, val category: String)

private class Votes<K : Any> {
    private class Candidate(val original: String) {
        val days = mutableSetOf<LocalDate>()
        var score = 0.0
        var exact = false
    }

    private val candidates = mutableMapOf<K, Candidate>()
    private var total = 0.0

    fun add(key: K?, value: String?, day: LocalDate, weight: Double, exact: Boolean) {
        // A blank or a one-off also counts against confidence in the leading choice.
        total += weight
        if (key == null || value == null) return
        val candidate = candidates.getOrPut(key) { Candidate(value) }
        candidate.days.add(day)
        candidate.score += weight
        candidate.exact = candidate.exact || exact
    }

    private fun Candidate.supported() = days.size >= (if (exact) 2 else 3)

    private val ranked by lazy(LazyThreadSafetyMode.NONE) {
        candidates.values.filter { it.supported() && it.score >= total * .12 }.sortedByDescending { it.score }
    }

    fun confident(key: K) = candidates[key]?.let { it.supported() && it.score >= total * .75 } == true

    fun best() = ranked.firstOrNull()?.takeIf { it.score >= total * .65 }?.original
    fun choices() = ranked.take(3).map { it.original }
}

/** The matching amount is the receipt total the user types, even when part was lent. */
fun List<ExpenseExample>.suggestExpense(
    cents: Long, at: Instant, catalog: Catalog, category: String?, note: String, source: String?,
): ExpenseSuggestions {
    if (cents <= 0 || (category != null && note.isNotBlank())) return ExpenseSuggestions()
    val day = budgetDay(at)
    val hour = at.atZone(MANILA).hour
    val time = at.toEpochMilli()
    val entered = note.trim()
    val notes = Votes<String>()
    val categories = Votes<String>()
    val pairs = Votes<Pairing>()
    val valid = catalog.categories.filterNot { it.archived }.mapTo(mutableSetOf()) { it.id }
    for (item in this) {
        if (item.at > time || item.category != null && item.category !in valid) continue
        if (category != null && category != item.category) continue
        val age = day.toEpochDay() - item.day.toEpochDay()
        if (age !in 0..89) continue
        val difference = abs(item.cents - cents)
        if (difference > min(cents / 5, 2000L)) continue
        val exact = difference == 0L
        val distance = abs(hour - item.hour)
        // Distinguish routines that share a fare. Keep adjacent hours close across midnight.
        val proximity = when (min(distance, 24 - distance)) {
            0 -> 12.0
            1 -> 6.0
            2 -> 3.0
            else -> 1.0
        }
        val weekday = when {
            item.day.dayOfWeek == day.dayOfWeek -> 4.0
            (item.day.dayOfWeek.value <= 5) == (day.dayOfWeek.value <= 5) -> 3.0
            else -> 1.0
        }
        // Let a replacement routine overtake an old one without discarding nearby fares.
        val amount = if (exact) 1.0 else .36 - difference.toDouble() / cents
        var weight = .5.pow(age / 12.0) * amount * proximity * weekday
        if (source != null && source == item.source) weight *= 1.25
        if (entered.isEmpty()) {
            val key = item.note?.lowercase()
            notes.add(key, item.note, item.day, weight, exact)
            if (category == null) {
                val pair = if (key != null && item.category != null) Pairing(key, item.category) else null
                pairs.add(pair, item.note, item.day, weight, exact)
            }
        }
        if (category == null && (entered.isEmpty() || entered.equals(item.note, ignoreCase = true))) {
            categories.add(item.category, item.category, item.day, weight, exact)
        }
    }
    val best = notes.best()
    val kind = catalog.category(categories.best())
    // Independent majorities do not guarantee that the two values usually occur together.
    val both = best != null && kind != null && pairs.confident(Pairing(best.lowercase(), kind.id))
    return ExpenseSuggestions(notes.choices(), best, kind, both)
}
