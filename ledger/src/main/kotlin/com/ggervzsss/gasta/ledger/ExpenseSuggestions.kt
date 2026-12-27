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
)

private class Votes {
    private class Candidate(val original: String) {
        val days = mutableSetOf<LocalDate>()
        var score = 0.0
        var exact = false
    }

    private val candidates = mutableMapOf<String, Candidate>()
    private var total = 0.0

    fun add(key: String?, value: String?, day: LocalDate, weight: Double, exact: Boolean) {
        // A blank or a one-off also counts against confidence in the leading choice.
        total += weight
        if (key == null || value == null) return
        val candidate = candidates.getOrPut(key) { Candidate(value) }
        candidate.days.add(day)
        candidate.score += weight
        candidate.exact = candidate.exact || exact
    }

    private fun ranked() = candidates.values.filter {
        it.days.size >= (if (it.exact) 2 else 3) && it.score >= total * .20
    }.sortedByDescending { it.score }

    fun best() = ranked().firstOrNull()?.takeIf { it.score >= total * .60 }?.original
    fun choices() = ranked().take(3).map { it.original }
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
    val notes = Votes()
    val categories = Votes()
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
        // Decay by half every three weeks. Keep nearby fares weaker than exact matches.
        var weight = .5.pow(age / 21.0) * (if (exact) 1.0 else .36 - difference.toDouble() / cents)
        if (min(distance, 24 - distance) <= 2) weight *= 2.0
        if (item.day.dayOfWeek == day.dayOfWeek) weight *= 1.5
        if (source != null && source == item.source) weight *= 1.25
        if (entered.isEmpty()) notes.add(item.note?.lowercase(), item.note, item.day, weight, exact)
        if (category == null && (entered.isEmpty() || entered.equals(item.note, ignoreCase = true))) {
            categories.add(item.category, item.category, item.day, weight, exact)
        }
    }
    return ExpenseSuggestions(notes.choices(), notes.best(), catalog.category(categories.best()))
}
