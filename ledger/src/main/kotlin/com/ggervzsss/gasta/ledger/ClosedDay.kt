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
) {
    /** Option A. Only change deposits the owner explicitly selects. */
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
            reason = "Correct purchase and recorded leftover")
    }

    /** Option C. Preserve the transfer and charge an explicitly chosen original source. */
    fun correctSource(account: String): Command {
        require(needed > 0 && account != CASH && account.isNotBlank())
        val e = (command.add + command.replace).single()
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
            add = command.add.map { revised }, replace = command.replace.map { revised },
            reason = "Correct expense source and preserve transfer",
        )
    }

    fun distribute(to: Map<String, Long>, now: Instant, zone: ZoneId): Command {
        require(allocate > 0 && to.values.all { it > 0 } && to.values.total() == allocate) {
            "Assign every centavo before confirming."
        }
        val entries = to.map { (id, amount) -> Entry(Claim(day,id,amount), now.toEpochMilli(),zone.id) }
        return command.copy(add = command.add + entries, reason = "Correct purchase and assign extra leftover")
    }
}

fun Dashboard.closedChange(command: Command, original: Entry?): ClosedDayChange? {
    val next = (command.add + command.replace).singleOrNull()
    val moved = original != null && next != null && original.day != next.day
    val fromCash = (original?.action as? Purchase)?.sources?.get(CASH) ?: 0L
    val toCash = (next?.action as? Purchase)?.sources?.get(CASH) ?: 0L
    // Reassign freed cash from an earlier day. The timeline also validates the new day.
    val day = if (moved && (fromCash == 0L || original.day == today)) requireNotNull(next).day
        else original?.day ?: next?.day ?: return null
    if (day >= today || (next != null && next.action !is Purchase) ||
        (original != null && original.action !is Purchase)) return null
    val before = if (original?.day == day) fromCash else 0L
    val after = if (next?.day == day) toCash else 0L
    val difference = before - after
    val pending = position.pending[day] ?: 0L
    val needed = if (difference < 0) (-difference - pending).coerceAtLeast(0L) else 0L
    val allocate = if (cursor.lastStart?.let { it > day } == true) difference.coerceAtLeast(0L) else 0L
    return ClosedDayChange(command, day, difference, needed, allocate)
}
