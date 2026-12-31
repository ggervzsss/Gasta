package com.ggervzsss.gasta.ledger

import java.time.Instant

private fun List<ExpenseExample>.matching(cents: Long, at: Instant, catalog: Catalog, category: String?) =
    filter { it.at < at.toEpochMilli() && it.cents == cents && (category == null || category == it.category) &&
        (it.category == null || catalog.category(it.category)?.archived == false) }

fun List<ExpenseExample>.completeNote(
    cents: Long, at: Instant, catalog: Catalog, category: String?, prefix: String,
): List<String> {
    return noteCompleter(cents, at, catalog, category)(prefix)
}

fun List<ExpenseExample>.noteCompleter(
    cents: Long, at: Instant, catalog: Catalog, category: String?,
): (String) -> List<String> {
    val day = budgetDay(at)
    val hour = at.atZone(MANILA).hour
    val rank by lazy {
        matching(cents, at, catalog, category).map {
            val distance = kotlin.math.abs(it.hour - hour)
            val nearby = distance <= 2 || distance >= 22
            val similar = it.day.dayOfWeek == day.dayOfWeek
            Observation(it.day, it.note, (if (nearby) 3.0 else 1.0) * (if (similar) 2.0 else 1.0))
        }.rankedCompletions(day)
    }
    return { prefix -> if (prefix.isBlank()) emptyList() else rank(prefix, 3) }
}

fun List<ExpenseExample>.suggestAccount(
    cents: Long, at: Instant, position: Position, category: String?, note: String,
): String? {
    if (category == null && note.isBlank()) return null
    val key = note.noteKey()
    val id = matching(cents, at, position.catalog, category)
        .filter { key.isEmpty() || it.key == key }
        .map { Observation(it.day, if (it.simple) it.source else null) }
        .ranked(budgetDay(at), 3, .80, 56).firstOrNull() ?: return null
    val account = position.accounts[id] ?: return null
    return id.takeIf { !account.archived && position.spendable(id) >= cents }
}
