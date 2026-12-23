package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.ZoneId

/** Record an omitted opening and any leftover already assigned after it as one correction. */
fun Dashboard.missedOpening(
    start: Instant,
    zone: ZoneId,
    now: Instant,
    amount: Long,
    source: String?,
    note: String = "",
): Command {
    val day = budgetDay(start).toString()
    require(day < today && budgetDay(now).toString() == today) { "Choose a closed budget day." }
    require(amount >= 0 && (amount > 0 || source == null))
    require(source != CASH) { "Choose an account or new cash." }
    require(position.pending.keys.none { it < day }) {
        "Start today’s budget to carry over the earlier balance first."
    }
    val later = cursor.lastStart?.let { it > day } == true
    require(!later || amount == 0L || active) { "Start today’s budget to receive the carry-over first." }
    val opening = if (source == null) Start(amount) else Start(0,mapOf(source to amount))
    val actions = buildList {
        add(Entry(opening, start.toEpochMilli(), zone.id, note = note.trim()))
        if (later && amount > 0) add(Entry(Claim(day, CASH, amount), now.toEpochMilli(), zone.id))
    }
    return command(add = actions, reason = "Record missed opening")
}
