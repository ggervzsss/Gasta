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
    allocations: Map<String, Long>,
    note: String = "",
): Command {
    val day = budgetDay(start).toString()
    require(day < today && budgetDay(now).toString() == today) { "Choose a closed budget day." }
    require(amount >= 0 && (amount > 0 || source == null))
    require(source != CASH) { "Choose an account or new cash." }
    require(position.pending.keys.none { it < day }) {
        "Assign the older leftover before recording this budget."
    }
    val later = cursor.lastStart?.let { it > day } == true
    require(allocations.values.all { it > 0 })
    require(if (later) allocations.values.total() == amount else allocations.isEmpty()) {
        "Assign the entire extra balance to savings or today's budget."
    }
    require(CASH !in allocations || active) { "Start today's budget before adding cash to it." }
    val opening = if (source == null) Start(amount) else Start(0,mapOf(source to amount))
    val actions = listOf(Entry(opening,start.toEpochMilli(),zone.id,note = note.trim())) +
        allocations.map { (id, cents) -> Entry(Claim(day,id,cents),now.toEpochMilli(),zone.id) }
    return command(add = actions, reason = "Record missed opening")
}
