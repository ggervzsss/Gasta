package com.ggervzsss.gasta.ledger

import java.time.DayOfWeek
import java.time.LocalDate

data class UnusualPurchase(
    val category: String, val date: LocalDate, val cents: Long, val median: Long, val examples: Int,
)

data class RepeatedExpense(
    val note: String, val cents: Long, val days: Int, val category: String? = null,
    val weekly: DayOfWeek? = null, val weekdays: Boolean = false,
    val window: Int = 28,
)

/** Summarize plain purchases during the existing eight-week scan. Keep no receipt IDs. */
internal class PurchasePatterns(private val today: LocalDate, private val catalog: Catalog) {
    private data class Key(val note: String, val category: String?)
    private class Routine(var note: String, var at: Long, var latest: Long) {
        val days = mutableMapOf<Long, MutableSet<LocalDate>>()
    }

    private val routines = mutableMapOf<Key, Routine>()
    private val samples = mutableMapOf<String, CategorySample>()

    fun add(row: Posted, day: LocalDate) {
        val buy = row.entry.action as? Purchase ?: return
        if (!buy.plainPayment || buy.groupShare != null || buy.noteCredit != 0L ||
            buy.cents != row.effect.spending || catalog.isArchived(buy.category)) return
        val id = buy.category
        if (id != null && (samples.size < 128 || id in samples)) {
            samples.getOrPut(id) { CategorySample() }.add(day, buy.cents, today)
        }

        val note = row.entry.note.trim()
        if (buy.preset != null || note.length !in 1..100 || day <= today.minusDays(56)) return
        val key = Key(note.lowercase(), id)
        if (routines.size >= 256 && key !in routines) return
        val routine = routines.getOrPut(key) { Routine(note, row.entry.at, buy.cents) }
        if (row.entry.at > routine.at) {
            routine.at = row.entry.at
            routine.latest = buy.cents
            routine.note = note
        }
        // Varying prices are poor candidates for a fixed-amount shortcut.
        if (routine.days.size < 8 || buy.cents in routine.days) {
            routine.days.getOrPut(buy.cents) { mutableSetOf() }.add(day)
        }
    }

    fun recurring(): RepeatedExpense? = routines.mapNotNull { (key, routine) ->
        val days = routine.days[routine.latest] ?: return@mapNotNull null
        if (days.size < 4 || days.none { it > today.minusWeeks(1) } ||
            catalog.hasPreset(routine.note, routine.latest)) return@mapNotNull null
        val recent = days.filter { it > today.minusDays(28) }
        val weekday = days.first().dayOfWeek
        val weekly = days.all { it.dayOfWeek == weekday }
        // Allow missed weeks for a weekly habit. Otherwise require four days this month.
        if (!weekly && recent.size < 4) return@mapNotNull null
        val weekdays = !weekly && recent.size >= 6 && recent.all { it.dayOfWeek.value <= 5 }
        RepeatedExpense(routine.note, routine.latest, if (weekly) days.size else recent.size,
            key.category, weekday.takeIf { weekly }, weekdays, if (weekly) 56 else 28)
    }.maxWithOrNull(compareBy<RepeatedExpense> { it.days * 56 / it.window }
        .thenBy { routines.getValue(Key(it.note.lowercase(), it.category)).at }.thenBy { it.note })

    fun unusual(): UnusualPurchase? = samples.mapNotNull { (id, sample) -> sample.find(id) }
        .maxByOrNull { it.cents - it.median }
}

/** Compare the last seven budget dates (including today) with the preceding seven weeks. */
private class CategorySample {
    private val amounts = mutableListOf<Long>()
    private val dates = mutableSetOf<LocalDate>()
    private var largest = 0L
    private var largestDay: LocalDate? = null

    fun add(day: LocalDate, cents: Long, today: LocalDate) {
        if (day > today.minusWeeks(1)) {
            if (cents > largest || cents == largest && day > (largestDay ?: LocalDate.MIN)) {
                largest = cents
                largestDay = day
            }
        } else if (day > today.minusWeeks(8) && amounts.size <= 128) {
            amounts.add(cents)
            dates.add(day)
        }
    }

    fun find(id: String): UnusualPurchase? {
        val date = largestDay ?: return null
        // Skip oversized samples rather than estimating from a biased partial page.
        if (amounts.size !in 8..128 || dates.size < 4) return null
        val sorted = amounts.sorted()
        val middle = sorted.median()
        val upper = sorted[sorted.size * 3 / 4]
        // A material gap above the median and at least twice the upper quartile.
        if (largest - middle < 10000L || largest / 2 < upper) return null
        return UnusualPurchase(id, date, largest, middle, amounts.size)
    }
}
