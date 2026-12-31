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
    internal val simple: Boolean,
) {
    // Compare formatting variants without rewriting receipts or reversing a route.
    internal val key = note?.noteKey()

    companion object {
        fun from(row: Posted): ExpenseExample? {
            val entry = row.entry
            val buy = entry.action as? Purchase ?: return null
            // Linked entries can carry generated descriptions from another feature.
            if (buy.held != null || buy.billCycle != null || buy.groupShare != null || buy.noteCredit != 0L) return null
            return ExpenseExample(
                buy.cents, entry.at, LocalDate.parse(entry.day), Instant.ofEpochMilli(entry.at).atZone(MANILA).hour,
                entry.note.takeIf { it.length <= 160 }?.trim()?.takeIf { it.isNotEmpty() },
                buy.category, buy.sources.keys.singleOrNull(), buy.plainPayment,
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

private val spaces = Regex("\\s+")
private val separator = Regex(" *[-–—] *")
internal fun String.noteKey() = trim().lowercase().replace(spaces, " ").replace(separator, "-")

private data class Pairing(val note: String, val category: String)

private class Votes<K : Any> {
    private class Candidate(val original: String) {
        val days = mutableSetOf<LocalDate>()
        val nearby = mutableSetOf<LocalDate>()
        val exactNearby = mutableSetOf<LocalDate>()
        var score = 0.0
        var exact = false
        val supported get() = days.size >= (if (exact) 2 else 3)

        fun familiar() = exactNearby.size >= 2 || nearby.size >= 3
    }

    private val candidates = mutableMapOf<K, Candidate>()
    private var total = 0.0

    fun add(key: K?, value: String?, day: LocalDate, weight: Double, exact: Boolean, near: Boolean) {
        // Blanks and one-offs count against confidence in the leading choice.
        total += weight
        if (key == null || value == null) return
        val candidate = candidates.getOrPut(key) { Candidate(value) }
        candidate.days.add(day)
        candidate.score += weight
        candidate.exact = candidate.exact || exact
        if (near) {
            candidate.nearby.add(day)
            if (exact) candidate.exactNearby.add(day)
        }
    }

    private val ranked by lazy(LazyThreadSafetyMode.NONE) {
        candidates.values.filter { it.supported && it.score >= total * .05 }.sortedByDescending { it.score }
    }

    fun choices() = ranked.take(3).map { it.original }

    fun note(knownCategory: Boolean) = ranked.firstOrNull()?.takeIf {
        val threshold = when {
            it.exactNearby.size < 2 -> .90
            candidates.size <= 2 -> .65
            else -> .70
        }
        // An explicit category can disambiguate the note even at an unusual hour.
        val selected = knownCategory && it.exact && it.score == total
        selected || (it.familiar() && it.score >= total * threshold)
    }?.original

    fun category(knownNote: Boolean) = ranked.firstOrNull()?.takeIf {
        val threshold = when {
            knownNote -> .65
            it.exact -> .64
            else -> .90
        }
        it.score >= total * threshold
    }?.original

    fun confident(key: K) = candidates[key]?.let {
        // Two dates suffice only when there is no competing evidence.
        val strong = it.exactNearby.size >= 3 && it.score >= total * .85
        strong || (it.familiar() && it.score == total)
    } == true
}

/** Equal timestamps cannot establish the order of two purchases. */
private fun List<ExpenseExample>.precedingNote(index: Int, day: LocalDate): String? {
    val previous = getOrNull(index) ?: return null
    if (previous.at == getOrNull(index - 1)?.at || previous.at == getOrNull(index + 1)?.at) return null
    return previous.key.takeIf { previous.day >= day.minusDays(1) }
}

/** The matching amount is the receipt total the user types, even when part was lent. */
fun List<ExpenseExample>.suggestExpense(
    cents: Long, at: Instant, catalog: Catalog, category: String?, note: String, source: String?,
): ExpenseSuggestions = ExpenseHistory(this, at, catalog).suggestExpense(cents, category, note, source)

/** The editor owns this sample until the ledger, catalog or expense time changes. */
class ExpenseHistory(val examples: List<ExpenseExample>, at: Instant, private val catalog: Catalog) {
    private val day = budgetDay(at)
    private val hour = at.atZone(MANILA).hour
    private val history: List<ExpenseExample>

    init {
        val time = at.toEpochMilli()
        val valid = catalog.categories.filterNot { it.archived }.mapTo(mutableSetOf()) { it.id }
        // The editor reads newest first. Exclude future purchases before using a predecessor.
        val first = day.minusDays(89)
        history = examples.filter {
            it.at < time && it.day in first..day &&
                (it.category == null || it.category in valid)
        }.sortedByDescending { it.at }
    }

    fun suggestExpense(cents: Long, category: String?, note: String, source: String?): ExpenseSuggestions {
        if (cents <= 0 || (category != null && note.isNotBlank())) return ExpenseSuggestions()
        val entered = note.trim().noteKey()
        val notes = Votes<String>()
        val categories = Votes<String>()
        val pairs = Votes<Pairing>()
        val last = history.precedingNote(0, day)
        for ((index, item) in history.withIndex()) {
            if (category != null && category != item.category) continue
            val age = day.toEpochDay() - item.day.toEpochDay()
            val difference = abs(item.cents - cents)
            if (difference > min(cents / 5, 2000L)) continue
            val exact = difference == 0L
            val distance = abs(hour - item.hour)
            // Distinguish routines that share a fare. Keep adjacent hours close across midnight.
            val hours = min(distance, 24 - distance)
            val proximity = when (hours) {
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
            val amount = if (exact) 1.0 else (.36 - difference.toDouble() / cents) * .25
            var weight = .5.pow(age / 12.0) * amount * proximity * weekday
            if (source != null && source == item.source) weight *= 1.25
            // A familiar previous purchase can distinguish successive legs of a trip.
            if (last != null && history.getOrNull(index - 1)?.at != item.at &&
                history.precedingNote(index + 1, item.day) == last) weight *= 4.0
            if (entered.isEmpty()) {
                val key = item.key
                notes.add(key, item.note, item.day, weight, exact, hours <= 2)
                if (category == null) {
                    val pair = if (key != null && item.category != null) Pairing(key, item.category) else null
                    pairs.add(pair, item.note, item.day, weight, exact, hours <= 2)
                }
            }
            if (category == null && (entered.isEmpty() || entered == item.key)) {
                categories.add(item.category, item.category, item.day, weight, exact, hours <= 2)
            }
        }
        val best = notes.note(category != null)
        val kind = catalog.category(categories.category(entered.isNotEmpty()))
        // Independent majorities do not guarantee that the two values usually occur together.
        val both = best != null && kind != null && pairs.confident(Pairing(best.noteKey(), kind.id))
        return ExpenseSuggestions(notes.choices(), best, kind, both)
    }
}
