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
    saveTo: String? = null,
    save: Long = 0,
    note: String = "",
): Command {
    require(!active) { "Review the current budget." }
    val pending = position.pending
    val remaining = pending.values.total()
    require(save in 0..remaining) { "The savings amount exceeds the leftover." }
    require(save == 0L || (saveTo != null && saveTo != CASH)) { "Select a savings account." }
    val actions = mutableListOf<Action>()
    val carry = mutableListOf<Claim>()
    var savings = save
    for ((day, amount) in pending.toSortedMap()) {
        val part = minOf(savings, amount)
        if (part > 0) actions.add(Claim(day, requireNotNull(saveTo), part))
        if (amount > part) carry.add(Claim(day, CASH, amount - part))
        savings -= part
    }
    actions += Start(fresh, sources)
    actions.addAll(carry)
    return command(add = actions.map { Entry(it, now.toEpochMilli(), zone.id, note = if (it is Start) note.trim() else "") })
}

data class PresetQuote(val purchase: Purchase, val after: Long, val confirm: Boolean)

fun Position.quote(preset: String, cents: Long, category: String?): PresetQuote {
    require(cents > 0)
    val match = reserves.entries.firstOrNull { it.value.preset == preset && it.value.cents > 0 }
    val protected = minOf(cents, match?.value?.cents ?: 0)
    val after = Math.subtractExact(available, cents - protected)
    val purchase = Purchase(cents, category = category, preset = preset, reserve = match?.key, reservedCents = protected)
    return PresetQuote(purchase, after, protected in 1 until cents)
}

/** Record only the savings that actually moved. No budget or carry is created by this command. */
fun Dashboard.saveLeftover(now: Instant, zone: ZoneId, destination: String, cents: Long): Command {
    require(!active && budgetDay(now).toString() == today) { "Review the current budget day." }
    require(position.accounts[destination]?.archived == false) { "Choose an active savings account." }
    require(cents in 1..position.pending.values.total()) { "Review the unassigned leftover." }
    var remaining = cents
    val entries = buildList {
        for ((day,balance) in position.pending.toSortedMap()) {
            if (remaining == 0L) break
            val amount = minOf(remaining,balance)
            add(Entry(Claim(day,destination,amount),now.toEpochMilli(),zone.id))
            remaining -= amount
        }
    }
    return command(add = entries)
}
