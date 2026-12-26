package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.ZoneId

/** A signed change to the amount left by one day. Positive frees cash, negative consumes it. */
data class ClosedDayChange(
    val command: Command,
    val day: String,
    val delta: Long,
    val needed: Long,
    val allocate: Long,
    val nextDay: ClosedDayChange? = null,
) {
    /** Only change deposits the owner explicitly selects. */
    fun reviseClaims(claims: List<Entry>, reductions: Map<String, Long>): Command {
        require(needed > 0 && reductions.values.total() == needed) { "Assign the entire difference." }
        val byId = claims.associateBy { it.id }
        val remove = mutableListOf<String>()
        val edits = mutableListOf<Entry>()
        for ((id, cents) in reductions) {
            val row = requireNotNull(byId[id])
            val a = row.action as Claim
            require(a.fromDay == day && cents in 1..a.cents) { "Check the original allocation." }
            if (cents == a.cents) remove += id
            else edits += row.copy(action = a.copy(cents = a.cents - cents))
        }
        return command.copy(replace = command.replace + edits, remove = command.remove + remove,
            reason = "Correct entry and recorded leftover")
    }

    /** Preserve the transfer and charge an explicitly chosen original source. */
    fun correctSource(account: String): Command {
        require(needed > 0 && account != CASH && account.isNotBlank())
        val e = (command.add + command.replace).single { it.action is Purchase }
        val a = e.action as Purchase
        val funds = a.sources.toMutableMap()
        val current = funds.getValue(CASH)
        require(current >= needed && current - needed >= a.reservedCents) {
            "Review the reserve and payment sources."
        }
        if (current == needed) funds.remove(CASH) else funds[CASH] = current - needed
        funds[account] = Math.addExact(funds[account] ?: 0L, needed)
        val revised = e.copy(action = a.copy(sources = funds))
        return command.copy(
            add = command.add.map { if (it.id == e.id) revised else it },
            replace = command.replace.map { if (it.id == e.id) revised else it },
            reason = "Correct expense source and preserve transfer",
        )
    }

    fun distribute(to: Map<String, Long>, now: Instant, zone: ZoneId): Command {
        require(allocate > 0 && to.values.all { it > 0 } && to.values.total() == allocate) {
            "Assign every centavo before confirming."
        }
        val entries = to.map { (id, amount) -> Entry(Claim(day,id,amount), now.toEpochMilli(),zone.id) }
        return command.copy(add = command.add + entries, reason = "Correct entry and assign extra leftover")
    }
}

fun Dashboard.closedChange(command: Command, original: Entry?): ClosedDayChange? {
    // Offsets paired with an expense have no independent cash effect.
    val next = (command.add + command.replace).filterNot {
        (it.action as? Repay)?.offsets?.isNotEmpty() == true
    }.singleOrNull()
    val old = original?.takeIf { it.id in command.remove || it.id == next?.id }
    val prior = old?.action?.let { it.cashDelta() ?: return null } ?: 0L
    val revised = next?.action?.let { it.cashDelta() ?: return null } ?: 0L
    val days = listOfNotNull(old?.day, next?.day).distinct().filter { it < today }
    val changes = days.map { day ->
        val before = if (old?.day == day) prior else 0L
        val after = if (next?.day == day) revised else 0L
        val delta = Math.subtractExact(after, before)
        val pending = position.pending[day] ?: 0L
        val needed = if (delta < 0) (-delta - pending).coerceAtLeast(0L) else 0L
        val allocate = if (cursor.lastStart?.let { it > day } == true) delta.coerceAtLeast(0L) else 0L
        ClosedDayChange(command, day, delta, needed, allocate)
    }
    // Retiming can release money on one closed day and require a correction
    // to a different day's allocation. Neither step posts independently.
    val required = changes.filter { it.needed > 0L || it.allocate > 0L }
    return required.firstOrNull()?.copy(nextDay = required.getOrNull(1)) ?: changes.firstOrNull()
}
