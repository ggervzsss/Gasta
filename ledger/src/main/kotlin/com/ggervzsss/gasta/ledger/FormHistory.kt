package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.pow

/** Serialized action names. Filter before limiting so frequent purchases cannot crowd out other forms. */
enum class HistoryKind(val tag: String) {
    Expense("buy"), Transfer("move"), Adjustment("external"), Opening("start"),
    LoanEntry("loan"), Repayment("repay"), Reserve("hold"), GroupExpense("groupBuy")
}

internal data class Observation<T>(val day: LocalDate, val value: T, val weight: Double = 1.0)

/** Each date gets at most one vote per candidate. Blanks and conflicting choices still count. */
internal fun <T> List<Observation<T>>.ranked(
    today: LocalDate, support: Int = 2, share: Double = 0.0, window: Int = 90,
): List<T> {
    val days = filter { it.day <= today && it.day > today.minusDays(window.toLong()) }
        .groupBy { it.day }
    val scores = mutableMapOf<T, Double>()
    val counts = mutableMapOf<T, Int>()
    var total = 0.0
    for ((day, records) in days) {
        val decay = 0.5.pow((today.toEpochDay() - day.toEpochDay()) / 14.0)
        for ((candidate, matches) in records.groupBy { it.value }) {
            val weight = decay * matches.maxOf { it.weight }
            total += weight
            scores[candidate] = (scores[candidate] ?: 0.0) + weight
            counts[candidate] = (counts[candidate] ?: 0) + 1
        }
    }
    return scores.keys.filter { counts.getValue(it) >= support && scores.getValue(it) >= share * total }
        .sortedByDescending { scores.getValue(it) }
}

private val monthDay = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)
private val dated = Regex("(?i)^(January|February|March|April|May|June|July|August|September|October|November|December) [0-9]")
private val generated = Regex("(?i)^(manual (deposit|withdrawal)|budget (increased|decreased|transferred)|base budget top-up|transfer:|loan (taken|repayment):|classic reconciliation)")
private val purpose = Regex("[\\p{L} ]{2,60}")

// Only substitute an explicit date matching the source budget day. Never advance a date range.
private fun Entry.descriptionFor(target: LocalDate): String? {
    val text = note.trim()
    if (text.length !in 2..160 || generated.containsMatchIn(text) || '₱' in text) return null
    if (!dated.containsMatchIn(text)) return text
    val prefix = LocalDate.parse(day).format(monthDay) + " "
    if (!text.startsWith(prefix, ignoreCase = true)) return null
    val rest = text.drop(prefix.length)
    return if (purpose.matches(rest)) target.format(monthDay) + " " + rest else null
}

internal fun List<Observation<String?>>.completions(
    today: LocalDate, input: String, limit: Int = 3, share: Double = 0.0, support: Int = 2,
): List<String> {
    return rankedCompletions(today, share, support)(input, limit)
}

internal fun List<Observation<String?>>.rankedCompletions(
    today: LocalDate, share: Double = 0.0, support: Int = 2,
): (String, Int) -> List<String> {
    val spelling = mutableMapOf<String, String>()
    val ranked = map {
        val key = it.value?.noteKey()
        if (key != null) spelling.putIfAbsent(key, it.value)
        Observation(it.day, key, it.weight)
    }.ranked(today, support, share).filterNotNull()
    return { input, limit ->
        val prefix = input.noteKey()
        ranked.asSequence().filter { it.startsWith(prefix) && it != prefix }
            .take(limit).map { spelling.getValue(it) }.toList()
    }
}

// Keep only the most recent context so typing cannot grow the cache.
private class PrefixRank<K>(val today: LocalDate) {
    private var last: Pair<K, (String, Int) -> List<String>>? = null

    fun filter(key: K, prefix: String, rows: () -> List<Observation<String?>>): List<String> {
        val rank = last?.takeIf { it.first == key }?.second
            ?: rows().rankedCompletions(today).also { last = key to it }
        return rank(prefix, 3)
    }
}

/** One immutable, newest-first sample per editor, shared by its fields. */
class FormHistory(rows: List<Posted>, at: Instant) {
    private val today = budgetDay(at)
    private val first = today.minusDays(89).toString()
    private val postings = rows.filter { it.entry.at < at.toEpochMilli() && it.entry.day >= first }
    private val entries = postings.map { it.entry }.sortedByDescending { it.at }

    fun movements(source: String?, destination: String?, kind: FlowKind? = null): MovementHistory {
        val sameSource = entries.filter {
            val move = it.action as? Move
            move != null && move.sources.keys.singleOrNull() == source && source != null
        }
        val matching = if (kind == null) sameSource.filter { (it.action as Move).destination == destination }
        else entries.filter {
            val change = it.action as? External
            change != null && change.account == source && change.kind == kind && change.contributor == null
        }
        val to = if (kind == null) sameSource.map {
            Observation(LocalDate.parse(it.day), (it.action as Move).destination)
        }.ranked(today, 3, .7, 28).firstOrNull() else null
        return MovementHistory(today, to, matching, kind == FlowKind.Deposit || kind == FlowKind.Withdrawal)
    }

    fun usualOpening(): Long? {
        val openings = entries.mapNotNull {
            val opening = it.action as? Start ?: return@mapNotNull null
            Observation(LocalDate.parse(it.day), opening.fresh.takeIf { opening.sources.isEmpty() })
        }
        // A break in the routine suppresses the hint immediately, including carry-only days.
        return openings.ranked(today, 3, .70, 10).firstOrNull()?.takeIf {
            it > 0 && it == openings.first().value
        }
    }

    fun reservedPresets() = entries.mapNotNull {
        val preset = (it.action as? Hold)?.preset ?: return@mapNotNull null
        Observation(LocalDate.parse(it.day), preset)
    }.ranked(today, window = 56).take(2)

    private val names = PrefixRank<Direction>(today)
    private val purposes = PrefixRank<Pair<Direction, String>>(today)
    private val groups = PrefixRank<String>(today)

    fun loanNames(direction: Direction, prefix: String) =
        names.filter(direction, prefix) {
            entries.mapNotNull {
                val loan = it.action as? Loan ?: return@mapNotNull null
                if (loan.direction != direction) return@mapNotNull null
                Observation<String?>(LocalDate.parse(it.day), loan.person.trim())
            }
        }

    fun loanPurposes(direction: Direction, person: String, prefix: String) =
        purposes.filter(direction to person, prefix) {
            entries.mapNotNull {
                val loan = it.action as? Loan ?: return@mapNotNull null
                if (loan.direction != direction || person.isNotBlank() && personKey(person) != personKey(loan.person))
                    return@mapNotNull null
                Observation(LocalDate.parse(it.day), it.descriptionFor(today))
            }
        }

    fun groupDescriptions(group: String, prefix: String) =
        groups.filter(group, prefix) {
            entries.mapNotNull {
                val buy = it.action as? GroupBuy ?: return@mapNotNull null
                if (buy.group != group) return@mapNotNull null
                Observation<String?>(LocalDate.parse(it.day), buy.label.trim().takeIf { s -> s.length in 2..160 })
            }
        }

    fun repaymentAccount(incoming: Boolean) = postings.mapNotNull {
        val payment = it.entry.action as? Repay ?: return@mapNotNull null
        val id = payment.account ?: return@mapNotNull null
        if (payment.link != null || (it.effect.changes[id] ?: 0L) == 0L ||
            (it.effect.changes.getValue(id) > 0) != incoming) return@mapNotNull null
        Observation(LocalDate.parse(it.entry.day), id)
    }.ranked(today, 3, .75).firstOrNull()
}

class MovementHistory internal constructor(
    private val today: LocalDate, val destination: String?, entries: List<Entry>, private val bankActivity: Boolean,
) {
    private data class Sample(val day: LocalDate, val amount: Long, val label: String?)
    private val samples = entries.map {
        val amount = when (val a = it.action) {
            is Move -> a.sources.values.single()
            is External -> a.cents
            else -> error("Expected a movement")
        }
        Sample(LocalDate.parse(it.day), amount, it.descriptionFor(today))
    }
    private val votes = samples.map { Observation(it.day, it.amount) }
    val amounts = votes.ranked(today, window = 28).take(3)
    // A lone eligible shortcut can still be a weak choice among many one-off amounts.
    val usualAmount = votes.ranked(today, 3, .70, 28).firstOrNull()

    fun recurringDays(amount: Long): Int = samples.filter {
        it.day > today.minusDays(28) && it.amount == amount
    }.distinctBy { it.day }.size

    private val typed = PrefixRank<Long?>(today)

    private fun options(amount: Long?, typing: Boolean): List<Observation<String?>> {
        // Do not suggest a small reward description on a much larger deposit, or vice versa.
        return samples.filter {
            typing || (it.day > today.minusDays(28) && (!bankActivity || amount == null ||
                maxOf(amount, it.amount) / 10 < minOf(amount, it.amount)))
        }.map {
            val weight = when {
                amount == null -> 1.0
                amount == it.amount -> 3.0
                amount / 100 == it.amount / 100 -> 1.5
                else -> 1.0
            }
            Observation(it.day, it.label, weight)
        }
    }

    fun notes(amount: Long?, prefix: String): List<String> {
        if (prefix.isNotBlank()) return typed.filter(amount, prefix) { options(amount, true) }
        val options = options(amount, false)
        val strong = options.completions(today, "", 1, .70, 3)
        if (strong.isNotEmpty() || amount == null) return strong
        // Offer alternatives for familiar descriptions on accounts with variable deposits.
        return options.completions(today, "", 2, .18)
    }
}
