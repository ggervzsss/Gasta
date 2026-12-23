package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.ZoneId

/** Include all movements touching that budget, while leaving independently saved funds in place. */
fun budgetEntries(rows: List<Posted>, day: String): List<Posted> = rows.filter {
    it.entry.day == day && (CASH in it.effect.changes || when (it.entry.action) {
        is Start, is Hold, is Refill, is Release -> true
        else -> false
    })
}

fun Dashboard.setup(
    now: Instant,
    zone: ZoneId,
    fresh: Long,
    sources: Map<String, Long> = emptyMap(),
    note: String = "",
): Command {
    require(!active) { "Review the current budget." }
    val actions = buildList {
        add(Start(fresh, sources))
        position.pending.toSortedMap().forEach { (day, amount) -> add(Claim(day, CASH, amount)) }
    }
    return command(add = actions.map { Entry(it, now.toEpochMilli(), zone.id, note = if (it is Start) note.trim() else "") })
}

data class PresetQuote(val purchase: Purchase, val after: Long, val confirm: Boolean)

fun Position.quote(preset: String, cents: Long, category: String?): PresetQuote {
    require(cents > 0)
    val match = reserves.entries.firstOrNull { it.value.preset == preset && it.value.cents > 0 }
    return quoteCash(match?.key, preset, cents, category)
}
